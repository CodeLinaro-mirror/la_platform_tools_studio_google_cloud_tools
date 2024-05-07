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
import com.google.common.annotations.VisibleForTesting
import com.google.gct.login2.GoogleLoginUtils.showErrorDialog
import com.google.gct.login2.common.AuthorizationCodeHolder
import com.google.gct.login2.common.LoginCallbackHandler
import com.google.gct.login2.common.UiFacade
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.ui.MessageDialogBuilder
import java.io.IOException
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse

private const val AUTH_SUCCESS_LANDING_PAGE =
  "https://developer.android.com/studio/login.html?success=true"
private const val AUTH_FAILURE_LANDING_PAGE =
  "https://developer.android.com/studio/login.html?success=false"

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
  ) =
    interactWithBrowser(
      scopes,
      preferredUser,
      featureHandlers,
      AUTH_SUCCESS_LANDING_PAGE,
      AUTH_FAILURE_LANDING_PAGE,
      authorizationCodeCallback,
    )

  @VisibleForTesting
  fun interactWithBrowser(
    scopes: Collection<String>,
    preferredUser: String?,
    featureHandlers: List<LoginCallbackHandler>,
    authSuccessLandingPage: String?,
    authFailureLandingPage: String?,
    authorizationCodeCallback: (AuthorizationCodeHolder) -> Credential?,
  ): Boolean {
    val handler =
      AuthorizationCodeLoginCallbackHandler(clientId, scopes, preferredUser) {
        authorizationCodeCallback(it).also { credential -> server?.credential = credential }
      }
    val handlers = listOf(handler) + featureHandlers
    server = CancellableRedirectServer(-1, handlers, authSuccessLandingPage, authFailureLandingPage)
    try {
      server?.start()
      server?.await()
    } catch (e: RequestCancelledException) {
      return false
    } catch (e: IOException) {
      logErrorAndDisplayDialog(e)
      return false
    } finally {
      server = null
    }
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
      authorizationCodeCallback(authorizationCodeHolder)
      return true
    }
  }
}
