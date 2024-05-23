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

import com.android.flags.junit.FlagRule
import com.android.testutils.MockitoKt
import com.android.testutils.MockitoKt.any
import com.android.testutils.MockitoKt.eq
import com.android.testutils.MockitoKt.whenever
import com.android.testutils.VirtualTimeScheduler
import com.android.testutils.waitForCondition
import com.android.tools.analytics.TestUsageTracker
import com.android.tools.analytics.UsageTracker
import com.android.tools.idea.flags.StudioFlags
import com.android.tools.idea.testing.disposable
import com.google.api.client.auth.oauth2.TokenResponseException
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.http.HttpTransport
import com.google.api.client.json.JsonFactory
import com.google.api.services.oauth2.model.Userinfo
import com.google.common.truth.Truth.assertThat
import com.google.gct.login.GoogleLogin
import com.google.gct.login2.common.AuthorizationCodeHolder
import com.google.gct.login2.common.OAuthDataStore
import com.google.gct.login2.common.UiFacade
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import com.google.wireless.android.sdk.stats.AndroidStudioEvent
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ProjectRule
import com.intellij.testFramework.replaceService
import com.intellij.util.application
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.mockito.Mockito.clearInvocations
import org.mockito.Mockito.isNotNull
import org.mockito.Mockito.isNull
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify

