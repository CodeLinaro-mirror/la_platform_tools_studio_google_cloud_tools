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

import com.android.tools.idea.concurrency.AndroidCoroutineScope
import com.android.tools.idea.io.grpc.ClientInterceptor
import com.google.gct.login2.common.OAuthData
import com.google.gct.login2.common.OAuthDataStore
import com.google.gct.login2.common.UiFacade
import com.google.gct.login2.common.nullOAuthData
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
import com.intellij.serviceContainer.NonInjectable
import java.io.IOException
import java.util.SortedSet
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.jetbrains.annotations.VisibleForTesting

const val TEST_GOOGLE_LOGIN_USER_KEY = "GOOGLE_LOGIN_USER"

interface GoogleLoginService {
  val isLoggedIn: Boolean
  val allUsers: Map<String, CredentialedUser>
  val activeUser: CredentialedUser?

  /** Sets the active user if it is a logged in user. */
  fun setActiveUser(userEmail: String)

  /**
   * Opens an external browser to allow the user to sign in. If the user is already signed in, this
   * updates the user's credentials. If the login process fails, a message dialog will pop up to
   * notify the user. If the login process succeeds, the user's account credentials are set in the
   * roster.
   *
   * If not null, then [message] is displayed above the login dialog. This is for when the user is
   * presented the login dialog from doing something other than logging in, such as accessing Google
   * API services. It should say something like "Importing a project from Google Project Hosting
   * requires signing in."
   *
   * Returns once the login process completes.
   */
  suspend fun logIn(message: String? = null)

  /** The non-coroutine async callback version of [logIn]. */
  fun logIn(message: String? = null, loginCompletedCallback: IGoogleLoginCompletedCallback? = null)

  /**
   * Logs out the active user and all other signed in users.
   *
   * [showPrompt] if true, opens a prompt asking if the user really wants to log out. If false, the
   * user is logged out [isForced] used to log FORCE_LOGOUT metric if the logout is due to an issue
   * with user authN/Z
   *
   * Returns true if the user was logged out or is already logged out, and false if the user chose
   * not to log out
   */
  fun logOut(showPrompt: Boolean = true, isForced: Boolean = false): Boolean

  // For java callers who were implemented before the conversion of this file to Kotlin.
  @Deprecated("Use alternate logIn()", replaceWith = ReplaceWith("logIn(null, null)"))
  fun logIn() = logIn(null, null)

  @Deprecated("Use alternate logOut()", replaceWith = ReplaceWith("logOut(true)"))
  fun logOut() = logOut(true)

  fun getCredential() = activeUser?.credential

  fun isConnected() = activeUser?.googleLoginState?.isConnected == true

  fun getEmail() = activeUser?.googleLoginState?.email

  /**
   * Returns the oAuth2 token associated with the active user.
   *
   * Fetches a new token if one does not exist or is expired.
   */
  @Throws(IOException::class)
  fun fetchOAuth2Token(): String? = activeUser?.googleLoginState?.fetchAccessToken()

  fun createRequestFactory() = activeUser?.googleLoginState?.createRequestFactory(null)

  /** Gets a gRpc interceptor that will insert the active user's authorization header. */
  fun getActiveUserAuthInterceptor(): ClientInterceptor = Interceptor { fetchOAuth2Token() }

  companion object {
    @JvmStatic
    val instance: GoogleLoginService
      get() = service()
  }
}

