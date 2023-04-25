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

import com.android.testutils.MockitoKt.mock
import com.android.testutils.MockitoKt.whenever
import com.android.testutils.VirtualTimeScheduler
import com.android.tools.analytics.TestUsageTracker
import com.android.tools.analytics.UsageTracker
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeTokenRequest
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.http.HttpRequestInitializer
import com.google.api.client.http.HttpTransport
import com.google.api.client.json.JsonFactory
import com.google.common.truth.Truth.assertThat
import com.google.gct.login.common.OAuthData
import com.google.wireless.android.sdk.stats.AndroidStudioEvent
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.doReturn

class GoogleLoginStateTest {
  private val tracker = TestUsageTracker(VirtualTimeScheduler())
  private val fakeUiFacade = FakeUiFacade()
  private val fakeSecrets =
    GoogleClientSecrets()
      .setInstalled(GoogleClientSecrets.Details().setClientSecret("secret").setClientId("foo"))
  private val googleTokenResponse =
    GoogleTokenResponse().apply {
      refreshToken = "refreshToken"
      accessToken = "accessToken"
      expiresInSeconds = 100
    }
  private val fakeUserInfoRetriever =
    object : UserInfoRetriever {
      override fun retrieveEmail(
        transport: HttpTransport,
        jsonFactory: JsonFactory,
        credential: HttpRequestInitializer
      ): String = "test_user@gmail.com"
    }
  private val mockGoogleAuthorizationCodeTokenRequest: GoogleAuthorizationCodeTokenRequest = mock()

  @Before
  fun setUp() {
    UsageTracker.setWriterForTest(tracker)
    doReturn(googleTokenResponse).whenever(mockGoogleAuthorizationCodeTokenRequest).execute()
  }

  @Test
  fun metricsNotLoggedWhenUserLoggedInWhenInitializing() {
    val googleLoginState =
      GoogleLoginState.create(
        fakeSecrets,
        sortedSetOf(),
        getOAuthDataStore("accessToken", "refreshToken"),
        fakeUiFacade,
        false,
        fakeUserInfoRetriever
      ) { _ ->
        mockGoogleAuthorizationCodeTokenRequest
      }
    assertThat(googleLoginState.isLoggedIn).isTrue()

    assertThat(tracker.usages).isEmpty()
  }

  @Test
  fun metricsLoggedWhenUserLoggedInWhenNotInitializing() {
    val googleLoginState =
      GoogleLoginState.create(
        fakeSecrets,
        sortedSetOf(),
        getOAuthDataStore("accessToken", "refreshToken"),
        fakeUiFacade,
        true,
        fakeUserInfoRetriever
      ) { _ ->
        mockGoogleAuthorizationCodeTokenRequest
      }
    assertThat(googleLoginState.isLoggedIn).isTrue()

    assertThat(tracker.usages.size).isEqualTo(1)
    val studioEvent = tracker.usages[0].studioEvent
    studioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS)
  }

  @Test
  fun metricsLoggedWhenUserLogInStateChanges() {
    val googleLoginState =
      GoogleLoginState.create(
        fakeSecrets,
        sortedSetOf(),
        getOAuthDataStore(),
        fakeUiFacade,
        false,
        fakeUserInfoRetriever
      ) { _ ->
        mockGoogleAuthorizationCodeTokenRequest
      }
    assertThat(googleLoginState.isLoggedIn).isFalse()

    googleLoginState.logIn("")
    assertThat(googleLoginState.isLoggedIn).isTrue()

    val loginUsage = tracker.usages
    assertThat(loginUsage.size).isEqualTo(1)
    val loginStudioEvent = loginUsage[0].studioEvent
    loginStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS)

    tracker.usages.clear()

    googleLoginState.logOut(false, false)

    val logoutUsage = tracker.usages
    assertThat(logoutUsage.size).isEqualTo(1)
    val logoutStudioEvent = logoutUsage[0].studioEvent
    logoutStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS)
  }

  @Test
  fun forceLogoutLoggedWhenUserHasAuthNZIssue() {
    val googleLoginState =
      GoogleLoginState.create(
        fakeSecrets,
        sortedSetOf(),
        getOAuthDataStore("accessToken", "refreshToken"),
        fakeUiFacade,
        false,
        fakeUserInfoRetriever
      ) { _ ->
        mockGoogleAuthorizationCodeTokenRequest
      }
    assertThat(googleLoginState.isLoggedIn).isTrue()

    googleLoginState.logOut(false, true)

    val logoutUsage = tracker.usages
    assertThat(logoutUsage.size).isEqualTo(1)
    val logoutStudioEvent = logoutUsage[0].studioEvent
    logoutStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.FORCE_LOGOUT)
  }

  private fun AndroidStudioEvent.checkStudioEvent(event: GoogleLoginPluginEvent.EventKind) {
    assertThat(kind).isEqualTo(AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT)
    assertThat(googleLoginEvent.event).isEqualTo(event)
  }

  private fun getOAuthDataStore(accessToken: String? = null, refreshToken: String? = null) =
    FakeOAuthDataStore(OAuthData(accessToken, refreshToken, null, sortedSetOf(), 0))
}
