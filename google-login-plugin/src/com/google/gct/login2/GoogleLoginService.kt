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

import com.android.tools.analytics.UsageTracker
import com.android.tools.idea.concurrency.AndroidCoroutineScope
import com.android.tools.idea.io.grpc.ClientInterceptor
import com.google.api.client.auth.oauth2.TokenResponseException
import com.google.gct.login2.common.OAuthDataStore
import com.google.gct.login2.common.UiFacade
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import com.google.wireless.android.sdk.stats.AndroidStudioEvent
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.ide.DataManager
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.invokeAndWaitIfNeeded
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.progress.util.AbstractProgressIndicatorExBase
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ex.ProgressIndicatorEx
import com.intellij.openapi.wm.ex.WindowManagerEx
import com.intellij.platform.ide.progress.withBackgroundProgress
import com.jetbrains.rd.util.first
import com.jetbrains.rd.util.firstOrNull
import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.jetbrains.annotations.VisibleForTesting

const val TEST_GOOGLE_LOGIN_USER_KEY = "GOOGLE_LOGIN_USER"

interface GoogleLoginService {
  val allUsersFlow: StateFlow<Map<String, CredentialedUser>>
  val activeUserFlow: StateFlow<CredentialedUser?>

  fun getCredential(feature: LoginFeature) = activeUserFlow.value?.getCredential(feature)

  fun getEmail() = activeUserFlow.value?.email

  /** Sets the given user as an active user. Note the user must be a logged-in user. */
  fun setActiveUser(userEmail: String)

  /**
   * Opens an external browser to allow the user to sign in. If the user is already signed in, this
   * updates the user's credentials. If the login process fails, a message dialog will pop up to
   * notify the user. If the login process succeeds, the user's account credentials are updated in
   * the [CredentialedUsersManager].
   *
   * If not null, then [message] is displayed above the login dialog. This is for when the user is
   * presented the login dialog from doing something other than logging in, such as accessing Google
   * API services. It should say something like "Importing a project from Google Project Hosting
   * requires signing in."
   *
   * Returns once the login process completes.
   */
  suspend fun logIn(
    message: String? = null,
    features: Set<LoginFeature> = emptySet(),
    newUserIntent: NewUserIntent = NewUserIntent.UNKNOWN
  )

  /** The non-coroutine async callback version of [logIn]. */
  fun logInAsync(
    message: String? = null,
    features: Set<LoginFeature> = emptySet(),
    newUserIntent: NewUserIntent = NewUserIntent.UNKNOWN,
    loginCompletedCallback: LoginLogoutCompletedCallback? = null
  )

  /** Logs out the given [user]. */
  suspend fun logOutSingleUser(user: CredentialedUser)

  /** The non-coroutine async callback version of [logOutSingleUser]. */
  fun logOutSingleUserAsync(
    user: CredentialedUser,
    logoutCompletedCallback: LoginLogoutCompletedCallback? = null
  )

  /** Logs out all the signed-in users. */
  suspend fun logOutAllUsers()

  /** The non-coroutine async callback version of [logOutAllUsers]. */
  fun logOutAllUsersAsync(logoutCompletedCallback: LoginLogoutCompletedCallback? = null)

  /** Checks if the active user is logged in to the given [feature]. */
  fun isLoggedIn(feature: LoginFeature): Boolean

  /**
   * Returns the oAuth2 token associated with the active user.
   *
   * Fetches a new token if one does not exist or is expired.
   */
  fun fetchOAuth2Token(feature: LoginFeature): String?

