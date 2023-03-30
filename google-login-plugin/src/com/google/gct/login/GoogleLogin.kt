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
package com.google.gct.login

import com.android.tools.idea.io.grpc.ClientInterceptor
import com.google.api.client.auth.oauth2.AuthorizationCodeRequestUrl
import com.google.api.client.googleapis.auth.oauth2.GoogleOAuthConstants
import com.google.gct.login.common.OAuthData
import com.google.gct.login.common.OAuthDataStore
import com.google.gct.login.common.UiFacade
import com.google.gct.login.common.VerificationCodeHolder
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.ide.BrowserUtil
import com.intellij.ide.DataManager
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.invokeAndWaitIfNeeded
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.progress.util.AbstractProgressIndicatorExBase
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.wm.ex.ProgressIndicatorEx
import com.intellij.openapi.wm.ex.WindowManagerEx
import com.intellij.util.concurrency.AppExecutorUtil
import icons.GoogleLoginIcons
import java.io.IOException

const val TEST_GOOGLE_LOGIN_USER_KEY = "GOOGLE_LOGIN_USER"

interface GoogleLogin {
  val isLoggedIn: Boolean
  val allUsers: Map<String, CredentialedUser>
  val activeUser: CredentialedUser?

  /** Sets the active user if it is a logged in user. */
  fun setActiveUser(userEmail: String)

  /**
   * Opens an external browser to allow the user to sign in. If the user is already signed in, this
   * updates the user's credentials. If the logging process fails, a message dialog will pop up to
   * notify the user. If the logging process succeeds, a logging event will be fired.
   *
   * If not null, then [message] is displayed above the login dialog. This is for when the user is
   * presented the login dialog from doing something other than logging in, such as accessing Google
   * API services. It should say something like "Importing a project from Google Project Hosting
   * requires signing in."
   *
   * If not null, [loginCompletedCallback] called when the login either succeeds or fails.
   */
  fun logIn(message: String? = null, loginCompletedCallback: IGoogleLoginCompletedCallback? = null)

  /**
   * Logs out the active user and all other signed in users.
   *
   * [showPrompt] if true, opens a prompt asking if the user really wants to log out. If false, the
   * user is logged out
   * [isForced] used to log FORCE_LOGOUT metric if the logout is due to an issue with user authN/Z
   *
   * Returns true if the user was logged out or is already logged out, and false if the user chose
   * not to log out
   */
  fun logOut(showPrompt: Boolean = true, isForced: Boolean = false): Boolean

  // For java callers who were implemented before the conversion of this file to Kotlin.
  fun logIn() = logIn(null, null)
  fun logOut() = logOut(true)
  fun logOut(showPrompt: Boolean) = logOut(showPrompt, false) // used in ConnectToOnlineProjectPanel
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

  /**
   * Gets a gRpc interceptor that will insert the active user's authorization header.
   */
  fun getActiveUserAuthInterceptor(): ClientInterceptor = Interceptor { fetchOAuth2Token() }

  companion object {
    @JvmStatic
    val instance: GoogleLogin
      get() = service()
  }
}

private val LOG: Logger
  get() = Logger.getInstance(GoogleLogin::class.java)

/** Class that handles logging in to Google services. */
class GoogleLoginImpl : GoogleLogin {
  private val clientInfo: ClientInfo = getClientInfo()
  private val uiFacade = AndroidUiFacade(clientInfo.id)
  private val dataStore = AndroidPreferencesOAuthDataStore()
  private val users = CredentialedUserRoster()

