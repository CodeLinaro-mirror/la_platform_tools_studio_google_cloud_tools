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
import com.android.tools.idea.flags.StudioFlags
import com.android.tools.idea.io.grpc.ClientInterceptor
import com.google.api.client.auth.oauth2.TokenResponseException
import com.google.gct.login.GoogleLogin
import com.google.gct.login.GoogleLoginPrefs
import com.google.gct.login2.common.OAuthDataStore
import com.google.gct.login2.common.UiFacade
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import com.google.wireless.android.sdk.stats.AndroidStudioEvent
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.invokeAndWaitIfNeeded
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.progress.util.AbstractProgressIndicatorExBase
import com.intellij.openapi.wm.ex.ProgressIndicatorEx
import com.jetbrains.rd.util.first
import com.jetbrains.rd.util.firstOrNull
import java.io.IOException
import javax.swing.JComponent
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.jetbrains.annotations.VisibleForTesting

const val TEST_GOOGLE_LOGIN_USER_KEY = "GOOGLE_LOGIN_USER"

interface GoogleLoginService {
  val allUsersFlow: StateFlow<Map<String, CredentialedUser>>
  val activeUserFlow: StateFlow<CredentialedUser?>
  val isInitialized: Boolean
  val vetoableLogoutListeners: MutableList<VetoableLogoutListener>

  val useOldVersion: Boolean
    get() = !StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI.get()

  fun getCredential(feature: LoginFeature) =
    if (useOldVersion) GoogleLogin.instance.getCredential()
    else activeUserFlow.value?.getCredential(feature)

  fun getEmail() =
    if (useOldVersion) GoogleLogin.instance.getEmail() else activeUserFlow.value?.email

  /** Sets the given user as an active user. Note the user must be a logged-in user. */
  fun setActiveUser(userEmail: String)

  /**
   * Opens an external browser to allow the user to sign in. If the user is already signed in, this
   * updates the user's credentials. If the login process fails, a message dialog will pop up to
   * notify the user. If the login process succeeds, the user's account credentials are updated in
   * the [CredentialedUsersManager].
   *
   * Returns result once the login process completes.
   */
  suspend fun logIn(
    features: Set<LoginFeature> = emptySet(),
    loginType: GoogleLoginPluginEvent.LoginType = GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
    preferredUser: PreferredUser = PreferredUser.ActiveUser,
    loginCompletedCallback: LoginLogoutCompletedCallback? = null,
    parentComponent: JComponent? = null,
  ): Boolean

  /** The non-coroutine async callback version of [logIn]. */
  fun logInAsync(
    features: Set<LoginFeature> = emptySet(),
    loginType: GoogleLoginPluginEvent.LoginType = GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
    preferredUser: PreferredUser = PreferredUser.ActiveUser,
    loginCompletedCallback: LoginLogoutCompletedCallback? = null,
    parentComponent: JComponent? = null,
  )

  /** Logs out the given [user]. */
  suspend fun logOutSingleUser(user: CredentialedUser)

  /** The non-coroutine async callback version of [logOutSingleUser]. */
  fun logOutSingleUserAsync(
    user: CredentialedUser,
    logoutCompletedCallback: LoginLogoutCompletedCallback? = null,
  )

  /** Logs out all the signed-in users. */
  suspend fun logOutAllUsers()

  /** The non-coroutine async callback version of [logOutAllUsers]. */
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

