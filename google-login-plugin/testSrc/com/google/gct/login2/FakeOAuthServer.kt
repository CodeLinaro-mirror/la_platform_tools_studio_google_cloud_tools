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

import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.http.HttpRequestInitializer
import com.google.api.client.http.HttpTransport
import com.google.api.client.json.JsonFactory
import com.google.api.services.oauth2.model.Userinfo
import com.google.gct.login2.common.AuthorizationCodeHolder

internal const val TEST_EMAIL = "test_user@gmail.com"

open class FakeOAuthServer : OAuthServer {
  private var userInfoResponse = Userinfo().setEmail(TEST_EMAIL)
  private var tokenResponse =
    GoogleTokenResponse().apply {
      refreshToken = "refreshToken"
      accessToken = "accessToken"
      expiresInSeconds = 100
    }

  override fun getToken(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    clientSecrets: GoogleClientSecrets,
    authorizationCodeHolder: AuthorizationCodeHolder,
  ) = tokenResponse

  override fun revokeToken(token: String) = Unit

  override fun refreshToken(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    clientSecrets: GoogleClientSecrets,
    refreshToken: String,
  ): GoogleTokenResponse = tokenResponse

  override fun retrieveUserInfo(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    credential: HttpRequestInitializer,
  ): Userinfo = userInfoResponse

  fun setUserInfoResponse(userInfo: Userinfo) {
    this.userInfoResponse = userInfo
  }

  fun setTokenResponse(token: GoogleTokenResponse) {
    this.tokenResponse = token
  }
}
