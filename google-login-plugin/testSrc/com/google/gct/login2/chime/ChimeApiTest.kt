/*
 * Copyright (C) 2025 The Android Open Source Project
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
package com.google.gct.login2.chime

import com.google.api.client.auth.oauth2.Credential
import com.google.api.client.http.HttpTransport
import com.google.api.client.http.LowLevelHttpRequest
import com.google.api.client.http.LowLevelHttpResponse
import com.google.api.client.testing.http.MockLowLevelHttpResponse
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.mockito.kotlin.mock

class ChimeApiTest {

  private val cred: Credential = mock()
  private val fakeTransport =
    object : HttpTransport() {
      override fun buildRequest(p0: String?, p1: String?): LowLevelHttpRequest {
        return object : LowLevelHttpRequest() {
          override fun addHeader(p0: String, p1: String) = Unit

          override fun execute(): LowLevelHttpResponse {
            return MockLowLevelHttpResponse().apply {
              this.statusCode = 200
              val response =
                """
              {
                "preferenceResult": [{
                  "preferenceKey": {
                    "preferenceKey": "ANDROID_STUDIO_PROMOTIONAL"
                  },
                  "preference": "DROP",
                  "source": "BEHAVIOR_DEFAULT",
                  "preferenceVersionTimestampUsec": "1",
                  "consentState": "NOT_APPLICABLE"
                }]
              }
            """
                  .trimIndent()
              this.content = response.byteInputStream()
            }
          }
        }
      }
    }
  private val chimeApi = HttpChimeApi(fakeTransport) { cred }

  @Test
  fun testChimeApiReturnsFalseForFirstAttempt() {
    val status = chimeApi.getOptInStatus()
    assertThat(status).isEqualTo(false)
  }
}