  /** Gets a gRpc interceptor that will insert the active user's authorization header. */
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
  private val accountClient: GoogleAccountClient = GoogleAccountClientImpl(),
  private val uiFacade: UiFacade = AndroidUiFacade(studioClientInfo.details.clientId),
  private val oAuthServer: OAuthServer = GoogleOAuthServer,
  private val loginApplicationSettings: GoogleLoginApplicationSettings =
    service<GoogleLoginApplicationSettings>(),
  private val oldLoginApplicationSettings: GoogleLoginPrefs = GoogleLoginPrefs.INSTANCE,
) : GoogleLoginService, Disposable {

  private val logger: Logger = thisLogger()
  @VisibleForTesting internal val userManager = CredentialedUsersManager(loginApplicationSettings)
  private val scope = AndroidCoroutineScope(this)
  override var isInitialized = false
    private set

  override val vetoableLogoutListeners = mutableListOf<VetoableLogoutListener>()

  init {
    // For use in integration test to bypass Google Login.
    val testModeUser = System.getenv(TEST_GOOGLE_LOGIN_USER_KEY)
    if (testModeUser != null) {
      logger.info("Added fake Google user: $testModeUser")
      userManager.addOrUpdateUser(CredentialedUser.createPlaceholder(testModeUser))
      setActiveUser(testModeUser)
      isInitialized = true
    } else if (!useOldVersion) {
      scope.launch(AndroidDispatchers.workerThread) {
        try {
          initializeUsers()
          val enforcedFeature = LoginFeature.getExtensionByName(UserInfoEnforcedFeature.NAME)
          checkNotNull(enforcedFeature)

          if (isLoggedIn(enforcedFeature)) {
            trackEvent(GoogleLoginPluginEvent.EventKind.LOGGED_IN_ON_STUDIO_START)
          }
        } catch (e: Exception) {
          thisLogger().warn("Error when initializing users: $e")
        } finally {
          isInitialized = true
        }
      }
    }
  }

  override val allUsersFlow: StateFlow<Map<String, CredentialedUser>>
    get() =
      if (useOldVersion)
        throw UnsupportedOperationException("allUsersFlow isn't available if login2 isn't enabled")
      else userManager.getAllUsersFlow()

  override val activeUserFlow: StateFlow<CredentialedUser?>
    get() =
      if (useOldVersion)
        throw UnsupportedOperationException("allUsersFlow isn't available if login2 isn't enabled")
      else userManager.getActiveUserFlow()

  // (TODO b/271283740) remove special handling for test users.
  override fun isLoggedIn(feature: LoginFeature): Boolean {
    if (useOldVersion) {
      return GoogleLogin.instance.isLoggedIn
    }
    return activeUserFlow.value?.isLoggedIn(feature) == true ||
      System.getenv(TEST_GOOGLE_LOGIN_USER_KEY)?.equals(activeUserFlow.value?.email) == true
  }

  override fun isLoggedIn(): Boolean {
    if (useOldVersion) return GoogleLogin.instance.isLoggedIn
    return activeUserFlow.value != null ||
      System.getenv(TEST_GOOGLE_LOGIN_USER_KEY)?.equals(activeUserFlow.value?.email) == true
  }

  override fun fetchOAuth2Token(feature: LoginFeature): String? {
    if (useOldVersion) {
      return GoogleLogin.instance.fetchOAuth2Token()
    }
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
    if (useOldVersion) {
      GoogleLogin.instance.getActiveUserAuthInterceptor()
    } else {
      Interceptor { fetchOAuth2Token(feature) }
    }

  override fun setActiveUser(userEmail: String) {
    if (useOldVersion) GoogleLogin.instance.setActiveUser(userEmail)
    else userManager.setActiveUser(userEmail)
  }

  override fun logInAsync(
    features: Set<LoginFeature>,
    loginType: GoogleLoginPluginEvent.LoginType,
    preferredUser: PreferredUser,
    loginCompletedCallback: LoginLogoutCompletedCallback?,
    parentComponent: JComponent?,
  ) {
    if (useOldVersion) GoogleLogin.instance.logIn(null) { loginCompletedCallback?.onCompleted() }
    else {
      scope.launch {
        logIn(features, loginType, preferredUser, loginCompletedCallback, parentComponent)
      }
    }
  }

  override fun logOutSingleUserAsync(
    user: CredentialedUser,
    logoutCompletedCallback: LoginLogoutCompletedCallback?,
  ) {
    if (!shouldLogOut()) {
      return
    }
    if (useOldVersion) {
      // not supported, just log out completely
      GoogleLogin.instance.logOut(showPrompt = true, isForced = false)
      return
    }
    scope
      .launch { logOutSingleUser(user) }
      .invokeOnCompletion { logoutCompletedCallback?.onCompleted() }
  }

  override fun logOutAllUsersAsync(logoutCompletedCallback: LoginLogoutCompletedCallback?) {
    if (!(confirmLogOut() && shouldLogOut())) {
      return
    }
    if (useOldVersion) {
      GoogleLogin.instance.logOut(showPrompt = true, isForced = false)
      return
    }
    scope.launch { logOutAllUsers() }.invokeOnCompletion { logoutCompletedCallback?.onCompleted() }
  }

  private fun confirmLogOut() =
    uiFacade.askYesOrNo(
      "Sign out?",
      "Are you sure you want to sign out? This will sign out all logged in users.",
    )

  override suspend fun logIn(
    features: Set<LoginFeature>,
    loginType: GoogleLoginPluginEvent.LoginType,
    preferredUser: PreferredUser,
    loginCompletedCallback: LoginLogoutCompletedCallback?,
    parentComponent: JComponent?,
  ): Boolean {
    if (useOldVersion) {
      return GoogleLogin.instance.logIn()
    }

    return suspendCancellableCoroutine<Boolean> { cont ->
      val state =
        GoogleLoginState(studioClientInfo, uiFacade, oAuthServer, loginApplicationSettings)

      val task =
        object :
          Task.Modal(null, parentComponent, "Please sign in via the opened browser...", true) {
          private var loggedIn = false

          override fun run(indicator: ProgressIndicator) {
            indicator.isIndeterminate = true
            if (indicator !is ProgressIndicatorEx) {
              return
            }
            indicator.addStateDelegate(
              object : AbstractProgressIndicatorExBase() {
                override fun cancel() {
                  uiFacade.stop()
                  super.cancel()
                }
              }
            )

            loggedIn = state.logIn(features, preferredUser.email)
          }

          override fun onCancel() {
            notifyOnComplete()
          }

          override fun onSuccess() {
            notifyOnComplete()
          }

          private fun notifyOnComplete() {
            if (loggedIn) {
              trackEvent(
                GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS,
                loginType,
                buildLoginFeatures(features),
              )
              userManager.addOrUpdateUser(checkNotNull(state.createCredentialedUser()))

              maybeSetActiveUser()
              loginCompletedCallback?.onCompleted()

              thisLogger().info("Login succeeded.")
              cont.resume(true)
            } else {
              trackEvent(
                GoogleLoginPluginEvent.EventKind.LOGIN_WITH_FAILURE,
                loginType,
                buildLoginFeatures(features),
              )

              thisLogger().info("Login cancelled or failed.")
              cont.resume(false)
            }
          }

          private fun maybeSetActiveUser() {
            val userSwitchDuringTheFlow =
              preferredUser.email != null && preferredUser.email != state.email
            val shouldAsk = userSwitchDuringTheFlow && activeUserFlow.value?.email != state.email
            if (shouldAsk && !askYesOrNoForSwitchAccountIntent()) return

            setActiveUser(state.email)
          }

          private fun askYesOrNoForSwitchAccountIntent(): Boolean {
            return uiFacade.askYesOrNo(
              "Confirm to use different Google account",
              "You selected a different Google account to use in Android Studio, that hasn't been added before. \n\n" +
                "Would you like to use this account and set it to be the currently active one?",
            )
          }
        }

      @Suppress("UnstableApiUsage") invokeAndWaitIfNeeded(ModalityState.any()) { task.queue() }
      cont.invokeOnCancellation { uiFacade.stop() }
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
    if (useOldVersion) {
      // not supported, just log out completely
      GoogleLogin.instance.logOut(showPrompt = true, isForced = false)
      return
    }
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
    if (useOldVersion) {
      GoogleLogin.instance.logOut(showPrompt = true, isForced = false)
      return
    }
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
              studioClientInfo,
              uiFacade,
              oAuthServer,
              loginApplicationSettings,
            )

          state.createCredentialedUser()?.let {
            userManager.addOrUpdateUser(it)
            setActiveUser(it.email)
          }
        }
    }

    val allUsers = userManager.getAllUsersFlow().value
    if (allUsers.containsKey(activeUserString)) {
      setActiveUser(activeUserString)
    } else if (allUsers.isNotEmpty()) {
      val user = allUsers.first().key
      setActiveUser(user)
      thisLogger().warn("Can't restore to the last active user, so $user becomes active.")
    }
  }

  override fun dispose() = Unit

  private fun GoogleLoginState.createCredentialedUser(): CredentialedUser? {
    val credential = makeCredential() ?: return null
    val userInfo = accountClient.getUserInfo(credential)
    val image = userInfo?.let { accountClient.getUserPicture(it) }
    return CredentialedUser(
      name = userInfo?.name,
      picture = image,
      email = this.email,
      feature2LoginStateMap = getAllowedFeatures().associateWith { this },
    )
  }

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
            }
            .build()
        )
    )
  }

  private fun buildLoginFeatures(
    features: Set<LoginFeature>
  ): GoogleLoginPluginEvent.LoginFeatures {
    return GoogleLoginPluginEvent.LoginFeatures.newBuilder()
      .apply { addAllFeatures(features.map { it.name }) }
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
