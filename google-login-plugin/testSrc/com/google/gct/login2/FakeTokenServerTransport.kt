/*
 * Copyright (C) 2024 The Android Open Source Project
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

import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.googleapis.testing.TestUtils
import com.google.api.client.http.LowLevelHttpRequest
import com.google.api.client.http.LowLevelHttpResponse
import com.google.api.client.testing.http.MockHttpTransport
import com.google.api.client.testing.http.MockLowLevelHttpRequest
import com.google.api.client.testing.http.MockLowLevelHttpResponse
import com.google.gson.Gson
import java.io.IOException

internal const val DEFAULT_REFRESH_TOKEN = "refresh_token"
internal const val DEFAULT_ACCESS_TOKEN = "access_token"
internal const val REFRESHED_ACCESS_TOKEN = "refreshed_access_token"

internal const val TEST_EMAIL = "test_user@gmail.com"

/**
 * Test transport that simulates Google's token server for either getting new refresh+access tokens
 * or refreshing tokens.
 */
class FakeTokenServerTransport(var mode: Mode = Mode.NORMAL) : MockHttpTransport() {
  var email = TEST_EMAIL

  override fun buildRequest(method: String?, url: String?): LowLevelHttpRequest {
    return object : MockLowLevelHttpRequest(url) {
      override fun execute(): LowLevelHttpResponse {
        when (mode) {
          Mode.NORMAL,
          Mode.EXPIRE -> {
            val content = this.contentAsString
            val query = TestUtils.parseQuery(content)
            val responseContent =
              when (val foundRefreshToken = query["refresh_token"]) {
                DEFAULT_REFRESH_TOKEN -> {
                  // request token refresh
                  GoogleTokenResponse().apply {
                    refreshToken = foundRefreshToken
                    accessToken = REFRESHED_ACCESS_TOKEN
                    expiresInSeconds = 3599
                    tokenType = "Bearer"
                  }
                }
                null -> {
                  // request new refresh+access tokens
                  GoogleTokenResponse().apply {
                    refreshToken = DEFAULT_REFRESH_TOKEN
                    accessToken = DEFAULT_ACCESS_TOKEN
                    expiresInSeconds = if (mode == Mode.NORMAL) 3599 else 15
                    tokenType = "Bearer"
                    idToken = createJwtIdToken(email)
                  }
                }
                else -> {
                  throw IOException("Refresh token ($foundRefreshToken) is not recognized.")
                }
              }

            return MockLowLevelHttpResponse().apply {
              contentType = "application/json; charset=UTF-8"
              setContent(Gson().toJson(responseContent))
            }
          }
          Mode.ERROR -> {
            return MockLowLevelHttpResponse()
              .setStatusCode(401) // Unauthorized :401
              .setContent(
                "{\"error\": \"invalid_grant\", \"error_description\": \"Token has expired.\"}"
              )
          }
        }
      }
    }
  }

  enum class Mode {
    ERROR,
    NORMAL,
    EXPIRE,
  }
}
