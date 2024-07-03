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

import com.google.api.client.auth.oauth2.ClientParametersAuthentication
import com.google.api.client.auth.oauth2.RefreshTokenRequest
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeTokenRequest
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.http.GenericUrl
import com.google.api.client.http.HttpRequestInitializer
import com.google.api.client.http.HttpTransport
import com.google.api.client.json.JsonFactory
import com.google.api.services.oauth2.Oauth2
import com.google.api.services.oauth2.model.Userinfo
import com.google.gct.login2.common.AuthorizationCodeHolder
import com.intellij.openapi.application.ApplicationNamesInfo
import com.intellij.util.io.HttpRequests
import java.io.IOException
import org.apache.http.entity.ContentType

interface OAuthServer {
  /** Exchanges the given verification code for a OAuth token. */
  @Throws(IOException::class)
  fun getToken(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    clientSecrets: GoogleClientSecrets,
    authorizationCodeHolder: AuthorizationCodeHolder,
  ): GoogleTokenResponse

  /** Revokes the given [token]. */
  fun revokeToken(token: String)

  /** Refreshes the access token. */
  fun refreshToken(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    clientSecrets: GoogleClientSecrets,
    refreshToken: String,
  ): GoogleTokenResponse

  /** Retrieves the user info given the user credentials. */
  fun retrieveUserInfo(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    credential: HttpRequestInitializer,
  ): Userinfo
}

private val testServerRootUrl = System.getProperty("oauth.use.local.server.for.test")
private const val OAUTH_SERVER_ROOT_URL = "https://oauth2.googleapis.com"

internal val tokenUrl
  get() = "${testServerRootUrl ?: OAUTH_SERVER_ROOT_URL}/token"
private val revokeUrl
  get() = "${testServerRootUrl ?: OAUTH_SERVER_ROOT_URL}/revoke"

object GoogleOAuthServer : OAuthServer {
  override fun getToken(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    clientSecrets: GoogleClientSecrets,
    authorizationCodeHolder: AuthorizationCodeHolder,
  ): GoogleTokenResponse {
    return GoogleAuthorizationCodeTokenRequest(
        transport,
        jsonFactory,
        tokenUrl,
        clientSecrets.details.clientId,
        clientSecrets.details.clientSecret,
        authorizationCodeHolder.authorizationCode,
        authorizationCodeHolder.redirectUrl,
      )
      .apply { set("code_verifier", authorizationCodeHolder.codeVerifier) }
      .execute()
  }

  override fun revokeToken(token: String) {
    val url = "$revokeUrl?token=$token"
    HttpRequests.post(url, ContentType.APPLICATION_FORM_URLENCODED.toString())
      .productNameAsUserAgent()
      .connectTimeout(3000)
      .write(
        ""
      ) // Setting content-length is required but not taken for some reason, so empty body here.
  }

  override fun refreshToken(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    clientSecrets: GoogleClientSecrets,
    refreshToken: String,
  ): GoogleTokenResponse {
    val request =
      RefreshTokenRequest(transport, jsonFactory, GenericUrl(tokenUrl), refreshToken).apply {
        clientAuthentication =
          ClientParametersAuthentication(
            clientSecrets.details.clientId,
            clientSecrets.details.clientSecret,
          )
      }
    return request.executeUnparsed().parseAs(GoogleTokenResponse::class.java)
  }

  override fun retrieveUserInfo(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    credential: HttpRequestInitializer,
  ): Userinfo {
    val appName = ApplicationNamesInfo.getInstance().fullProductName
    val oauth2 =
      Oauth2.Builder(transport, jsonFactory, credential)
        .apply {
          rootUrl = testServerRootUrl ?: rootUrl
          applicationName = appName
        }
        .build()
    return oauth2.userinfo().get().execute()
  }
}
