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

import com.google.api.client.auth.oauth2.AuthorizationCodeRequestUrl
import com.google.api.client.auth.oauth2.Credential
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeRequestUrl
import com.google.api.client.googleapis.auth.oauth2.GoogleOAuthConstants
import com.google.api.client.http.HttpRequestFactory
import com.google.api.client.repackaged.com.google.common.annotations.VisibleForTesting
import com.google.common.base.Strings
import com.google.gct.login.ui.GoogleLoginCopyAndPasteDialog
import com.google.gdt.eclipse.login.common.OAuthData
import com.google.gdt.eclipse.login.common.OAuthDataStore
import com.google.gdt.eclipse.login.common.UiFacade
import com.google.gdt.eclipse.login.common.VerificationCodeHolder
import com.intellij.ide.BrowserUtil
import com.intellij.ide.DataManager
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.progress.util.AbstractProgressIndicatorExBase
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.wm.ex.ProgressIndicatorEx
import com.intellij.openapi.wm.ex.WindowManagerEx
import icons.GoogleLoginIcons
import java.io.IOException

/**
 * Class that handles logging in to Google services.
 */
// TODO: explore changing class to an application service
class GoogleLogin private constructor() {
  private val clientInfo = getClientInfo()
  private val uiFacade = AndroidUiFacade(clientInfo.id)
  private val dataStore = AndroidPreferencesOAuthDataStore()
  private val users = CredentialedUserRoster()

  init {
    addLoginListenersFromExtensionPoints()
  }

  /**
   * Returns an HttpRequestFactory object that has been signed with the active user's
   * authentication headers to use to make http requests. If the user has not
   * signed in, this method will block and pop up the login dialog to the user.
   * If the user cancels signing in, this method will return null.
   *
   * If the access token that was used to sign this transport was revoked or
   * has expired, then execute() invoked on Request objects constructed from
   * this transport will throw an exception, for example,
   * "com.google.api.client.http.HttpResponseException: 401 Unauthorized"
   *
   * [message] is to display in the login dialog if the user needs
   * to log in to complete this action. If null, then no message area
   * is created. See [logIn]
   *
   * Returns an HttpRequestFactory object that has been signed with the active user's
   * authentication headers or null if there is no active user.
   */
  @JvmOverloads
  fun createRequestFactory(message: String? = null): HttpRequestFactory? {
    val activeUser = users.activeUser
      ?: // TODO: prompt user to select an existing user or sign in
      return null
    return activeUser.googleLoginState.createRequestFactory(message)
  }

  /**
   * Makes a request to get an OAuth2 access token from the OAuth2 refresh token
   * if it is expired.
   *
   * Returns an OAuth2 token, or null if there was an error or no active user
   */
  fun fetchAccessToken() = users.activeUser?.googleLoginState?.fetchAccessToken()

  /**
   * Returns the OAuth2 Client ID for the active user.
   */
  fun fetchOAuth2ClientId() = users.activeUser?.googleLoginState?.fetchOAuth2ClientId()

  /**
   * Makes a request to get an OAuth2 access token from the OAuth2 refresh
   * token. This token is short lived.
   *
   * Returns an OAuth2 token, or null if there was an error or if there is
   * active user.
   *
   * Throws [IOException] if something goes wrong while fetching the token.
   */
  @Throws(IOException::class)
  fun fetchOAuth2Token() = users.activeUser?.googleLoginState?.fetchOAuth2Token()

  /**
   * Returns the credentials of the active user. If there is no active user,
   * returns credentials with the access token and refresh token set to null.
   */
  val credential: Credential?
    get() = users.activeUser?.googleLoginState?.credential

  /**
   * Returns the active user's email address, or null if there is no active user,
   */
  val email: String?
    get() = users.activeUser?.googleLoginState?.email

  /**
   * Returns true if the plugin was able to connect to the internet to try to
   * verify the stored oauth credentials at start up or false otherwise.
   */
  val isConnected: Boolean
    get() = users.activeUser?.googleLoginState?.isConnected == true

  /**
   * Verifies whether there is an active user of not.
   * Returns true if there is an active user, false otherwise.
   */
  val isLoggedIn: Boolean
    get() = users.isActiveUserAvailable

