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
package com.google.gct.login

import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeTokenRequest
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.http.HttpRequestInitializer
import com.google.api.client.http.HttpTransport
import com.google.api.client.json.JsonFactory
import com.google.api.services.oauth2.Oauth2
import com.google.api.services.oauth2.model.Userinfoplus
import com.google.gct.login.common.VerificationCodeHolder
import com.intellij.openapi.application.ApplicationNamesInfo
import java.io.IOException

interface OAuthServer {
  /** Exchanges the given verification code for a OAuth token. */
  @Throws(IOException::class)
  fun getToken(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    clientSecrets: GoogleClientSecrets,
    verificationCodeHolder: VerificationCodeHolder
  ): GoogleTokenResponse

  /** Retrieves the user info given the user credentials. */
  fun retrieveUserInfo(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    credential: HttpRequestInitializer
  ): Userinfoplus
}

object GoogleOAuthServer : OAuthServer {
  override fun getToken(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    clientSecrets: GoogleClientSecrets,
    verificationCodeHolder: VerificationCodeHolder
  ): GoogleTokenResponse {
    return GoogleAuthorizationCodeTokenRequest(
        transport,
        jsonFactory,
        clientSecrets.details.clientId,
        clientSecrets.details.clientSecret,
        verificationCodeHolder.verificationCode,
        verificationCodeHolder.redirectUrl
      )
      .execute()
  }

  override fun retrieveUserInfo(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    credential: HttpRequestInitializer
  ): Userinfoplus {
    val appName = ApplicationNamesInfo.getInstance().fullProductName
    val oauth2 =
      Oauth2.Builder(transport, jsonFactory, credential).setApplicationName(appName).build()
    return oauth2.userinfo().get().execute()
  }
}
