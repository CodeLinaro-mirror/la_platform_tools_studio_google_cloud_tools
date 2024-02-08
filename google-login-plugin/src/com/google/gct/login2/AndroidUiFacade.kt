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
import com.google.api.client.googleapis.auth.oauth2.GoogleOAuthConstants
import com.google.gct.login2.common.AuthorizationCodeHolder
import com.google.gct.login2.common.UiFacade
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.ui.MessageDialogBuilder
import java.io.IOException

/** An implementation of [UiFacade] using Swing dialogs and external browsers. */
internal class AndroidUiFacade(private val clientId: String) : UiFacade {
  @Volatile private var receiver: CancellableServerReceiver? = null

  override fun stop() {
    try {
      receiver?.stop()
    } catch (e: IOException) {
      logErrorAndDisplayDialog(e)
    }
  }

  /**
   * Under the hood, we first generate a code verifier & challenge and second we send a request to
   * Google's OAuth 2.0 server.
   */
  override fun obtainAuthorizationCode(
    scopes: MutableCollection<String>,
    preferredUser: String?,
  ): AuthorizationCodeHolder? {
    val serverReceiver = CancellableServerReceiver().also { receiver = it }
    val redirectUrl =
      try {
        serverReceiver.redirectUri
      } catch (e: IOException) {
        logErrorAndDisplayDialog(e)
        return null
      }

    val pkce = Pkce()
    val authCodeRequestUrl =
      AuthorizationCodeRequestUrl(GoogleOAuthConstants.AUTHORIZATION_SERVER_URL, clientId)
        .setRedirectUri(redirectUrl)
        .setScopes(scopes)
        .set("login_hint", preferredUser)
        .apply {
          codeChallenge = pkce.getChallenge()
          codeChallengeMethod = pkce.getChallengeMethod()
        }
    BrowserUtil.browse(authCodeRequestUrl.build())
    val authorizationCode =
      try {
        serverReceiver.waitForCode()
      } catch (e: RequestCancelledException) {
        return null
      } catch (e: IOException) {
        logErrorAndDisplayDialog(e)
        return null
      } finally {
        receiver = null
      }
    return AuthorizationCodeHolder(authorizationCode, redirectUrl, pkce.getCodeVerifier())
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
}