  /** Gets a gRpc interceptor that will insert the active user's authorization header. */
  fun getActiveUserAuthInterceptor(feature: LoginFeature): ClientInterceptor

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
    service<GoogleLoginApplicationSettings>()
) : GoogleLoginService, Disposable {

  private val logger: Logger = thisLogger()

  @VisibleForTesting internal val userManager = CredentialedUsersManager(loginApplicationSettings)

  private val scope = AndroidCoroutineScope(this)

  init {
    // For use in integration test to bypass Google Login.
    val testModeUser = System.getenv(TEST_GOOGLE_LOGIN_USER_KEY)
    if (testModeUser != null) {
      logger.info("Added fake Google user: $testModeUser")
      userManager.addOrUpdateUser(CredentialedUser.createPlaceholder(testModeUser))
    } else {
      initializeUsers()

      val enforcedFeature = LoginFeature.getExtensionByName(UserInfoEnforcedFeature.NAME)
      checkNotNull(enforcedFeature)

      if (isLoggedIn(enforcedFeature)) {
        trackEvent(GoogleLoginPluginEvent.EventKind.LOGGED_IN_ON_STUDIO_START)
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

  override fun logInAsync(
    message: String?,
    features: Set<LoginFeature>,
    newUserIntent: NewUserIntent,
    loginCompletedCallback: LoginLogoutCompletedCallback?
  ) {
    scope
      .launch { logIn(message, features, newUserIntent) }
      .invokeOnCompletion { loginCompletedCallback?.onCompleted() }
  }

  override fun logOutSingleUserAsync(
    user: CredentialedUser,
    logoutCompletedCallback: LoginLogoutCompletedCallback?
  ) {
    scope
      .launch { logOutSingleUser(user) }
      .invokeOnCompletion { logoutCompletedCallback?.onCompleted() }
  }

  override fun logOutAllUsersAsync(logoutCompletedCallback: LoginLogoutCompletedCallback?) {
    scope.launch { logOutAllUsers() }.invokeOnCompletion { logoutCompletedCallback?.onCompleted() }
  }

  override suspend fun logIn(
    message: String?,
    features: Set<LoginFeature>,
    newUserIntent: NewUserIntent
  ) {
    suspendCancellableCoroutine<Unit> { cont ->
      val state =
        GoogleLoginState(studioClientInfo, uiFacade, oAuthServer, loginApplicationSettings)

      // Use ModalityState.any() to avoid waiting for currently opened modal dialogs.
      @Suppress("UnstableApiUsage")
      val project = invokeAndWaitIfNeeded(ModalityState.any()) { currentProject }
      // We pass in the current project, which causes intelliJ to properly figure out the parent
      // window.
      // This keeps the cancel dialog on top and visible.
      val task =
        object : Task.Modal(project, "Please sign in via the opened browser...", true) {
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

            val preferredUser =
              if (newUserIntent == NewUserIntent.YES) null else activeUserFlow.value?.email
            loggedIn = state.logIn(message, features, preferredUser)
          }

          override fun onCancel() {
            notifyOnComplete()
          }

          override fun onSuccess() {
            notifyOnComplete()
          }

          private fun notifyOnComplete() {
            if (loggedIn) {
              trackEvent(GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS)
              userManager.addOrUpdateUser(state.createCredentialedUser())
              cont.resume(Unit)
            } else {
              trackEvent(GoogleLoginPluginEvent.EventKind.LOGIN_WITH_FAILURE)
              cont.resume(Unit)
            }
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
    userManager.removeUser(user.email)

    runBackgroundTask(title = "Logging out ${user.email}...") {
      val allStatus = user.getLoginStates().map { it.logOut() }

      if (activeUserFlow.value == null) {
        // We make another account as active if there is
        allUsersFlow.value.firstOrNull()?.let { setActiveUser(it.key) }
      }

      if (allStatus.all { it }) {
        trackEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS)
      } else {
        trackEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_FAILURE)
      }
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

    runBackgroundTask(title = "Logging out all users...") {
      val allStatus = lastAllUsers.values.flatMap { it.getLoginStates() }.map { it.logOut() }

      if (allStatus.all { it }) {
        trackEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS)
      } else {
        trackEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_FAILURE)
      }
    }
  }

  private suspend fun runBackgroundTask(title: String, task: Runnable) {
    // Use ModalityState.any() to avoid waiting for currently opened modal dialogs.
    @Suppress("UnstableApiUsage")
    val project = invokeAndWaitIfNeeded(ModalityState.any()) { checkNotNull(currentProject) }

    withBackgroundProgress(project, title, cancellable = false) { task.run() }
  }

  private val currentProject: Project?
    get() {
      val activeWindow = WindowManagerEx.getInstanceEx().mostRecentFocusedWindow ?: return null
      return CommonDataKeys.PROJECT.getData(DataManager.getInstance().getDataContext(activeWindow))
    }

  private fun initializeUsers() {
    val activeUserString = loginApplicationSettings.loadActiveUser() ?: return
    val user2OAuthDataStoreMap: Map<String, Map<LoginFeature, OAuthDataStore>> =
      loginApplicationSettings.loadOAuthData()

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
              loginApplicationSettings
            )

          userManager.addOrUpdateUser(state.createCredentialedUser())
        }
    }

    val allUsers = allUsersFlow.value
    if (allUsers.containsKey(activeUserString)) {
      setActiveUser(activeUserString)
    } else if (allUsers.isNotEmpty()) {
      val user = allUsers.first().key
      setActiveUser(user)
      thisLogger().warn("Can't restore to the last active user, so $user becomes active.")
    }
  }

  override fun dispose() = Unit

  private fun GoogleLoginState.createCredentialedUser(): CredentialedUser {
    val credential = makeCredential()
    val userInfo = accountClient.getUserInfo(credential)
    val image = userInfo?.let { accountClient.getUserPicture(it) }
    return CredentialedUser(
      name = userInfo?.name,
      picture = image,
      email = this.email,
      feature2LoginStateMap = getAllowedFeatures().associateWith { this }
    )
  }

  /**
   * Logs the login state change event
   *
   * @param eventKind - GoogleLoginPluginEvent.EventKind that is to be logged
   */
  private fun trackEvent(eventKind: GoogleLoginPluginEvent.EventKind?) {
    UsageTracker.log(
      AndroidStudioEvent.newBuilder()
        .setKind(AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT)
        .setGoogleLoginEvent(GoogleLoginPluginEvent.newBuilder().setEvent(eventKind).build())
    )
  }
}

enum class NewUserIntent {
  YES,
  NO,
  UNKNOWN
}
