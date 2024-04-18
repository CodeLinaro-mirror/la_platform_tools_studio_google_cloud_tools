/*
 * Copyright (C) 2023 The Android Open Source Project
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

import com.google.api.client.auth.oauth2.AuthorizationCodeRequestUrl
import com.google.api.client.auth.oauth2.Credential
import com.google.api.client.googleapis.auth.oauth2.GoogleOAuthConstants
import com.google.gct.login2.GoogleLoginUtils.showErrorDialog
import com.google.gct.login2.common.AuthorizationCodeHolder
import com.google.gct.login2.common.LoginCallbackHandler
import com.google.gct.login2.common.UiFacade
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.ui.MessageDialogBuilder
import java.io.IOException
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse

/** An implementation of [UiFacade] using Swing dialogs and external browsers. */
internal class AndroidUiFacade(private val clientId: String) : UiFacade {
  @Volatile private var server: CancellableRedirectServer? = null

  override fun stop() {
    try {
      server?.stop()
    } catch (e: IOException) {
      logErrorAndDisplayDialog(e)
    }
  }

  override fun interactWithBrowser(
    scopes: Collection<String>,
    preferredUser: String?,
    featureHandlers: List<LoginCallbackHandler>,
    authorizationCodeCallback: (AuthorizationCodeHolder) -> Credential?,
  ): Boolean {
    val handler =
      AuthorizationCodeLoginCallbackHandler(clientId, scopes, preferredUser) {
        authorizationCodeCallback(it).also { credential -> server?.credential = credential }
      }
    val handlers = listOf(handler) + featureHandlers
    server = CancellableRedirectServer(handlers = handlers)
    server?.start()
    server?.await()
    return true
  }

  override fun showErrorDialog(title: String, message: String) {
    GoogleLoginUtils.showErrorDialog(message, title)
  }

  override fun askYesOrNo(title: String, message: String): Boolean {
    return MessageDialogBuilder.yesNo(title, message).guessWindowAndAsk()
  }

  private fun logErrorAndDisplayDialog(exception: Exception) {
    thisLogger().warn(exception.message, exception)
    GoogleLoginUtils.showErrorDialog(exception.message ?: "Unknown error", "Google Login")
  }

  private class AuthorizationCodeLoginCallbackHandler(
    private val clientId: String,
    private val scopes: Collection<String>,
    private val preferredUser: String?,
    private val authorizationCodeCallback: (AuthorizationCodeHolder) -> Credential?,
  ) : LoginCallbackHandler {
    private val callbackPath = "/CALLBACK_AUTH"
    private val pkce = Pkce()
    private var redirectUri = ""

    /** Returns a redirect URL to the login page. */
    override fun getUrl(host: String, port: Int, authUser: Int, credential: Credential?): String {
      redirectUri = "http://$host:$port$callbackPath"
      return AuthorizationCodeRequestUrl(GoogleOAuthConstants.AUTHORIZATION_SERVER_URL, clientId)
        .setRedirectUri(redirectUri)
        .setScopes(scopes)
        .set("login_hint", preferredUser)
        .apply {
          codeChallenge = pkce.getChallenge()
          codeChallengeMethod = pkce.getChallengeMethod()
        }
        .build()
    }

    override fun canHandle(callbackPath: String): Boolean = this.callbackPath == callbackPath

    /** Update credentials for [server] with callbacks from the login page. */
    override fun handle(request: HttpServletRequest, response: HttpServletResponse): Boolean {
      val authorizationCodeHolder =
        AuthorizationCodeHolder(request.getParameter("code"), redirectUri, pkce.getCodeVerifier())
      try {
        authorizationCodeCallback(authorizationCodeHolder)
      } catch (e: IOException) {
        showErrorDialog(
          "Error while signing in",
          "An error occurred while trying to sign in: " + e.message,
        )
        thisLogger().warn("Could not sign in", e)
      }
      return true
    }
  }
}