  init {
    // Offload the loading of user credentials from disk to background thread.
    // This also avoids infinite recursive call to initialize this service because
    // the listeners are no longer triggered before the service is done initializing.
    AppExecutorUtil.getAppExecutorService().submit {
      addLoginListenersFromExtensionPoints()
      // For use in integration test to bypass Google Login.
      System.getenv(TEST_GOOGLE_LOGIN_USER_KEY)?.let { user ->
        LOG.info("Added fake Google user: $user")
        users.addUser(CredentialedUser(user))
      }
        ?: run {
          dataStore.initializeUsers()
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
  }

  override fun logIn(message: String?, loginCompletedCallback: IGoogleLoginCompletedCallback?) {
    val lastActiveUser = users.activeUser
    users.removeActiveUser()
    val state = createGoogleLoginState(false)

    @Suppress("UnstableApiUsage") val project = invokeAndWaitIfNeeded { currentProject }
    // We pass in the current project, which causes intelliJ to properly figure out the parent
    // window.
    // This keeps the cancel dialog on top and visible.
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
          loggedIn = state != null && state.logIn(message)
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
            users.addUser(CredentialedUser(state) { loginCompletedCallback?.onLoginCompleted() })
          } else {
            // Login failed (or aborted), so restore the last active user, if any
            restoreLastActiveUser()
            loginCompletedCallback?.onLoginCompleted()
          }
        }

        private fun restoreLastActiveUser() {
          if (lastActiveUser != null) {
            setActiveUser(lastActiveUser.email)
          }
        }
      }
      .queue()
  }

  override fun logOut(showPrompt: Boolean, isForced: Boolean): Boolean {
    val activeUser = users.activeUser ?: return false
    val loggedOut = activeUser.googleLoginState.logOut(showPrompt, isForced)
    if (loggedOut) {
      logOutAllUsers(isForced)
    }
    return loggedOut
  }

  /** Logs out all signed in users without popping up logout confirmation message. */
  private fun logOutAllUsers(forceLogout: Boolean) {
    users.allUsers.values.forEach { user -> user.googleLoginState.logOut(false, forceLogout) }
    users.removeAllUsers()
  }

  /** Gets all the implementations of [GoogleLoginListener] and registers them to `state`. */
  private fun addLoginListenersFromExtensionPoints() {
    GoogleLoginListener.EP_NAME.extensionList.forEach { listener ->
      users.addLoginListener(listener)
    }
  }

  /** Creates a new instance of [GoogleLoginState] */
  private fun createGoogleLoginState(initializingUsers: Boolean): GoogleLoginState? {
    val state =
      GoogleLoginState(
        clientInfo.id,
        clientInfo.info,
        OAuthScopeRegistry.getScopes(),
        AndroidPreferencesOAuthDataStore(),
        uiFacade,
        !initializingUsers   // Don't track login changes if the users are being initialized.
      )
    return if (initializingUsers && !state.isLoggedIn) {
      // Logs user out if oauth scope for active user's credentials
      // does not match the current scope
      null
    } else state
  }

  private val currentProject: Project?
    get() {
      val activeWindow = WindowManagerEx.getInstanceEx().mostRecentFocusedWindow ?: return null
      return CommonDataKeys.PROJECT.getData(DataManager.getInstance().getDataContext(activeWindow))
    }

  /**
   * Returns the Client Info for Android Studio in a
   * [com.google.gct.login.GoogleLoginImpl.ClientInfo].
   */
  private fun getClientInfo(): ClientInfo {
    val id = LoginContext.getId()
    val info = LoginContext.getInfo()
    if (!id.isNullOrBlank() && !info.isNullOrBlank()) {
      return ClientInfo(id, info)
    }
    throw IllegalStateException("The client information for Android Studio was not found")
  }

  /** The client information for an application. */
  private data class ClientInfo(val id: String, val info: String)

  /** An implementation of [UiFacade] using Swing dialogs and external browsers. */
  private class AndroidUiFacade(private val clientId: String) : UiFacade {
    @Volatile private var receiver: CancellableServerReceiver? = null

    fun stop() {
      val localreceiver = receiver
      if (localreceiver != null) {
        try {
          localreceiver.stop()
        } catch (e: IOException) {
          logErrorAndDisplayDialog("Google Login", e)
        }
      }
    }

    override fun obtainVerificationCodeFromExternalUserInteraction(
      title: String?
    ): VerificationCodeHolder? {
      val serverReceiver = CancellableServerReceiver().also { receiver = it }
      val redirectUrl =
        try {
          serverReceiver.redirectUri
        } catch (e: IOException) {
          logErrorAndDisplayDialog(title ?: "Google Login", e)
          return null
        }
      val authCodeRequestUrl =
        AuthorizationCodeRequestUrl(GoogleOAuthConstants.AUTHORIZATION_SERVER_URL, clientId)
          .setRedirectUri(redirectUrl)
          .setScopes(OAuthScopeRegistry.getScopes())
      BrowserUtil.browse(authCodeRequestUrl.build())
      val verificationCode =
        try {
          serverReceiver.waitForCode()
        } catch (e: RequestCancelledException) {
          return null
        } catch (e: IOException) {
          logErrorAndDisplayDialog(title ?: "Google Login", e)
          return null
        } finally {
          receiver = null
        }
      return VerificationCodeHolder(verificationCode, redirectUrl)
    }

    override fun showErrorDialog(title: String, message: String) {
      Messages.showErrorDialog(message, title)
    }

    override fun askYesOrNo(title: String, message: String): Boolean {
      var updatedMessage = message
      if (message == "Are you sure you want to sign out?") {
        updatedMessage += " This will sign out all logged in users."
      }
      return Messages.showYesNoDialog(updatedMessage, title, GoogleLoginIcons.GOOGLE_FAVICON) ==
        Messages.YES
    }

    override fun notifyStatusIndicator() {}

    // TODO: update code to specify parent
    private fun logErrorAndDisplayDialog(title: String, exception: Exception) {
      LOG.error(exception.message, exception)
      GoogleLoginUtils.showErrorDialog(exception.message ?: "Unknown error", title)
    }
  }

  /** An implementation of the [OAuthDataStore] interface using java preferences. */
  private inner class AndroidPreferencesOAuthDataStore : OAuthDataStore {
    override fun saveOAuthData(credentials: OAuthData) {
      GoogleLoginPrefs.saveOAuthData(credentials)
    }

    override fun loadOAuthData(): OAuthData {
      return GoogleLoginPrefs.loadOAuthData()
    }

    override fun clearStoredOAuthData() {
      GoogleLoginPrefs.clearStoredOAuthData()
    }

    fun initializeUsers() {
      var activeUserString = GoogleLoginPrefs.getActiveUser()
      val allUsers = GoogleLoginPrefs.getStoredUsers()
      var removedUsers = ""
      allUsers.forEach { user ->
        // Add a new user, so that loadOAuth called from the GoogleLoginState constructor
        // will be able to create a customized key to get that user's OAuth data
        // This will be overwritten with new GoogleLoginState object
        users.addUser(CredentialedUser(user))

        // CredentialedUser's credentials will be updated from the persistent storage in
        // GoogleLoginState constructor
        val delegate = createGoogleLoginState(true)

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
        users.addUser(CredentialedUser(delegate, null /*loginCompletedCallback*/))
      }
      if (activeUserString == null) {
        users.removeActiveUser()
      } else {
        try {
          users.setActiveUser(activeUserString!!)
        } catch (ex: IllegalArgumentException) {
          LOG.warn("Error while initiating users", ex)
          // Set no active user
          users.removeActiveUser()
        }
      }

      // Log removed users
      if (!removedUsers.isEmpty()) {
        LOG.info(
          "The following user(s) had expired authentication scopes: $removedUsers and have been logged out."
        )
      }
    }
  }
}