/** Class that handles logging in to Google services. */
class GoogleLoginServiceImpl
@NonInjectable
constructor(
  private val accountClient: GoogleAccountClient,
  private val uiFacade: UiFacade,
  private val oAuthServer: OAuthServer,
  private val loginPrefs: GoogleLoginPrefs,
  private val oAuthScopes: SortedSet<String>
) : GoogleLoginService, Disposable {

  @Suppress("unused")
  constructor() :
    this(
      GoogleAccountClientImpl(),
      AndroidUiFacade(studioClientInfo.details.clientId),
      GoogleOAuthServer,
      GoogleLoginPrefs.INSTANCE,
      OAuthScopeRegistry.getScopes()
    )

  private val logger: Logger = thisLogger()

  @VisibleForTesting internal val users = CredentialedUserRoster()

  private val scope = AndroidCoroutineScope(this)

  init {
    // Offload the loading of user credentials from disk to background thread.
    scope.launch(Dispatchers.IO) {
      // For use in integration test to bypass Google Login.
      val testModeUser = System.getenv(TEST_GOOGLE_LOGIN_USER_KEY)
      if (testModeUser != null) {
        logger.info("Added fake Google user: $testModeUser")
        users.addUser(CredentialedUser(testModeUser))
        service<LoginStatusProvider>().updateStatus(LoginStatus.LoggedIn(testModeUser))
      } else {
        initializeUsers()
        if (isLoggedIn) {
          GoogleLoginState.trackEvent(GoogleLoginPluginEvent.EventKind.LOGGED_IN_ON_STUDIO_START)
        }
      }
    }
  }

  /**
   * Returns true if there is an active user with login credentials.
   *
   * (TODO b/271283740) remove special handling for test users.
   */
  override val isLoggedIn: Boolean
    get() =
      users.activeUser?.googleLoginState?.isLoggedIn == true ||
        System.getenv(TEST_GOOGLE_LOGIN_USER_KEY)?.equals(users.activeUser?.email) == true

  /** Returns a copy of the map of the current logged in users. */
  override val allUsers: Map<String, CredentialedUser>
    get() = users.allUsers

  /** Returns the active user. */
  override val activeUser: CredentialedUser?
    get() = users.activeUser

  override fun setActiveUser(userEmail: String) {
    users.setActiveUser(userEmail)
    service<LoginStatusProvider>().updateStatus(LoginStatus.LoggedIn(userEmail))
  }

  override suspend fun logIn(message: String?) =
    suspendCancellableCoroutine<Unit> { cont ->
      val lastActiveUser = users.activeUser
      users.removeActiveUser()
      val state =
        GoogleLoginState.create(
          studioClientInfo,
          oAuthScopes,
          AndroidPreferencesOAuthDataStore(),
          uiFacade,
          oAuthServer
        )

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
            loggedIn = state.logIn(message)
          }

          override fun onCancel() {
            notifyOnComplete()
          }

          override fun onSuccess() {
            notifyOnComplete()
          }

          private fun notifyOnComplete() {
            // TODO: add user preference to chose to use pop-up copy and paste dialog
            if (loggedIn) {
              scope.launch(Dispatchers.IO) {
                users.addUser(state.createCredentialedUser())
                service<LoginStatusProvider>().updateStatus(LoginStatus.LoggedIn(state.email))
                cont.resume(Unit)
              }
            } else {
              // Login failed (or aborted), so restore the last active user, if any
              restoreLastActiveUser()
              cont.resume(Unit)
            }
          }

          private fun restoreLastActiveUser() {
            if (lastActiveUser != null) {
              users.setActiveUser(lastActiveUser.email)
            }
          }
        }
      @Suppress("UnstableApiUsage") invokeAndWaitIfNeeded(ModalityState.any()) { task.queue() }
      cont.invokeOnCancellation { uiFacade.stop() }
    }

  override fun logIn(message: String?, loginCompletedCallback: IGoogleLoginCompletedCallback?) {
    scope
      .launch { logIn(message) }
      .invokeOnCompletion { loginCompletedCallback?.onLoginCompleted() }
  }

  override fun logOut(showPrompt: Boolean, isForced: Boolean): Boolean {
    val activeUser = users.activeUser ?: return false
    val loggedOut = activeUser.googleLoginState?.logOut(showPrompt, isForced) ?: true
    if (loggedOut) {
      logOutAllUsers(isForced)
      service<LoginStatusProvider>().updateStatus(LoginStatus.LoggedOut)
    }
    return loggedOut
  }

  /** Logs out all signed in users without popping up logout confirmation message. */
  private fun logOutAllUsers(forceLogout: Boolean) {
    users.allUsers.values.forEach { user -> user.googleLoginState?.logOut(false, forceLogout) }
    users.removeAllUsers()
  }

  private val currentProject: Project?
    get() {
      val activeWindow = WindowManagerEx.getInstanceEx().mostRecentFocusedWindow ?: return null
      return CommonDataKeys.PROJECT.getData(DataManager.getInstance().getDataContext(activeWindow))
    }

  /** An implementation of the [OAuthDataStore] interface using java preferences. */
  private inner class AndroidPreferencesOAuthDataStore : OAuthDataStore {
    override fun saveOAuthData(credentials: OAuthData) {
      loginPrefs.saveOAuthData(credentials)
    }

    override fun loadOAuthData(): OAuthData {
      val user = activeUser
      return if (user == null) {
        nullOAuthData
      } else {
        loginPrefs.loadOAuthData(user.email)
      }
    }

    override fun clearStoredOAuthData() {
      activeUser?.let { loginPrefs.clearStoredOAuthData(it.email) }
    }
  }

  private fun initializeUsers() {
    var activeUserString = loginPrefs.getActiveUser()
    val allUsers = loginPrefs.getStoredUsers()
    var removedUsers = ""
    allUsers.forEach { user ->
      // Add a new user, so that loadOAuth called from the GoogleLoginState constructor
      // will be able to create a customized key to get that user's OAuth data
      // This will be overwritten with new GoogleLoginState object
      users.addUser(CredentialedUser(user))

      // CredentialedUser's credentials will be updated from the persistent storage in
      // GoogleLoginState constructor
      val state =
        GoogleLoginState.create(
          studioClientInfo,
          oAuthScopes,
          AndroidPreferencesOAuthDataStore(),
          uiFacade,
          oAuthServer
        )
      val delegate = if (!state.isLoggedIn) null else state

      // delegate will be null if current scopes differ from scopes with users saved auth
      // credentials
      if (delegate == null) {
        removedUsers += "$user, "
        if (user == activeUserString) {
          activeUserString = null
        }
        users.removeUser(user)
        return@forEach
      }
      users.addUser(delegate.createCredentialedUser())
    }

    if (activeUserString == null) {
      users.removeActiveUser()
      notifyNoActiveUser()
    } else {
      try {
        users.setActiveUser(activeUserString!!)
        service<LoginStatusProvider>().updateStatus(LoginStatus.LoggedIn(activeUserString))
      } catch (ex: IllegalArgumentException) {
        logger.warn("Error while initiating users", ex)
        // Set no active user
        users.removeActiveUser()
        notifyNoActiveUser()
      }
    }

    // Log removed users
    if (removedUsers.isNotEmpty()) {
      logger.info(
        "The following user(s) had expired authentication scopes: $removedUsers and have been logged out."
      )
    }
  }

  override fun dispose() = Unit

  private fun GoogleLoginState.createCredentialedUser(): CredentialedUser {
    val credential = makeCredential()
    val userInfo = accountClient.getUserInfo(credential)
    val image = userInfo?.let { accountClient.getUserPicture(it) }
    return CredentialedUser(this, credential, userInfo?.name, image)
  }

  private fun notifyNoActiveUser() =
    service<LoginStatusProvider>()
      .updateStatus(
        if (users.allUsers.isEmpty()) LoginStatus.LoggedOut else LoginStatus.LoggedIn(null)
      )
}
