/*
 * Copyright (C) 2014 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.google.gct.login2

import com.android.annotations.concurrency.Slow
import com.android.tools.analytics.UsageTracker
import com.android.tools.idea.concurrency.AndroidCoroutineScope
import com.android.tools.idea.concurrency.AndroidDispatchers
import com.google.api.client.auth.oauth2.TokenResponseException
import com.google.api.client.http.HttpTransport
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.gct.login.GoogleLoginPrefs
import com.google.gct.login2.common.OAuthDataStore
import com.google.gct.login2.common.UiFacade
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import com.google.wireless.android.sdk.stats.AndroidStudioEvent
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.EDT
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.platform.ide.progress.ModalTaskOwner
import com.intellij.platform.ide.progress.TaskCancellation
import com.intellij.platform.ide.progress.runWithModalProgressBlocking
import com.intellij.platform.ide.progress.withModalProgress
import com.jetbrains.rd.util.first
import com.jetbrains.rd.util.firstOrNull
import io.grpc.ClientInterceptor
import java.io.IOException
import javax.swing.JComponent
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.annotations.VisibleForTesting

const val TEST_GOOGLE_LOGIN_USER_KEY = "GOOGLE_LOGIN_USER"

interface GoogleLoginService {
  val allUsersFlow: StateFlow<Map<String, CredentialedUser>>
  val activeUserFlow: StateFlow<CredentialedUser?>
  val isInitialized: Boolean
  val vetoableLogoutListeners: MutableList<VetoableLogoutListener>

  fun getCredential(feature: LoginFeature) = activeUserFlow.value?.getCredential(feature)

  fun getCredential(feature: LoginFeature, userEmail: String) =
    allUsersFlow.value[userEmail]?.getCredential(feature)

  fun getEmail() = activeUserFlow.value?.email

  /** Sets the given user as an active user. Note the user must be a logged-in user. */
  fun setActiveUser(userEmail: String)

  /**
   * Opens an external browser to allow the user to sign in. If the user is already signed in, this
   * updates the user's credentials. If the login process fails, a message dialog will pop up to
   * notify the user. If the login process succeeds, the user's account credentials are updated in
   * the [CredentialedUsersManager].
   *
   * If [switchActiveUserIfApplicable] is true and the login is successful, the newly logged-in user
   * will be made the active user.
   *
   * Returns result once the login process completes.
   */
  suspend fun logIn(
    features: Set<LoginFeature> = emptySet(),
    loginType: GoogleLoginPluginEvent.LoginType = GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
    preferredUser: PreferredUser = PreferredUser.ActiveUser,
    switchActiveUserIfApplicable: Boolean = features.any { it.activeUserSwitchRequired },
    loginCompletedCallback: LoginLogoutCompletedCallback? = null,
    parentComponent: JComponent? = null,
  ): PreferredUser

  /** The non-coroutine version of [logIn]. */
  fun logInBlocking(
    features: Set<LoginFeature> = emptySet(),
    loginType: GoogleLoginPluginEvent.LoginType,
    preferredUser: PreferredUser = PreferredUser.ActiveUser,
    switchActiveUserIfApplicable: Boolean = features.any { it.activeUserSwitchRequired },
    loginCompletedCallback: LoginLogoutCompletedCallback? = null,
    parentComponent: JComponent? = null,
  ): PreferredUser

  /** Logs out the given [user]. */
  suspend fun logOutSingleUser(user: CredentialedUser)

  /** The non-coroutine async version of [logOutSingleUser]. */
  fun logOutSingleUserAsync(
    user: CredentialedUser,
    logoutCompletedCallback: LoginLogoutCompletedCallback? = null,
  )

  /** Logs out all the signed-in users. */
  suspend fun logOutAllUsers()

  /** The non-coroutine async version of [logOutAllUsers]. */
  fun logOutAllUsersAsync(logoutCompletedCallback: LoginLogoutCompletedCallback? = null)

  /** Checks if the active user is logged in to the given [feature]. */
  fun isLoggedIn(feature: LoginFeature): Boolean

  /** Checks if there is a currently logged-in user, regardless of enabled features. */
  fun isLoggedIn(): Boolean

  /**
   * Returns the oAuth2 token associated with the active user.
   *
   * Fetches a new token if one does not exist or is expired.
   */
  fun fetchOAuth2Token(feature: LoginFeature): String?

  /**
   * Gets a gRpc interceptor that will insert the active user's authorization header. NB: this uses
   * the non-jarjar'd version of gRPC (that is, the IntelliJ version).
   */
  fun getActiveUserAuthInterceptor(feature: LoginFeature): ClientInterceptor

  fun addVetoableLogoutListener(l: VetoableLogoutListener) = vetoableLogoutListeners.add(l)

  fun removeVetoableLogoutListener(l: VetoableLogoutListener) = vetoableLogoutListeners.remove(l)

  companion object {
    @JvmStatic
    val instance: GoogleLoginService
      get() = service()
  }
}