  /**
   * Opens an external browser to allow the user to sign in.
   * If the user is already signed in, this updates the user's credentials.
   * If the logging process fails, a message dialog will pop up to notify
   * the user. If the logging process succeeds, a logging event will be fired.
   *
   * If not null, then [message] is displayed above the
   * login dialog. This is for when the user is presented
   * the login dialog from doing something other than logging in, such
   * as accessing Google API services. It should say something like
   * "Importing a project from Google Project Hosting requires signing
   * in."
   *
   * If not null, then [loginCompletedCallback] is called when the login
   * either succeeds or fails.
   */
  @JvmOverloads
  fun logIn(
    message: String? = null,
    loginCompletedCallback: IGoogleLoginCompletedCallback? = null
  ) {
    val lastActiveUser = users.activeUser
    users.removeActiveUser()
    val state = createGoogleLoginState(false)

    // We pass in the current project, which causes intelliJ to properly figure out the parent window.
    // This keeps the cancel dialog on top and visible.
    object : Task.Modal(currentProject, "Please sign in via the opened browser...", true) {
      private var loggedIn = false
      override fun run(indicator: ProgressIndicator) {
        indicator.isIndeterminate = true
        if (indicator !is ProgressIndicatorEx) {
          return
        }
        indicator.addStateDelegate(object : AbstractProgressIndicatorExBase() {
          override fun cancel() {
            uiFacade.stop()
            super.cancel()
          }
        })
        loggedIn = state != null && state.logInWithLocalServer(message)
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
    }.queue()
  }

  /**
   * Logs out the active user by popping up a question dialog asking if the active user really
   * wants to quit. If the active user chooses to sign out, signs out the active user and all other
   * signed in users.
   *
   * Returns true if the user logged out, false otherwise
   */
  fun logOut(): Boolean {
    val activeUser = users.activeUser ?: return false
    val loggedOut = activeUser.googleLoginState.logOut()
    if (loggedOut) {
      logOutAllUsers()
    }
    return loggedOut
  }

  /**
   * Logs out the active user and all other signed in users.
   *
   * If [showPrompt] is true, opens a prompt asking if the user really wants
   * to log out. If false, the user is logged out
   *
   * Returns true if the user was logged out or is already logged out, and false
   * if the user chose not to log out
   */
  fun logOut(showPrompt: Boolean): Boolean {
    val activeUser = users.activeUser ?: return false
    val loggedOut = activeUser.googleLoginState.logOut(showPrompt)
    if (loggedOut) {
      logOutAllUsers()
    }
    return loggedOut
  }

  /**
   * Sets the active user to `userEmail` if `userEmail` is a logged
   * in user.
   */
  fun setActiveUser(userEmail: String) {
    users.setActiveUser(userEmail)
  }

  /**
   * Returns a copy of the map of the current logged in users.
   */
  val allUsers: LinkedHashMap<String, CredentialedUser>
    get() = users.allUsers

  /**
   * Returns the active user.
   */
  val activeUser: CredentialedUser?
    get() = users.activeUser

  /**
   * Logs out all signed in users without popping up logout confirmation message.
   */
  private fun logOutAllUsers() {
    users.allUsers.values.forEach { user ->
      user.googleLoginState.logOut(false /* showPrompt */)
    }
    users.removeAllUsers()
  }

  /**
   * Gets all the implementations of  [GoogleLoginListener] and registers them to
   * `state`.
   */
  private fun addLoginListenersFromExtensionPoints() {
    GoogleLoginListener.EP_NAME.extensionList.forEach { listener ->
      users.addLoginListener(listener)
    }
  }

  /**
   * Creates a new instance of [GoogleLoginState]
   */
  private fun createGoogleLoginState(initializingUsers: Boolean): GoogleLoginState? {
    val state = GoogleLoginState(
      clientInfo.id,
      clientInfo.info,
      OAuthScopeRegistry.getScopes(),
      AndroidPreferencesOAuthDataStore(),
      uiFacade
    )
    return if (initializingUsers && !state.isLoggedIn) {
      // Logs user out if oauth scope for active user's credentials
      // does not match the current scope
      null
    } else state
  }

  /**
   * The client information for an application.
   */
  private data class ClientInfo(val id: String, val info: String)

  /**
   * An implementation of [UiFacade] using Swing dialogs and external browsers.
   */
  private class AndroidUiFacade(private val clientId: String) : UiFacade {
    @Volatile
    private var receiver: CancellableServerReceiver? = null

    override fun obtainVerificationCodeFromUserInteraction(title: String, authCodeRequestUrl: GoogleAuthorizationCodeRequestUrl): String? {
      val dialog = GoogleLoginCopyAndPasteDialog(authCodeRequestUrl, "Google Login")
      dialog.show()
      return if (dialog.exitCode == DialogWrapper.CANCEL_EXIT_CODE) {
        null
      } else Strings.emptyToNull(dialog.verificationCode)
    }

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

    override fun obtainVerificationCodeFromExternalUserInteraction(title: String?): VerificationCodeHolder? {
      val serverReceiver = CancellableServerReceiver().also { receiver = it }
      val redirectUrl = try {
        serverReceiver.redirectUri
      } catch (e: IOException) {
        logErrorAndDisplayDialog(title ?: "Google Login", e)
        return null
      }
      val authCodeRequestUrl = AuthorizationCodeRequestUrl(GoogleOAuthConstants.AUTHORIZATION_SERVER_URL, clientId)
        .setRedirectUri(redirectUrl)
        .setScopes(OAuthScopeRegistry.getScopes())
      BrowserUtil.browse(authCodeRequestUrl.build())
      val verificationCode = try {
        serverReceiver.waitForCode()
      } catch (e: RequestCancelledException) {
        GoogleLoginUtils.showErrorDialog("Login cancelled.", "Google Login")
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
      return Messages.showYesNoDialog(updatedMessage, title, GoogleLoginIcons.GOOGLE_FAVICON) == Messages.YES
    }

    override fun notifyStatusIndicator() {}
  }

  /**
   * An implementation of the [OAuthDataStore] interface using java preferences.
   */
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

        // CredentialedUser's credentials will be updated from the persistent storage in GoogleLoginState constructor
        val delegate = createGoogleLoginState(true)

        // delegate will be null if current scopes differ from scopes with users saved auth credentials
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

  companion object {
    private var instance: GoogleLogin? = null
    val LOG = Logger.getInstance(GoogleLogin::class.java)

    /**
     * Gets the [GoogleLogin] object.
     */
    @JvmStatic
    fun getInstance(): GoogleLogin {
      if (instance == null) {
        instance = GoogleLogin()
        instance!!.dataStore.initializeUsers()
      }
      return instance!!
    }

    @JvmStatic
    @VisibleForTesting
    fun setInstance(newInstance: GoogleLogin?) {
      instance = newInstance
    }

    /**
     * Displays a dialog to prompt the user to login into Google Services
     * if there is current no active user. Does nothing if there is an active
     * user. This function must be called from the event dispatch thread (EDT).
     *
     * If not null, [message] would be the title of the dialog.
     * If not null, then [callback] is called when the login
     * either succeeds or fails.
     *
     * Throws [InvalidThreadTypeException]
     */
    @JvmStatic
    @Throws(InvalidThreadTypeException::class)
    fun promptToLogIn(message: String?, callback: IGoogleLoginCompletedCallback?) {
      if (!instance!!.isLoggedIn) {
        if (ApplicationManager.getApplication().isDispatchThread) {
          getInstance().logIn(message, callback)
        } else {
          throw InvalidThreadTypeException("promptToLogin")
        }
      }
    }

    private val currentProject: Project?
      get() {
        val activeWindow = WindowManagerEx.getInstanceEx().mostRecentFocusedWindow ?: return null
        return CommonDataKeys.PROJECT.getData(DataManager.getInstance().getDataContext(activeWindow))
      }

    /**
     * Returns the Client Info for Android Studio in a [com.google.gct.login.GoogleLogin.ClientInfo].
     */
    private fun getClientInfo(): ClientInfo {
      val id = LoginContext.getId()
      val info = LoginContext.getInfo()
      if (id != null && !id.trim { it <= ' ' }.isEmpty() && info != null && !info.trim { it <= ' ' }.isEmpty()) {
        return ClientInfo(id, info)
      }
      throw IllegalStateException("The client information for Android Studio was not found")
    }

    // TODO: update code to specify parent
    private fun logErrorAndDisplayDialog(title: String, exception: Exception) {
      LOG.error(exception.message, exception)
      GoogleLoginUtils.showErrorDialog(exception.message!!, title)
    }
  }
}
