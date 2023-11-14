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

import com.android.testutils.VirtualTimeScheduler
import com.android.tools.analytics.TestUsageTracker
import com.android.tools.analytics.UsageTracker
import com.android.tools.idea.testing.disposable
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.http.HttpTransport
import com.google.api.client.json.JsonFactory
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.common.VerificationCodeHolder
import com.google.wireless.android.sdk.stats.AndroidStudioEvent
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ProjectRule
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class GoogleLoginServiceTest {
  private val projectRule = ProjectRule()
  private val loginFeatureRule = LoginFeatureRule()
  @get:Rule val rules = RuleChain.outerRule(projectRule).around(loginFeatureRule)

  private lateinit var oAuthServer: FakeOAuthServer
  private lateinit var tracker: TestUsageTracker

  @Before
  fun setUp() {
    oAuthServer = FakeOAuthServer()
    tracker = TestUsageTracker(VirtualTimeScheduler())
    UsageTracker.setWriterForTest(tracker)
  }

  @After
  fun tearDown() {
    tracker.close()
    UsageTracker.cleanAfterTesting()
  }

  @Ignore("b/310972687") // we will add it back when we have persistence logic
  fun `track logged in on start`() {
    val loginService = initGoogleLoginService()
    assertThat(tracker.usages).isEmpty()
  }

  @Test
  fun `track all are logged out`() {
    val loginService = initGoogleLoginService()
    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    val loginUsage = tracker.usages
    assertThat(loginUsage.size).isEqualTo(1)
    val loginStudioEvent = loginUsage[0].studioEvent
    loginStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS)

    tracker.usages.clear()

    runBlocking { loginService.logOutAllUsers() }

    val logoutUsage = tracker.usages
    assertThat(logoutUsage.size).isEqualTo(1)
    val logoutStudioEvent = logoutUsage[0].studioEvent
    logoutStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS)
  }

  @Test
  fun `track single user login and logout`() {
    val loginService = initGoogleLoginService()
    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    val loginUsage = tracker.usages
    assertThat(loginUsage.size).isEqualTo(1)
    val loginStudioEvent = loginUsage[0].studioEvent
    loginStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS)

    tracker.usages.clear()

    runBlocking { loginService.logOutSingleUser(loginService.activeUserFlow.value!!) }

    val logoutUsage = tracker.usages
    assertThat(logoutUsage.size).isEqualTo(1)
    val logoutStudioEvent = logoutUsage[0].studioEvent
    logoutStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS)
  }

  @Test
  fun `track failed to logout single user`() {
    val errorOAuthServer =
      object : FakeOAuthServer() {
        override fun revokeToken(token: String) {
          throw IOException("The token is already revoked.")
        }
      }

    val loginService = initGoogleLoginService(errorOAuthServer)
    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    val loginUsage = tracker.usages
    assertThat(loginUsage.size).isEqualTo(1)
    val loginStudioEvent = loginUsage[0].studioEvent
    loginStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS)

    tracker.usages.clear()

    runBlocking { loginService.logOutSingleUser(loginService.activeUserFlow.value!!) }

    val logoutUsage = tracker.usages
    assertThat(logoutUsage.size).isEqualTo(1)
    val logoutStudioEvent = logoutUsage[0].studioEvent
    logoutStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_FAILURE)
  }

  @Test
  fun `track failed to logout all users`() {
    val errorOAuthServer =
      object : FakeOAuthServer() {
        override fun revokeToken(token: String) {
          throw IOException("The token is already revoked.")
        }
      }

    val loginService = initGoogleLoginService(errorOAuthServer)
    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    val loginUsage = tracker.usages
    assertThat(loginUsage.size).isEqualTo(1)
    val loginStudioEvent = loginUsage[0].studioEvent
    loginStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS)

    tracker.usages.clear()

    runBlocking { loginService.logOutAllUsers() }

    val logoutUsage = tracker.usages
    assertThat(logoutUsage.size).isEqualTo(1)
    val logoutStudioEvent = logoutUsage[0].studioEvent
    logoutStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_FAILURE)
  }

  @Test
  fun `track failed to log in`() {
    val errorOAuthServer =
      object : FakeOAuthServer() {
        override fun getToken(
          transport: HttpTransport,
          jsonFactory: JsonFactory,
          clientSecrets: GoogleClientSecrets,
          verificationCodeHolder: VerificationCodeHolder
        ): GoogleTokenResponse {
          throw IOException("Invalid.")
        }
      }

    val loginService = initGoogleLoginService(errorOAuthServer)
    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    val loginUsage = tracker.usages
    assertThat(loginUsage.size).isEqualTo(1)
    val loginStudioEvent = loginUsage[0].studioEvent
    loginStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGIN_WITH_FAILURE)
  }

  @Test
  fun `refresh access token`() {
    val server =
      FakeOAuthServer().apply {
        setTokenResponse(
          GoogleTokenResponse().apply {
            refreshToken = "refreshToken"
            accessToken = "accessToken"
            expiresInSeconds = 0 // Make it expire instantly
          }
        )
      }
    val loginService = initGoogleLoginService(server)

    runBlocking {
      loginService.logIn(features = setOf(loginFeatureRule.FEATURE1))
      loginService.activeUserFlow.first { it != null }
    }

    server.setTokenResponse(
      GoogleTokenResponse().apply {
        refreshToken = "refreshToken"
        accessToken = "new accessToken"
        expiresInSeconds = 100
      }
    )
    val token = loginService.fetchOAuth2Token(loginFeatureRule.FEATURE1)
    assertThat(token).isEqualTo("new accessToken")
  }

  private fun AndroidStudioEvent.checkStudioEvent(event: GoogleLoginPluginEvent.EventKind) {
    assertThat(kind).isEqualTo(AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT)
    assertThat(googleLoginEvent.event).isEqualTo(event)
  }

  private fun initGoogleLoginService(
    oAuthServer: OAuthServer = this.oAuthServer
  ): GoogleLoginService {
    ensureCurrentProject(projectRule)

    return GoogleLoginServiceImpl(FakeGoogleAccountClient(), FakeUiFacade(), oAuthServer).apply {
      Disposer.register(projectRule.disposable, this)
    }
  }
}