class GoogleLoginServiceTest {
  private val projectRule = ProjectRule()
  private val loginFeatureRule = LoginFeatureRule()
  @get:Rule
  val rules =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, true))
      .around(projectRule)
      .around(loginFeatureRule)

  private lateinit var settings: GoogleLoginApplicationSettings

  private lateinit var uiFacade: FakeUiFacade
  private lateinit var oAuthServer: FakeOAuthServer
  private lateinit var tracker: TestUsageTracker

  @Before
  fun setUp() {
    settings = GoogleLoginApplicationSettings()

    oAuthServer = FakeOAuthServer()
    uiFacade = FakeUiFacade()

    tracker = TestUsageTracker(VirtualTimeScheduler())
    UsageTracker.setWriterForTest(tracker)
  }

  @After
  fun tearDown() {
    tracker.close()
    UsageTracker.cleanAfterTesting()
  }

  @Test
  fun `track logged in on start`() {
    fun prepareInitialState() {
      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = "refresh_token",
          setOf(loginFeatureRule.ENFORCED),
        )
      )
      settings.saveActiveUser(TEST_EMAIL)

      assertThat(settings.loadOAuthData())
        .containsExactly(
          TEST_EMAIL,
          mapOf(
            loginFeatureRule.ENFORCED to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = "refresh_token",
                setOf(loginFeatureRule.ENFORCED),
              )
          ),
        )
    }

    prepareInitialState()
    initGoogleLoginService()

    val loginUsage = tracker.usages
    assertThat(loginUsage.size).isEqualTo(1)
    val loginStudioEvent = loginUsage[0].studioEvent
    loginStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGGED_IN_ON_STUDIO_START)
  }

  @Test
  fun `track all are logged out`() {
    val loginService = initGoogleLoginService()
    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    assertThat(settings.activeUser).isEqualTo(TEST_EMAIL)
    assertThat(settings.userEmail2FeaturesStore)
      .containsExactly(
        TEST_EMAIL,
        setOf(loginFeatureRule.FEATURE1.name, loginFeatureRule.ENFORCED.name),
      )

    val loginUsage = tracker.usages
    assertThat(loginUsage.size).isEqualTo(1)
    val loginStudioEvent = loginUsage[0].studioEvent
    loginStudioEvent.checkStudioEvent(
      GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS,
      buildLoginFeatures(loginFeatureRule.FEATURE1),
    )

    tracker.usages.clear()

    runBlocking { loginService.logOutAllUsers() }

    assertThat(settings.activeUser).isNull()
    assertThat(settings.userEmail2FeaturesStore).isEmpty()

    val logoutUsage = tracker.usages
    assertThat(logoutUsage.size).isEqualTo(1)
    val logoutStudioEvent = logoutUsage[0].studioEvent
    logoutStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS)
  }

  @Test
  fun `track single user login and logout`() {
    val loginService = initGoogleLoginService()
    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    assertThat(settings.activeUser).isEqualTo(TEST_EMAIL)
    assertThat(settings.userEmail2FeaturesStore)
      .containsExactly(
        TEST_EMAIL,
        setOf(loginFeatureRule.FEATURE1.name, loginFeatureRule.ENFORCED.name),
      )

    val loginUsage = tracker.usages
    assertThat(loginUsage.size).isEqualTo(1)
    val loginStudioEvent = loginUsage[0].studioEvent
    loginStudioEvent.checkStudioEvent(
      GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS,
      buildLoginFeatures(loginFeatureRule.FEATURE1),
    )

    tracker.usages.clear()

    runBlocking { loginService.logOutSingleUser(loginService.activeUserFlow.value!!) }

    assertThat(settings.activeUser).isNull()
    assertThat(settings.userEmail2FeaturesStore).isEmpty()

    val logoutUsage = tracker.usages
    assertThat(logoutUsage.size).isEqualTo(1)
    val logoutStudioEvent = logoutUsage[0].studioEvent
    logoutStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS)
  }

  @Test
  fun `can have custom task performed on login completed, log in synchronously`() {
    val loginService = initGoogleLoginService()
    val countdownLatch = CountDownLatch(1)
    val task = LoginLogoutCompletedCallback {
      assertThat(loginService.activeUserFlow.value?.email).isEqualTo(TEST_EMAIL)
      countdownLatch.countDown()
    }

    runBlocking {
      loginService.logIn(features = setOf(loginFeatureRule.FEATURE1), loginCompletedCallback = task)
    }
    assertThat(countdownLatch.count).isEqualTo(0)
  }

  @Test
  fun `can have custom task performed on login completed, log in asynchronously`() {
    val loginService = initGoogleLoginService()
    val countdownLatch = CountDownLatch(1)
    val task = LoginLogoutCompletedCallback {
      assertThat(loginService.activeUserFlow.value?.email).isEqualTo(TEST_EMAIL)
      countdownLatch.countDown()
    }

    loginService.logInAsync(
      features = setOf(loginFeatureRule.FEATURE1),
      loginCompletedCallback = task,
    )
    assertThat(countdownLatch.await(2, TimeUnit.SECONDS)).isTrue()
  }

  @Test
  fun `track failed to logout single user`() {
    val errorOAuthServer =
      object : FakeOAuthServer() {
        override fun revokeToken(token: String) {
          throw IOException("The token is already revoked.")
        }
      }

    val loginService = initGoogleLoginService(oAuthServer = errorOAuthServer)
    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    assertThat(settings.activeUser).isEqualTo(TEST_EMAIL)
    assertThat(settings.userEmail2FeaturesStore)
      .containsExactly(
        TEST_EMAIL,
        setOf(loginFeatureRule.FEATURE1.name, loginFeatureRule.ENFORCED.name),
      )

    val loginUsage = tracker.usages
    assertThat(loginUsage.size).isEqualTo(1)
    val loginStudioEvent = loginUsage[0].studioEvent
    loginStudioEvent.checkStudioEvent(
      GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS,
      buildLoginFeatures(loginFeatureRule.FEATURE1),
    )

    tracker.usages.clear()

    runBlocking { loginService.logOutSingleUser(loginService.activeUserFlow.value!!) }

    assertThat(settings.activeUser).isNull()
    assertThat(settings.userEmail2FeaturesStore).isEmpty()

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

    val loginService = initGoogleLoginService(oAuthServer = errorOAuthServer)
    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    val loginUsage = tracker.usages
    assertThat(loginUsage.size).isEqualTo(1)
    val loginStudioEvent = loginUsage[0].studioEvent
    loginStudioEvent.checkStudioEvent(
      GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS,
      buildLoginFeatures(loginFeatureRule.FEATURE1),
    )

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
          authorizationCodeHolder: AuthorizationCodeHolder,
        ): GoogleTokenResponse {
          throw IOException("Invalid.")
        }
      }

    val loginService = initGoogleLoginService(oAuthServer = errorOAuthServer)
    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    assertThat(settings.activeUser).isNull()
    assertThat(settings.userEmail2FeaturesStore).isEmpty()

    val loginUsage = tracker.usages
    assertThat(loginUsage.size).isEqualTo(1)
    val loginStudioEvent = loginUsage[0].studioEvent
    loginStudioEvent.checkStudioEvent(
      GoogleLoginPluginEvent.EventKind.LOGIN_WITH_FAILURE,
      buildLoginFeatures(loginFeatureRule.FEATURE1),
    )
  }

  @Test
  fun `refresh access token`() {
    val server =
      FakeOAuthServer().apply {
        tokenResponse =
          GoogleTokenResponse().apply {
            refreshToken = "refreshToken"
            accessToken = "accessToken"
            expiresInSeconds = 0 // Make it expire instantly
          }
      }
    val loginService = initGoogleLoginService(oAuthServer = server)

    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    server.tokenResponse =
      GoogleTokenResponse().apply {
        refreshToken = "refreshToken"
        accessToken = "new accessToken"
        expiresInSeconds = 100
      }
    val token = loginService.fetchOAuth2Token(loginFeatureRule.FEATURE1)
    assertThat(token).isEqualTo("new accessToken")
  }

  @Test
  fun `get access token on start`() {
    fun prepareInitialState() {
      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = "refresh_token",
          setOf(loginFeatureRule.ENFORCED),
        )
      )
      settings.saveActiveUser(TEST_EMAIL)

      assertThat(settings.loadOAuthData())
        .containsExactly(
          TEST_EMAIL,
          mapOf(
            loginFeatureRule.ENFORCED to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = "refresh_token",
                setOf(loginFeatureRule.ENFORCED),
              )
          ),
        )
    }

    prepareInitialState()

    val loginService = initGoogleLoginService()
    val accessToken = loginService.fetchOAuth2Token(loginFeatureRule.ENFORCED)
    assertThat(accessToken).isEqualTo("accessToken")
  }

  @Test
  fun `refresh access token and fail`() {
    fun prepareInitialState() {
      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = "refresh_token1",
          setOf(loginFeatureRule.ENFORCED),
        )
      )

      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = "refresh_token2",
          setOf(loginFeatureRule.FEATURE1),
        )
      )

      settings.saveActiveUser(TEST_EMAIL)

      assertThat(settings.loadOAuthData())
        .containsExactly(
          TEST_EMAIL,
          mapOf(
            loginFeatureRule.ENFORCED to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = "refresh_token1",
                setOf(loginFeatureRule.ENFORCED),
              ),
            loginFeatureRule.FEATURE1 to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = "refresh_token2",
                setOf(loginFeatureRule.FEATURE1),
              ),
          ),
        )
    }

    prepareInitialState()
    var initialized = false
    val errorOAuthServer =
      object : FakeOAuthServer() {
        override fun refreshToken(
          transport: HttpTransport,
          jsonFactory: JsonFactory,
          clientSecrets: GoogleClientSecrets,
          refreshToken: String,
        ): GoogleTokenResponse {
          if (initialized) {
            // If we're in the body of the test, throw
            throw MockitoKt.mock<TokenResponseException>()
          } else
            return GoogleTokenResponse().apply {
              // If we're in setup, return a token that's already expired.
              this@apply.refreshToken = "refreshToken"
              accessToken = "accessToken"
              expiresInSeconds = -1
            }
        }
      }

    val loginService = initGoogleLoginService(oAuthServer = errorOAuthServer)
    initialized = true

    // refresh token1 and fail, we clean up the stored oAuth data.
    try {
      loginService.fetchOAuth2Token(loginFeatureRule.FEATURE1)
    } catch (e: TokenResponseException) {
      // ignore
    } finally {
      assertThat(loginService.activeUserFlow.value?.getAllowedFeatures())
        .containsExactly(loginFeatureRule.ENFORCED)

      assertThat(settings.activeUser).isEqualTo(TEST_EMAIL)
      assertThat(settings.userEmail2FeaturesStore)
        .containsExactly(TEST_EMAIL, setOf(loginFeatureRule.ENFORCED.name))
    }

    // refresh token2 and fail, we clean up the stored oAuth data.
    try {
      loginService.fetchOAuth2Token(loginFeatureRule.ENFORCED)
    } catch (e: TokenResponseException) {
      // ignore
    } finally {
      assertThat(loginService.activeUserFlow.value?.getAllowedFeatures()).isEmpty()

      assertThat(settings.activeUser).isEqualTo(TEST_EMAIL)
      assertThat(settings.userEmail2FeaturesStore).isEmpty()
    }
  }

  @Test
  fun `refresh access token and fail when initializing users`() {
    fun prepareInitialState() {
      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = "refresh_token1",
          setOf(loginFeatureRule.ENFORCED),
        )
      )

      settings.saveActiveUser(TEST_EMAIL)

      assertThat(settings.loadOAuthData())
        .containsExactly(
          TEST_EMAIL,
          mapOf(
            loginFeatureRule.ENFORCED to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = "refresh_token1",
                setOf(loginFeatureRule.ENFORCED),
              )
          ),
        )
    }

    prepareInitialState()
    val errorOAuthServer =
      object : FakeOAuthServer() {
        override fun refreshToken(
          transport: HttpTransport,
          jsonFactory: JsonFactory,
          clientSecrets: GoogleClientSecrets,
          refreshToken: String,
        ): GoogleTokenResponse {
          throw MockitoKt.mock<TokenResponseException>()
        }
      }

    val loginService = initGoogleLoginService(oAuthServer = errorOAuthServer)

    assertThat(loginService.activeUserFlow.value).isNull()
  }

  @Test
  fun `initialize from persistence, single token case`() {
    fun prepareInitialState() {
      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = "test_user@gmail.com",
          refreshToken = "refresh_token",
          setOf(loginFeatureRule.FEATURE1, loginFeatureRule.ENFORCED),
        )
      )
      settings.saveActiveUser(TEST_EMAIL)

      assertThat(settings.loadOAuthData())
        .containsExactly(
          TEST_EMAIL,
          mapOf(
            loginFeatureRule.ENFORCED to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = "refresh_token",
                setOf(loginFeatureRule.ENFORCED),
              ),
            loginFeatureRule.FEATURE1 to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = "refresh_token",
                setOf(loginFeatureRule.FEATURE1),
              ),
          ),
        )
    }

    prepareInitialState()
    val loginService = initGoogleLoginService()

    val (email, user) = loginService.allUsersFlow.value.entries.single()
    assertThat(email).isEqualTo(TEST_EMAIL)
    assertThat(loginService.activeUserFlow.value).isEqualTo(user)
    assertThat(user.email).isEqualTo(TEST_EMAIL)
    assertThat(user.feature2LoginStateMap.keys)
      .containsAllIn(setOf(loginFeatureRule.FEATURE1, loginFeatureRule.ENFORCED))
    assertThat(user.feature2LoginStateMap[loginFeatureRule.FEATURE1]!!.getAllowedFeatures())
      .isEqualTo(setOf(loginFeatureRule.FEATURE1, loginFeatureRule.ENFORCED))
    assertThat(user.feature2LoginStateMap[loginFeatureRule.ENFORCED]!!.getAllowedFeatures())
      .isEqualTo(setOf(loginFeatureRule.FEATURE1, loginFeatureRule.ENFORCED))
    assertThat(user.feature2LoginStateMap[loginFeatureRule.ENFORCED])
      .isEqualTo(user.feature2LoginStateMap[loginFeatureRule.FEATURE1])
  }

  @Test
  fun `initialize from persistence, separate token case`() {
    fun prepareInitialState() {
      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = "refresh_token1",
          setOf(loginFeatureRule.ENFORCED),
        )
      )

      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = "refresh_token2",
          setOf(loginFeatureRule.FEATURE1),
        )
      )

      settings.saveActiveUser(TEST_EMAIL)

      assertThat(settings.loadOAuthData())
        .containsExactly(
          TEST_EMAIL,
          mapOf(
            loginFeatureRule.ENFORCED to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = "refresh_token1",
                setOf(loginFeatureRule.ENFORCED),
              ),
            loginFeatureRule.FEATURE1 to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = "refresh_token2",
                setOf(loginFeatureRule.FEATURE1),
              ),
          ),
        )
    }

    prepareInitialState()
    val loginService = initGoogleLoginService()

    val (email, user) = loginService.allUsersFlow.value.entries.single()
    assertThat(email).isEqualTo(TEST_EMAIL)
    assertThat(loginService.activeUserFlow.value).isEqualTo(user)
    assertThat(user.email).isEqualTo(TEST_EMAIL)
    assertThat(user.feature2LoginStateMap.keys)
      .containsAllIn(setOf(loginFeatureRule.FEATURE1, loginFeatureRule.ENFORCED))
    assertThat(user.feature2LoginStateMap[loginFeatureRule.FEATURE1]!!.getAllowedFeatures())
      .isEqualTo(setOf(loginFeatureRule.FEATURE1))
    assertThat(user.feature2LoginStateMap[loginFeatureRule.ENFORCED]!!.getAllowedFeatures())
      .isEqualTo(setOf(loginFeatureRule.ENFORCED))
  }

  @Test
  fun `initialize from persistence, invalid token case`() {
    fun prepareInitialState() {
      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = null,
          setOf(loginFeatureRule.ENFORCED),
        )
      )

      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = null,
          setOf(loginFeatureRule.FEATURE1),
        )
      )

      settings.saveActiveUser(TEST_EMAIL)

      assertThat(settings.loadOAuthData())
        .containsExactly(
          TEST_EMAIL,
          mapOf(
            loginFeatureRule.ENFORCED to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = null,
                setOf(loginFeatureRule.ENFORCED),
              ),
            loginFeatureRule.FEATURE1 to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = null,
                setOf(loginFeatureRule.FEATURE1),
              ),
          ),
        )
    }

    prepareInitialState()
    val loginService = initGoogleLoginService()

    assertThat(loginService.allUsersFlow.value).isEmpty()
  }

  @Test
  fun `initialize from persistence, partial invalid token case`() {
    fun prepareInitialState() {
      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = "refresh_token1",
          setOf(loginFeatureRule.ENFORCED),
        )
      )

      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = null,
          setOf(loginFeatureRule.FEATURE1),
        )
      )

      settings.saveActiveUser(TEST_EMAIL)

      assertThat(settings.loadOAuthData())
        .containsExactly(
          TEST_EMAIL,
          mapOf(
            loginFeatureRule.ENFORCED to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = "refresh_token1",
                setOf(loginFeatureRule.ENFORCED),
              ),
            loginFeatureRule.FEATURE1 to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = null,
                setOf(loginFeatureRule.FEATURE1),
              ),
          ),
        )
    }

    prepareInitialState()
    val loginService = initGoogleLoginService()

    val (email, user) = loginService.allUsersFlow.value.entries.single()
    assertThat(email).isEqualTo(TEST_EMAIL)
    assertThat(loginService.activeUserFlow.value).isEqualTo(user)
    assertThat(user.email).isEqualTo(TEST_EMAIL)
    assertThat(user.feature2LoginStateMap.keys).containsAllIn(setOf(loginFeatureRule.ENFORCED))
    assertThat(user.feature2LoginStateMap[loginFeatureRule.ENFORCED]!!.getAllowedFeatures())
      .isEqualTo(setOf(loginFeatureRule.ENFORCED))
  }

  @Test
  fun `initialize from persistence, active user is switched case`() {
    fun prepareInitialState() {
      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = "refresh_token1",
          setOf(loginFeatureRule.ENFORCED),
        )
      )

      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = "user1@foo.com",
          refreshToken = null,
          setOf(loginFeatureRule.FEATURE1, loginFeatureRule.ENFORCED),
        )
      )

      settings.saveActiveUser("user1@foo.com")

      assertThat(settings.loadOAuthData())
        .containsExactly(
          TEST_EMAIL,
          mapOf(
            loginFeatureRule.ENFORCED to
              OAuthDataStore(
                userEmail = TEST_EMAIL,
                refreshToken = "refresh_token1",
                setOf(loginFeatureRule.ENFORCED),
              )
          ),
          "user1@foo.com",
          mapOf(
            loginFeatureRule.FEATURE1 to
              OAuthDataStore(
                userEmail = "user1@foo.com",
                refreshToken = null,
                setOf(loginFeatureRule.FEATURE1),
              ),
            loginFeatureRule.ENFORCED to
              OAuthDataStore(
                userEmail = "user1@foo.com",
                refreshToken = null,
                setOf(loginFeatureRule.ENFORCED),
              ),
          ),
        )
    }

    prepareInitialState()
    val loginService = initGoogleLoginService()

    val (email, user) = loginService.allUsersFlow.value.entries.single()
    assertThat(email).isEqualTo(TEST_EMAIL)
    assertThat(loginService.activeUserFlow.value).isEqualTo(user)
    assertThat(user.email).isEqualTo(TEST_EMAIL)
    assertThat(user.feature2LoginStateMap.keys).containsAllIn(setOf(loginFeatureRule.ENFORCED))
    assertThat(user.feature2LoginStateMap[loginFeatureRule.ENFORCED]!!.getAllowedFeatures())
      .isEqualTo(setOf(loginFeatureRule.ENFORCED))
  }

  @Test
  fun `check login hint`() {
    val spyUiFacade: UiFacade = spy(FakeUiFacade())
    val loginService = initGoogleLoginService(uiFacade = spyUiFacade)

    // check no login hint
    runBlocking {
      loginService.logIn(features = setOf(loginFeatureRule.FEATURE1), PreferredUser.None)
    }

    verify(spyUiFacade)
      .interactWithBrowser(
        eq(loginFeatureRule.FEATURE1.oAuthScopes + loginFeatureRule.ENFORCED.oAuthScopes),
        eq(null),
        eq(listOf()),
        any(),
      )

    waitForCondition(5.seconds) { loginService.activeUserFlow.value?.email == TEST_EMAIL }
    // check login hint
    clearInvocations(spyUiFacade)
    runBlocking {
      loginService.logIn(features = setOf(loginFeatureRule.FEATURE1), PreferredUser.ActiveUser)
    }

    verify(spyUiFacade)
      .interactWithBrowser(
        eq(loginFeatureRule.FEATURE1.oAuthScopes + loginFeatureRule.ENFORCED.oAuthScopes),
        eq(TEST_EMAIL),
        eq(listOf()),
        any(),
      )

    // check no login hint
    clearInvocations(spyUiFacade)
    runBlocking {
      loginService.logIn(features = setOf(loginFeatureRule.FEATURE1), PreferredUser.None)
    }

    verify(spyUiFacade)
      .interactWithBrowser(
        eq(loginFeatureRule.FEATURE1.oAuthScopes + loginFeatureRule.ENFORCED.oAuthScopes),
        eq(null),
        eq(listOf()),
        any(),
      )

    // check login hint
    clearInvocations(spyUiFacade)
    runBlocking {
      loginService.logIn(features = setOf(loginFeatureRule.FEATURE1), PreferredUser.ActiveUser)
    }
    verify(spyUiFacade)
      .interactWithBrowser(
        eq(loginFeatureRule.FEATURE1.oAuthScopes + loginFeatureRule.ENFORCED.oAuthScopes),
        eq(TEST_EMAIL),
        eq(listOf()),
        any(),
      )

    // check login hint
    clearInvocations(spyUiFacade)
    runBlocking {
      loginService.logIn(
        features = setOf(loginFeatureRule.FEATURE1),
        PreferredUser.User("user2@gmail.com"),
      )
    }

    verify(spyUiFacade)
      .interactWithBrowser(
        eq(loginFeatureRule.FEATURE1.oAuthScopes + loginFeatureRule.ENFORCED.oAuthScopes),
        eq("user2@gmail.com"),
        eq(listOf()),
        any(),
      )
  }

  @Test
  fun `maybe ask user to confirm user switch`() {
    val spyUiFacade: UiFacade = spy(FakeUiFacade())
    val loginService = initGoogleLoginService(uiFacade = spyUiFacade)

    oAuthServer.userInfoResponse = Userinfo().setEmail("user1@gmail.com")
    runBlocking {
      loginService.logIn(
        features = setOf(loginFeatureRule.ENFORCED),
        preferredUser = PreferredUser.User("user1@gmail.com"),
      )
    }
    val (email1, user1) = loginService.allUsersFlow.value.entries.single()
    verify(spyUiFacade, never()).askYesOrNo(any(), any())
    assertThat(email1).isEqualTo("user1@gmail.com")
    assertThat(loginService.activeUserFlow.value).isEqualTo(user1)
    assertThat(user1.email).isEqualTo("user1@gmail.com")

    // Has prompt as there's user switch during the authorization flow.
    clearInvocations(spyUiFacade)
    oAuthServer.userInfoResponse = Userinfo().setEmail("user2@gmail.com")
    runBlocking {
      loginService.logIn(
        features = setOf(loginFeatureRule.FEATURE1),
        preferredUser = PreferredUser.User("user1@gmail.com"),
      )
    }
    verify(spyUiFacade).askYesOrNo(any(), any())
    assertThat(loginService.allUsersFlow.value.keys)
      .containsExactly("user1@gmail.com", "user2@gmail.com")
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user2@gmail.com")

    // No prompt as the active user is not really switched from AS's perspective.
    clearInvocations(spyUiFacade)
    oAuthServer.userInfoResponse = Userinfo().setEmail("user2@gmail.com")
    runBlocking {
      loginService.logIn(
        features = setOf(loginFeatureRule.FEATURE2),
        preferredUser = PreferredUser.User("user3@gmail.com"),
      )
    }
    verify(spyUiFacade, never()).askYesOrNo(any(), any())
    assertThat(loginService.allUsersFlow.value.keys)
      .containsExactly("user1@gmail.com", "user2@gmail.com")
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user2@gmail.com")
  }

  @Test
  fun `flows work after initialize`() {
    val lock = Semaphore(0)
    settings = spy(GoogleLoginApplicationSettings())
    whenever(settings.loadActiveUser()).thenAnswer {
      lock.acquire()
      null
    }
    val service =
      GoogleLoginServiceImpl(FakeGoogleAccountClient(), uiFacade, oAuthServer, settings).apply {
        application.replaceService(GoogleLoginService::class.java, this, projectRule.disposable)
        Disposer.register(projectRule.disposable, this)
      }
    val activeUserFlow = service.activeUserFlow
    val allUsersFlow = service.allUsersFlow
    assertThat(activeUserFlow.value).isNull()
    assertThat(allUsersFlow.value).isEmpty()
    lock.release()
    service.logInAsync()
    waitForCondition(1.seconds) { activeUserFlow.value?.email == "test_user@gmail.com" }
    waitForCondition(1.seconds) { allUsersFlow.value.containsKey("test_user@gmail.com") }
  }

  @Test
  fun `test vetoable listener returning true`() {
    val loginService = initGoogleLoginService()
    val countDownLatch = CountDownLatch(1)
    val logoutListener = createVetoableLogoutListener(true) { countDownLatch.countDown() }
    loginService.addVetoableLogoutListener(logoutListener)
    loginService.logOutAllUsersAsync()
    assertThat(countDownLatch.count).isEqualTo(0)
  }

  @Test
  fun `test vetoable listener returning false`() {
    val loginService = initGoogleLoginService()
    val countDownLatch = CountDownLatch(1)
    val logoutListener = createVetoableLogoutListener(false) { countDownLatch.countDown() }
    loginService.addVetoableLogoutListener(logoutListener)
    loginService.logOutAllUsersAsync()
    assertThat(countDownLatch.count).isEqualTo(1)
  }

  @Test
  fun `test atleast one vetoable listener returning false`() {
    val loginService = initGoogleLoginService()
    val countDownLatch = CountDownLatch(5)
    repeat(countDownLatch.count.toInt()) {
      val logoutListener = createVetoableLogoutListener(it % 2 == 0) { countDownLatch.countDown() }
      loginService.addVetoableLogoutListener(logoutListener)
    }
    loginService.logOutAllUsersAsync()
    assertThat(countDownLatch.count).isEqualTo(5)
  }

  private fun AndroidStudioEvent.checkStudioEvent(
    event: GoogleLoginPluginEvent.EventKind,
    features: GoogleLoginPluginEvent.LoginFeatures =
      GoogleLoginPluginEvent.LoginFeatures.getDefaultInstance(),
  ) {
    assertThat(kind).isEqualTo(AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT)
    assertThat(googleLoginEvent.event).isEqualTo(event)
    assertThat(googleLoginEvent.features).isEqualTo(features)
  }

  private fun buildLoginFeatures(
    vararg feature: LoginFeature
  ): GoogleLoginPluginEvent.LoginFeatures {
    return GoogleLoginPluginEvent.LoginFeatures.newBuilder()
      .apply { addAllFeatures(feature.map { it.name }) }
      .build()
  }

  @Test
  fun `test signout prompt when logging out all users`() {
    val spyUiFacade = spy(FakeUiFacade())
    val service = initGoogleLoginService(spyUiFacade)

    service.logOutAllUsersAsync(null)

    verify(spyUiFacade)
      .askYesOrNo(
        eq("Sign out?"),
        eq("Are you sure you want to sign out? This will sign out all logged in users."),
      )
  }

  private fun initGoogleLoginService(
    uiFacade: UiFacade = this.uiFacade,
    oAuthServer: OAuthServer = this.oAuthServer,
  ): GoogleLoginService {
    return GoogleLoginServiceImpl(FakeGoogleAccountClient(), uiFacade, oAuthServer, settings)
      .apply {
        application.replaceService(GoogleLoginService::class.java, this, projectRule.disposable)
        Disposer.register(projectRule.disposable, this)
        waitForCondition(1.seconds) { isInitialized }
      }
  }

  private fun createVetoableLogoutListener(canLogout: Boolean, logOut: () -> Unit) =
    object : VetoableLogoutListener {
      override fun canLogout() = canLogout

      override fun isLoggingOut() = logOut()
    }
}