/** An implementation of [GoogleLoginService]. */
internal class GoogleLoginServiceImpl(
  accountClient: GoogleAccountClient = GoogleAccountClientImpl(),
  private val transport: HttpTransport = NetHttpTransport(),
  private val uiFacade: UiFacade = AndroidUiFacade(studioClientInfo.details.clientId),
  private val oAuthServer: OAuthServer = GoogleOAuthServer(transport),
  private val loginApplicationSettings: GoogleLoginApplicationSettings =
    service<GoogleLoginApplicationSettings>(),
  private val oldLoginApplicationSettings: GoogleLoginPrefs = GoogleLoginPrefs.INSTANCE,
) : GoogleLoginService, Disposable {

  private val logger: Logger = thisLogger()
  @VisibleForTesting
  internal val userManager = CredentialedUsersManager(loginApplicationSettings, accountClient)
  private val scope = AndroidCoroutineScope(this)
  override var isInitialized = false
    private set

  override val vetoableLogoutListeners = mutableListOf<VetoableLogoutListener>()

  init {
    // For use in integration test to bypass Google Login.
    val testModeUser = System.getenv(TEST_GOOGLE_LOGIN_USER_KEY)
    if (testModeUser != null) {
      logger.info("Added fake Google user: $testModeUser")
      userManager.addOrUpdateUser(
        GoogleLoginState(transport, uiFacade, oAuthServer, loginApplicationSettings, testModeUser)
      )
      setActiveUser(testModeUser)
      isInitialized = true
    } else {
      scope.launch(AndroidDispatchers.workerThread) {
        try {
          initializeUsers()
          val enforcedFeature = LoginFeature.getExtensionByKey(UserInfoEnforcedFeature.KEY)
          checkNotNull(enforcedFeature)

          if (isLoggedIn(enforcedFeature)) {
            trackEvent(GoogleLoginPluginEvent.EventKind.LOGGED_IN_ON_STUDIO_START)
          }
        } catch (e: Exception) {
          logger.warn("Error when initializing users: $e")
        } finally {
          isInitialized = true
        }
      }
    }
  }

  override val allUsersFlow: StateFlow<Map<String, CredentialedUser>>
    get() = userManager.getAllUsersFlow()

  override val activeUserFlow: StateFlow<CredentialedUser?>
    get() = userManager.getActiveUserFlow()

  // (TODO b/271283740) remove special handling for test users.
  override fun isLoggedIn(feature: LoginFeature): Boolean {
    return activeUserFlow.value?.isLoggedIn(feature) == true ||
      System.getenv(TEST_GOOGLE_LOGIN_USER_KEY)?.equals(activeUserFlow.value?.email) == true
  }

  override fun isLoggedIn(): Boolean {
    return activeUserFlow.value != null ||
      System.getenv(TEST_GOOGLE_LOGIN_USER_KEY)?.equals(activeUserFlow.value?.email) == true
  }

  override fun fetchOAuth2Token(feature: LoginFeature): String? {
    val lastActiveUser = activeUserFlow.value ?: return null

    return try {
      lastActiveUser.fetchAccessToken(feature)
    } catch (e: TokenResponseException) {
      // The underlying login state gets invalidated on error, so we need to remove
      // those invalidated mapping maintained in the [CredentialedUserManager].
      userManager.removeInvalidatedLogins(lastActiveUser.email)
      throw e
    }
  }

  override fun getActiveUserAuthInterceptor(feature: LoginFeature): ClientInterceptor =
    Interceptor {
      fetchOAuth2Token(feature)
    }

  override fun setActiveUser(userEmail: String) {
    userManager.setActiveUser(userEmail)
  }

  override fun logInBlocking(
    features: Set<LoginFeature>,
    loginType: GoogleLoginPluginEvent.LoginType,
    preferredUser: PreferredUser,
    switchActiveUserIfApplicable: Boolean,
    loginCompletedCallback: LoginLogoutCompletedCallback?,
    parentComponent: JComponent?,
  ): PreferredUser {
    return runWithModalProgressBlocking(
      parentComponent?.let { ModalTaskOwner.component(it) } ?: ModalTaskOwner.guess(),
      GoogleLoginBundle.message("google.sign.in.progress.title"),
      TaskCancellation.cancellable(),
    ) {
      performLogIn(
        features,
        loginType,
        preferredUser,
        switchActiveUserIfApplicable,
        loginCompletedCallback,
      )
    }
  }

  override fun logOutSingleUserAsync(
    user: CredentialedUser,
    logoutCompletedCallback: LoginLogoutCompletedCallback?,
  ) {
    if (!shouldLogOut()) return

    scope
      .launch { logOutSingleUser(user) }
      .invokeOnCompletion { logoutCompletedCallback?.onCompleted() }
  }

  override fun logOutAllUsersAsync(logoutCompletedCallback: LoginLogoutCompletedCallback?) {
    if (!(confirmLogOut() && shouldLogOut())) return

    scope.launch { logOutAllUsers() }.invokeOnCompletion { logoutCompletedCallback?.onCompleted() }
  }

  private fun confirmLogOut() =
    uiFacade.askYesOrNo(
      "Sign out?",
      "Are you sure you want to sign out? This will sign out all logged in users.",
    )

  private suspend fun askYesOrNoForSwitchAccountIntent(fromUser: String, toUser: String): Boolean {
    return withContext(Dispatchers.EDT) {
      uiFacade.askYesOrNo(
        "Confirm account switch",
        "Your currently active account is $fromUser. Would you like to switch to $toUser?",
      )
    }
  }

  private suspend fun maybeSetActiveUser(preferredUser: PreferredUser, newState: GoogleLoginState) {
    // If no currently active user, just set active.
    val currentlyActiveUserEmail =
      PreferredUser.ActiveUser.email
        ?: run {
          setActiveUser(newState.email)
          return
        }

    // Check it's actually "switch" instead of "add account".
    val userSwitchDuringTheFlow =
      preferredUser.email != null && preferredUser.email != newState.email
    val shouldAsk = userSwitchDuringTheFlow && (currentlyActiveUserEmail != newState.email)

    if (
      shouldAsk &&
        !askYesOrNoForSwitchAccountIntent(
          fromUser = currentlyActiveUserEmail,
          toUser = newState.email,
        )
    )
      return

    setActiveUser(newState.email)
  }

  private suspend fun CoroutineScope.performLogIn(
    features: Set<LoginFeature>,
    loginType: GoogleLoginPluginEvent.LoginType,
    preferredUser: PreferredUser,
    switchActiveUserIfApplicable: Boolean,
    loginCompletedCallback: LoginLogoutCompletedCallback?,
  ): PreferredUser {
    val newState =
      try {
        // loginAndCreate does not support cancellation or interruption, so launch it in the
        // background, and use await() to observe cancellation.
        async(Dispatchers.IO) {
            GoogleLoginState.loginAndCreate(
              features,
              preferredUser.email,
              transport,
              uiFacade,
              oAuthServer,
              loginApplicationSettings,
            )
          }
          .await()
      } catch (e: CancellationException) {
        logger.info("Login cancelled.")
        uiFacade.stop() // This causes loginAndCreate to terminate.

        throw e
      }

    return withContext(Dispatchers.Default) {
      if (newState != null) {
        trackEvent(
          GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS,
          loginType,
          buildLoginFeatures(features),
        )
        userManager.addOrUpdateUser(newState)

        if (
          (PreferredUser.ActiveUser.email == null) ||
            // Even if we don't want to switch the active user, we need to make sure the
            // currently active user is updated in the case where the active user had a new
            // feature authorized.
            (newState.email == PreferredUser.ActiveUser.email) ||
            switchActiveUserIfApplicable
        ) {
          maybeSetActiveUser(preferredUser, newState)
        }

        loginCompletedCallback?.onCompleted()

        logger.info("Login succeeded.")
        PreferredUser.User(newState.email)
      } else {
        trackEvent(
          GoogleLoginPluginEvent.EventKind.LOGIN_WITH_FAILURE,
          loginType,
          buildLoginFeatures(features),
        )

        logger.info("Login failed.")
        PreferredUser.None
      }
    }
  }

  override suspend fun logIn(
    features: Set<LoginFeature>,
    loginType: GoogleLoginPluginEvent.LoginType,
    preferredUser: PreferredUser,
    switchActiveUserIfApplicable: Boolean,
    loginCompletedCallback: LoginLogoutCompletedCallback?,
    parentComponent: JComponent?,
  ): PreferredUser {
    return withModalProgress(
      parentComponent?.let { ModalTaskOwner.component(it) } ?: ModalTaskOwner.guess(),
      GoogleLoginBundle.message("google.sign.in.progress.title"),
      TaskCancellation.cancellable(),
    ) {
      performLogIn(
        features,
        loginType,
        preferredUser,
        switchActiveUserIfApplicable,
        loginCompletedCallback,
      )
    }
  }

  /**
   * Logs out the given [user].
   *
   * Since it could be multiple tokens granted by a user, the work under the hood could be we revoke
   * all the associated credentials. It's hard to control and act when anything goes wrong. So we
   * just swallow the [IOException]s and still clear the locally stored credentials in the end.
   */
  override suspend fun logOutSingleUser(user: CredentialedUser) {
    userManager.removeUser(user.email)

    val allStatus = withContext(Dispatchers.IO) { user.getLoginStates().map { it.logOut() } }

    if (activeUserFlow.value == null) {
      // If the user list is not empty, we'll select one user as active.
      allUsersFlow.value.firstOrNull()?.let { setActiveUser(it.key) }
    }

    if (allStatus.all { it }) {
      trackEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS)
    } else {
      trackEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_FAILURE)
    }
  }

  /**
   * Logs out all users.
   *
   * Like [logOutSingleUser] it could be multiple credential revoking work under the hood. It's hard
   * to control and act when anything goes wrong. So we just swallow the [IOException]s and still
   * clear the locally stored credentials in the end.
   */
  override suspend fun logOutAllUsers() {
    val lastAllUsers = allUsersFlow.value
    userManager.removeAllUsers()

    val allStatus =
      withContext(Dispatchers.IO) {
        lastAllUsers.values.flatMap { it.getLoginStates() }.map { it.logOut() }
      }

    if (allStatus.all { it }) {
      trackEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS)
    } else {
      trackEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_FAILURE)
    }
  }

  @Slow
  private fun initializeUsers() {
    val activeUserString =
      loginApplicationSettings.loadActiveUser()
        ?: oldLoginApplicationSettings.getActiveUser()
        ?: return
    val user2OAuthDataStoreMap: Map<String, Map<LoginFeature, OAuthDataStore>> =
      loginApplicationSettings.loadOAuthData().takeUnless { it.isEmpty() }
        ?: restoreOAuthDataFromV1(oldLoginApplicationSettings).also {
          it.entries.map { (userEmail, oAuthDataStoreMap) ->
            loginApplicationSettings.saveAllOAuthDataByUser(
              userEmail,
              oAuthDataStoreMap.values.toList(),
            )
          }
        }

    user2OAuthDataStoreMap.forEach { (user, feature2OAuthData) ->
      feature2OAuthData
        .toList()
        .groupBy { (_, oAuthDataStore) -> oAuthDataStore.refreshToken }
        .mapNotNull { (token, feature2OAuthData) ->
          token ?: return@mapNotNull null

          val features = feature2OAuthData.map { it.first }.toSet()
          val oAuthDataStore =
            OAuthDataStore(userEmail = user, refreshToken = token, allowedFeatures = features)

          val state =
            GoogleLoginState.createFromPersistence(
              oAuthDataStore,
              transport,
              uiFacade,
              oAuthServer,
              loginApplicationSettings,
            )

          userManager.addOrUpdateUser(state)
          setActiveUser(state.email)
        }
    }

    val allUsers = userManager.getAllUsersFlow().value
    if (allUsers.containsKey(activeUserString)) {
      setActiveUser(activeUserString)
    } else if (allUsers.isNotEmpty()) {
      val user = allUsers.first().key
      setActiveUser(user)
      logger.warn("Can't restore to the last active user, so $user becomes active.")
    }
  }

  override fun dispose() = Unit

  /**
   * Logs the login state change event
   *
   * @param eventKind - GoogleLoginPluginEvent.EventKind that is to be logged
   */
  private fun trackEvent(
    eventKind: GoogleLoginPluginEvent.EventKind?,
    loginType: GoogleLoginPluginEvent.LoginType = GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
    loginFeatures: GoogleLoginPluginEvent.LoginFeatures =
      GoogleLoginPluginEvent.LoginFeatures.getDefaultInstance(),
  ) {
    UsageTracker.log(
      AndroidStudioEvent.newBuilder()
        .setKind(AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT)
        .setGoogleLoginEvent(
          GoogleLoginPluginEvent.newBuilder()
            .apply {
              event = eventKind
              features = loginFeatures
              this.loginType = loginType
              totalUserCount = userManager.getAllUsersFlow().value.size
            }
            .build()
        )
    )
  }

  private fun buildLoginFeatures(
    features: Set<LoginFeature>
  ): GoogleLoginPluginEvent.LoginFeatures {
    return GoogleLoginPluginEvent.LoginFeatures.newBuilder()
      .apply { addAllFeatures(features.map { it.key }) }
      .build()
  }

  private fun shouldLogOut(): Boolean {
    val shouldLogOut = vetoableLogoutListeners.all { it.canLogout() }
    if (shouldLogOut) {
      vetoableLogoutListeners.forEach { it.isLoggingOut() }
    }
    return shouldLogOut
  }
}

sealed class PreferredUser private constructor() {
  abstract val email: String?

  object None : PreferredUser() {
    override val email = null
  }

  object ActiveUser : PreferredUser() {
    override val email: String?
      get() = GoogleLoginService.instance.activeUserFlow.value?.email
  }

  class User(override val email: String) : PreferredUser()
}
