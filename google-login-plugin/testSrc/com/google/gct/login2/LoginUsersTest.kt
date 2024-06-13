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
@file:OptIn(ExperimentalCoroutinesApi::class)

package com.google.gct.login2

import com.android.flags.junit.FlagRule
import com.android.testutils.MockitoKt
import com.android.testutils.waitForCondition
import com.android.tools.idea.flags.StudioFlags
import com.android.tools.idea.testing.disposable
import com.google.api.client.auth.oauth2.TokenResponseException
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.http.HttpTransport
import com.google.api.client.json.JsonFactory
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.common.OAuthDataStore
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ProjectRule
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

/**
 * This is mainly for testing out [GoogleLoginService.activeUserFlow] and
 * [GoogleLoginService.allUsersFlow].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LoginUsersTest {
  private val projectRule = ProjectRule()
  private val loginFeatureRule = LoginFeatureRule()
  @get:Rule
  val rules =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, true))
      .around(projectRule)
      .around(loginFeatureRule)!!

  private lateinit var settings: GoogleLoginApplicationSettings
  private lateinit var oAuthServer: FakeOAuthServer

  @Before
  fun setUp() {
    settings = GoogleLoginApplicationSettings()
    oAuthServer = FakeOAuthServer()
  }

  @Test
  fun `initialization with no saved users`() = runTest {
    val loginService = initGoogleLoginService()

    assertThat(loginService.allUsersFlow.value).isEmpty()
    assertThat(loginService.activeUserFlow.value).isNull()
  }

  @Test
  fun `initialization with saved user`() = runTest {
    fun prepareInitialState() {
      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = "test_user@gmail.com",
          refreshToken = "refresh_token",
          setOf(loginFeatureRule.FEATURE1),
        )
      )
      settings.saveActiveUser(TEST_EMAIL)

      assertThat(settings.loadOAuthData())
        .containsExactly(
          TEST_EMAIL,
          mapOf(
            loginFeatureRule.FEATURE1 to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = "refresh_token",
                setOf(loginFeatureRule.FEATURE1),
              )
          ),
        )
    }

    prepareInitialState()
    val loginService = initGoogleLoginService()

    with(loginService.allUsersFlow.value) {
      assertThat(size).isEqualTo(1)
      assertThat(entries.single().key).isEqualTo(TEST_EMAIL)
      assertThat(entries.single().value.getAllowedFeatures())
        .containsExactlyElementsIn(setOf(loginFeatureRule.FEATURE1))
    }
  }

  @Test
  fun `logIn updates status with new user`() = runTest {
    val loginService = initGoogleLoginService()
    loginService.logIn()

    with(loginService.allUsersFlow.value) {
      assertThat(size).isEqualTo(1)
      assertThat(entries.single().key).isEqualTo(TEST_EMAIL)
      assertThat(entries.single().value.getAllowedFeatures())
        .containsExactlyElementsIn(setOf(loginFeatureRule.ENFORCED))
    }

    assertThat(loginService.activeUserFlow.value?.email).isEqualTo(TEST_EMAIL)
  }

  @Test
  fun `logIn to a feature updates status with new user`() = runTest {
    val loginService = initGoogleLoginService()

    loginService.logIn(setOf(loginFeatureRule.FEATURE1))

    with(loginService.allUsersFlow.value) {
      assertThat(size).isEqualTo(1)
      assertThat(entries.single().key).isEqualTo(TEST_EMAIL)
      assertThat(entries.single().value.getAllowedFeatures())
        .containsExactlyElementsIn(setOf(loginFeatureRule.FEATURE1, loginFeatureRule.ENFORCED))
    }

    assertThat(loginService.activeUserFlow.value?.email).isEqualTo(TEST_EMAIL)
  }

  @Test
  fun `logOut all users updates status`() = runTest {
    val loginService = initGoogleLoginService()

    loginService.logIn()
    assertThat(loginService.allUsersFlow.value).isNotEmpty()
    assertThat(loginService.activeUserFlow.value).isNotNull()

    loginService.logOutAllUsers()
    assertThat(loginService.allUsersFlow.value).isEmpty()
    assertThat(loginService.activeUserFlow.value).isNull()
  }

  @Test
  fun `logOut single and the only user updates status`() = runTest {
    val loginService = initGoogleLoginService()
    loginService.logIn()
    assertThat(loginService.allUsersFlow.value).isNotEmpty()
    assertThat(loginService.activeUserFlow.value).isNotNull()

    val user = loginService.allUsersFlow.value[TEST_EMAIL]!!
    loginService.logOutSingleUser(user)
    assertThat(loginService.allUsersFlow.value).isEmpty()
    assertThat(loginService.activeUserFlow.value).isNull()
  }

  @Test
  fun `logOut active user updates status`() = runTest {
    val loginService = initGoogleLoginService()

    oAuthServer.apply { userInfoResponse = userInfoResponse.setEmail("user1@bar.com") }
    loginService.logIn()
    assertThat(loginService.allUsersFlow.value.size).isEqualTo(1)
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user1@bar.com")

    oAuthServer.apply { userInfoResponse = userInfoResponse.setEmail("user2@bar.com") }
    loginService.logIn()
    assertThat(loginService.allUsersFlow.value.size).isEqualTo(2)
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user2@bar.com")

    // "user1@bar.com" becomes the new active user.
    loginService.logOutSingleUser(loginService.allUsersFlow.value["user2@bar.com"]!!)
    assertThat(loginService.allUsersFlow.value.size).isEqualTo(1)
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user1@bar.com")
  }

  @Test
  fun `logOut inactive user updates status `() = runTest {
    val loginService = initGoogleLoginService()

    oAuthServer.apply { userInfoResponse = userInfoResponse.setEmail("user1@bar.com") }
    loginService.logIn()
    assertThat(loginService.allUsersFlow.value.size).isEqualTo(1)
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user1@bar.com")

    oAuthServer.apply { userInfoResponse = userInfoResponse.setEmail("user2@bar.com") }
    loginService.logIn()
    assertThat(loginService.allUsersFlow.value.size).isEqualTo(2)
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user2@bar.com")

    loginService.logOutSingleUser(loginService.allUsersFlow.value["user1@bar.com"]!!)
    assertThat(loginService.allUsersFlow.value.size).isEqualTo(1)
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user2@bar.com")
  }

  @Test
  fun `switch users results in LoggedIn update`() = runTest {
    val loginService = initGoogleLoginService()

    oAuthServer.apply { userInfoResponse = userInfoResponse.setEmail("user1@bar.com") }
    loginService.logIn()
    assertThat(loginService.allUsersFlow.value.size).isEqualTo(1)
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user1@bar.com")

    oAuthServer.apply { userInfoResponse = userInfoResponse.setEmail("user2@bar.com") }
    loginService.logIn()
    assertThat(loginService.allUsersFlow.value.size).isEqualTo(2)
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user2@bar.com")

    loginService.setActiveUser("user1@bar.com")
    assertThat(loginService.allUsersFlow.value.size).isEqualTo(2)
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user1@bar.com")
  }

  @Test
  fun `error when refreshing token results in LoggedIn update`() = runTest {
    var shouldThrow = false
    val errorOAuthServer =
      object : FakeOAuthServer() {
          override fun refreshToken(
            transport: HttpTransport,
            jsonFactory: JsonFactory,
            clientSecrets: GoogleClientSecrets,
            refreshToken: String,
          ): GoogleTokenResponse {
            if (shouldThrow) {
              // If we're in the body of the test, throw
              throw MockitoKt.mock<TokenResponseException>()
            } else return tokenResponse
          }
        }
        .apply {
          tokenResponse =
            GoogleTokenResponse().apply {
              refreshToken = "refreshToken"
              accessToken = "accessToken"
              expiresInSeconds = 0 // Make it expire instantly
            }
        }

    val loginService = initGoogleLoginService(errorOAuthServer)
    loginService.logIn(features = setOf(loginFeatureRule.FEATURE1))
    shouldThrow = true
    assertThat(loginService.allUsersFlow.value.size).isEqualTo(1)
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo(TEST_EMAIL)
    assertThat(loginService.activeUserFlow.value?.getAllowedFeatures())
      .containsExactlyElementsIn(setOf(loginFeatureRule.ENFORCED, loginFeatureRule.FEATURE1))

    try {
      loginService.fetchOAuth2Token(loginFeatureRule.FEATURE1)
    } catch (e: TokenResponseException) {
      // ignore
    } finally {
      assertThat(loginService.activeUserFlow.value?.getAllowedFeatures()).isEmpty()
    }
  }

  private fun initGoogleLoginService(
    oAuthServer: OAuthServer = this.oAuthServer
  ): GoogleLoginService {
    return GoogleLoginServiceImpl(FakeGoogleAccountClient(), FakeUiFacade(), oAuthServer, settings)
      .apply {
        Disposer.register(projectRule.disposable, this)
        waitForCondition(1.seconds) { isInitialized }
      }
  }
}