// Some basic tests to make sure the new APIs work in backward-compatible mode.
class GoogleLoginServiceTestWithOldVersion {
  private val projectRule = ProjectRule()
  private val loginFeatureRule = LoginFeatureRule()

  @get:Rule
  val rules =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, false))
      .around(projectRule)
      .around(loginFeatureRule)!!

  private val oldLoginService: GoogleLogin = mock()

  @Before
  fun setUp() {
    val application = ApplicationManager.getApplication()
    application.replaceService(GoogleLogin::class.java, oldLoginService, projectRule.disposable)
    val settings: GoogleLoginApplicationSettings = mock()
    application.replaceService(
      GoogleLoginApplicationSettings::class.java,
      settings,
      projectRule.disposable,
    )
    whenever(settings.activeUser).thenReturn("test@google.com")
    whenever(settings.loadActiveUser()).thenReturn("test@google.com")
  }

  @Test
  fun testFallbacks() {
    val newService = service<GoogleLoginService>()
    newService.isLoggedIn(loginFeatureRule.FEATURE1)
    verify(oldLoginService).isLoggedIn

    newService.fetchOAuth2Token(loginFeatureRule.FEATURE1)
    verify(oldLoginService).fetchOAuth2Token()

    newService.setActiveUser("foo")
    verify(oldLoginService).setActiveUser("foo")

    val callback = LoginLogoutCompletedCallback.EMPTY
    newService.logInAsync(
      setOf(loginFeatureRule.FEATURE1),
      PreferredUser.ActiveUser,
      callback,
      null,
    )
    verify(oldLoginService).logIn(isNull(), isNotNull())
  }
}
