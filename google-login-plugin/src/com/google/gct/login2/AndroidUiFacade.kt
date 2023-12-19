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
import com.google.gct.login2.common.UiFacade
import com.google.gct.login2.common.VerificationCodeHolder
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.ui.Messages
import icons.GoogleLoginIcons
import java.io.IOException

/** An implementation of [UiFacade] using Swing dialogs and external browsers. */
internal class AndroidUiFacade(private val clientId: String) : UiFacade {
  @Volatile private var receiver: CancellableServerReceiver? = null

  override fun stop() {
    try {
      receiver?.stop()
    } catch (e: IOException) {
      logErrorAndDisplayDialog("Google Login", e)
    }
  }

  override fun obtainVerificationCodeFromExternalUserInteraction(
    title: String?,
    scopes: MutableCollection<String>,
    preferredUser: String?
  ): VerificationCodeHolder? {
    val serverReceiver = CancellableServerReceiver().also { receiver = it }
    val redirectUrl =
      try {
        serverReceiver.redirectUri
      } catch (e: IOException) {
        logErrorAndDisplayDialog(title ?: "Google Login", e)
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
        logErrorAndDisplayDialog(title ?: "Google Login", e)
        return null
      } finally {
        receiver = null
      }
    return VerificationCodeHolder(authorizationCode, redirectUrl, pkce.getCodeVerifier())
  }

  override fun showErrorDialog(title: String, message: String) {
    GoogleLoginUtils.showErrorDialog(message, title)
  }

  // TODO: update code to specify parent
  private fun logErrorAndDisplayDialog(title: String, exception: Exception) {
    thisLogger().warn(exception.message, exception)
    GoogleLoginUtils.showErrorDialog(exception.message ?: "Unknown error", title)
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
}
