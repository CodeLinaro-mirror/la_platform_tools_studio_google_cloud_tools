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
import com.android.testutils.waitForCondition
import com.android.tools.analytics.TestUsageTracker
import com.android.tools.analytics.UsageTracker
import com.android.tools.idea.testing.disposable
import com.google.api.client.auth.oauth2.TokenResponseException
import com.google.api.client.http.HttpTransport
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.common.OAuthDataStore
import com.google.gct.login2.common.UiFacade
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import com.google.wireless.android.sdk.stats.AndroidStudioEvent
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.notification.Notification
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationsManager
import com.intellij.openapi.application.invokeAndWaitIfNeeded
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ProjectRule
import com.intellij.testFramework.TestActionEvent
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
import org.mockito.kotlin.any
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class GoogleLoginServiceTest {
  private val projectRule = ProjectRule()
  private val loginFeatureRule = LoginFeatureRule()
  @get:Rule val rules = RuleChain.outerRule(projectRule).around(loginFeatureRule)!!

  private lateinit var settings: GoogleLoginApplicationSettings

  private val uiFacade = FakeUiFacade()
  private val httpTransport = FakeTokenServerTransport()
  private val oAuthServer = FakeOAuthServer(httpTransport)
  private val tracker =
    TestUsageTracker(VirtualTimeScheduler()).also { UsageTracker.setWriterForTest(it) }
  private val accountClient = FakeGoogleAccountClient(httpTransport)

  @Before
  fun setUp() {
    settings = GoogleLoginApplicationSettings()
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

    val loginStudioEvent =
      tracker.usages
        .map { it.studioEvent }
        .single { it.kind == AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT }
    loginStudioEvent.checkStudioEvent(
      GoogleLoginPluginEvent.EventKind.LOGGED_IN_ON_STUDIO_START,
      userCount = 1,
    )
  }

  @Test
  fun `track all are logged out`() {
    val loginService = initGoogleLoginService()
    runBlocking {
      loginService.logIn(
        features = setOf(loginFeatureRule.FEATURE1),
        loginType = GoogleLoginPluginEvent.LoginType.FEATURE_LOGIN,
      )
    }

    assertThat(settings.activeUser).isEqualTo(TEST_EMAIL)
    assertThat(settings.userEmail2FeaturesStore)
      .containsExactly(
        TEST_EMAIL,
        setOf(loginFeatureRule.FEATURE1.key, loginFeatureRule.ENFORCED.key),
      )

    val loginStudioEvent =
      tracker.usages
        .map { it.studioEvent }
        .single { it.kind == AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT }
    loginStudioEvent.checkStudioEvent(
      GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS,
      buildLoginFeatures(loginFeatureRule.FEATURE1),
      GoogleLoginPluginEvent.LoginType.FEATURE_LOGIN,
      userCount = 0,
    )

    tracker.usages.clear()

    runBlocking { loginService.logOutAllUsers() }

    assertThat(settings.activeUser).isNull()
    assertThat(settings.userEmail2FeaturesStore).isEmpty()

    val logoutStudioEvent =
      tracker.usages
        .map { it.studioEvent }
        .single { it.kind == AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT }
    logoutStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS)
  }

  @Test
  fun `track single user login and logout`() {
    val loginService = initGoogleLoginService()
    runBlocking {
      loginService.logIn(
        features = setOf(loginFeatureRule.FEATURE1),
        loginType = GoogleLoginPluginEvent.LoginType.FEATURE_LOGIN,
      )
    }

    assertThat(settings.activeUser).isEqualTo(TEST_EMAIL)
    assertThat(settings.userEmail2FeaturesStore)
      .containsExactly(
        TEST_EMAIL,
        setOf(loginFeatureRule.FEATURE1.key, loginFeatureRule.ENFORCED.key),
      )

    val loginStudioEvent =
      tracker.usages
        .map { it.studioEvent }
        .single { it.kind == AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT }
    loginStudioEvent.checkStudioEvent(
      GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS,
      buildLoginFeatures(loginFeatureRule.FEATURE1),
      GoogleLoginPluginEvent.LoginType.FEATURE_LOGIN,
      userCount = 0,
    )

    tracker.usages.clear()

    runBlocking { loginService.logOutSingleUser(loginService.activeUserFlow.value!!) }

    assertThat(settings.activeUser).isNull()
    assertThat(settings.userEmail2FeaturesStore).isEmpty()

    val logoutStudioEvent =
      tracker.usages
        .map { it.studioEvent }
        .single { it.kind == AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT }
    logoutStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS)
  }

  @Test
  fun `track multi user login`() {
    val loginService = initGoogleLoginService()
    for (i in 0..3) {
      httpTransport.email = "fake_user$i@gmail.com"
      runBlocking {
        loginService.logIn(
          features = setOf(loginFeatureRule.FEATURE1),
          loginType = GoogleLoginPluginEvent.LoginType.FEATURE_LOGIN,
        )
      }

      val loginStudioEvent =
        tracker.usages
          .map { it.studioEvent }
          .single { it.kind == AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT }
      loginStudioEvent.checkStudioEvent(
        GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS,
        buildLoginFeatures(loginFeatureRule.FEATURE1),
        GoogleLoginPluginEvent.LoginType.FEATURE_LOGIN,
        // Ensure we're tracking the right number of previously-logged-in users
        userCount = i,
      )
      tracker.usages.clear()
    }
  }

  @Test
  fun `can have custom task performed on login completed, log in synchronously`() {
    val loginService = initGoogleLoginService()
    val countdownLatch = CountDownLatch(1)
    val task = LoginCompletedCallback { user, loginType ->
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
    val task = LoginCompletedCallback { user, loginType ->
      assertThat(loginService.activeUserFlow.value?.email).isEqualTo(TEST_EMAIL)
      countdownLatch.countDown()
    }

    invokeAndWaitIfNeeded {
      loginService.logInBlocking(
        features = setOf(loginFeatureRule.FEATURE1),
        loginCompletedCallback = task,
        loginType = GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
      )
    }

    assertThat(countdownLatch.await(2, TimeUnit.SECONDS)).isTrue()
  }

  @Test
  fun `track failed to logout single user`() {
    val errorOAuthServer =
      object : FakeOAuthServer(httpTransport) {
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
        setOf(loginFeatureRule.FEATURE1.key, loginFeatureRule.ENFORCED.key),
      )

    val loginStudioEvent =
      tracker.usages
        .map { it.studioEvent }
        .single { it.kind == AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT }
    loginStudioEvent.checkStudioEvent(
      GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS,
      buildLoginFeatures(loginFeatureRule.FEATURE1),
    )

    tracker.usages.clear()

    runBlocking { loginService.logOutSingleUser(loginService.activeUserFlow.value!!) }

    assertThat(settings.activeUser).isNull()
    assertThat(settings.userEmail2FeaturesStore).isEmpty()

    val logoutStudioEvent =
      tracker.usages
        .map { it.studioEvent }
        .single { it.kind == AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT }
    logoutStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_FAILURE)
  }

  @Test
  fun `track failed to logout all users`() {
    val errorOAuthServer =
      object : FakeOAuthServer(httpTransport) {
        override fun revokeToken(token: String) {
          throw IOException("The token is already revoked.")
        }
      }

    val loginService = initGoogleLoginService(oAuthServer = errorOAuthServer)
    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    val loginStudioEvent =
      tracker.usages
        .map { it.studioEvent }
        .single { it.kind == AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT }
    loginStudioEvent.checkStudioEvent(
      GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS,
      buildLoginFeatures(loginFeatureRule.FEATURE1),
    )

    tracker.usages.clear()

    runBlocking { loginService.logOutAllUsers() }

    val logoutStudioEvent =
      tracker.usages
        .map { it.studioEvent }
        .single { it.kind == AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT }
    logoutStudioEvent.checkStudioEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_FAILURE)
  }

  @Test
  fun `track failed to log in`() {
    val transport = FakeTokenServerTransport(mode = FakeTokenServerTransport.Mode.ERROR)
    val loginService =
      initGoogleLoginService(transport = transport, oAuthServer = FakeOAuthServer(transport))
    runBlocking { loginService.logIn(features = setOf(loginFeatureRule.FEATURE1)) }

    assertThat(settings.activeUser).isNull()
    assertThat(settings.userEmail2FeaturesStore).isEmpty()

    val loginStudioEvent =
      tracker.usages
        .map { it.studioEvent }
        .single { it.kind == AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT }
    loginStudioEvent.checkStudioEvent(
      GoogleLoginPluginEvent.EventKind.LOGIN_WITH_FAILURE,
      buildLoginFeatures(loginFeatureRule.FEATURE1),
    )
  }

  @Test
  fun `refresh access token on start`() {
    fun prepareInitialState() {
      settings.saveIncrementalOAuthData(
        OAuthDataStore(
          userEmail = TEST_EMAIL,
          refreshToken = DEFAULT_REFRESH_TOKEN,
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
                refreshToken = DEFAULT_REFRESH_TOKEN,
                setOf(loginFeatureRule.ENFORCED),
              )
          ),
        )
    }

    prepareInitialState()

    val loginService = initGoogleLoginService()
    val accessToken = loginService.fetchOAuth2Token(loginFeatureRule.ENFORCED)
    assertThat(accessToken).isEqualTo(REFRESHED_ACCESS_TOKEN)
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
    val serverTransport = FakeTokenServerTransport()
    val loginService = initGoogleLoginService(transport = serverTransport)

    // refresh token1 and fail, we clean up the stored oAuth data.
    try {
      serverTransport.mode = FakeTokenServerTransport.Mode.ERROR
      loginService.fetchOAuth2Token(loginFeatureRule.FEATURE1)
    } catch (e: TokenResponseException) {
      // ignore
    } finally {
      assertThat(loginService.activeUserFlow.value?.getAllowedFeatures())
        .containsExactly(loginFeatureRule.ENFORCED)

      assertThat(settings.activeUser).isEqualTo(TEST_EMAIL)
      assertThat(settings.userEmail2FeaturesStore)
        .containsExactly(TEST_EMAIL, setOf(loginFeatureRule.ENFORCED.key))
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
      loginService.logIn(
        features = setOf(loginFeatureRule.FEATURE1),
        GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
        PreferredUser.None,
      )
    }

    verify(spyUiFacade)
      .interactWithBrowser(
        eq(
          (loginFeatureRule.FEATURE1.oAuthScopes + loginFeatureRule.ENFORCED.oAuthScopes).map {
            it.scope
          }
        ),
        eq(null),
        eq(listOf()),
        any(),
      )

    waitForCondition(5.seconds) { loginService.activeUserFlow.value?.email == TEST_EMAIL }
    // check login hint
    clearInvocations(spyUiFacade)
    runBlocking {
      loginService.logIn(
        features = setOf(loginFeatureRule.FEATURE1),
        GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
        PreferredUser.ActiveUser,
      )
    }

    verify(spyUiFacade)
      .interactWithBrowser(
        eq(
          (loginFeatureRule.FEATURE1.oAuthScopes + loginFeatureRule.ENFORCED.oAuthScopes).map {
            it.scope
          }
        ),
        eq(TEST_EMAIL),
        eq(listOf()),
        any(),
      )

    // check no login hint
    clearInvocations(spyUiFacade)
    runBlocking {
      loginService.logIn(
        features = setOf(loginFeatureRule.FEATURE1),
        GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
        PreferredUser.None,
      )
    }

    verify(spyUiFacade)
      .interactWithBrowser(
        eq(
          (loginFeatureRule.FEATURE1.oAuthScopes + loginFeatureRule.ENFORCED.oAuthScopes).map {
            it.scope
          }
        ),
        eq(null),
        eq(listOf()),
        any(),
      )

    // check login hint
    clearInvocations(spyUiFacade)
    runBlocking {
      loginService.logIn(
        features = setOf(loginFeatureRule.FEATURE1),
        GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
        PreferredUser.ActiveUser,
      )
    }
    verify(spyUiFacade)
      .interactWithBrowser(
        eq(
          (loginFeatureRule.FEATURE1.oAuthScopes + loginFeatureRule.ENFORCED.oAuthScopes).map {
            it.scope
          }
        ),
        eq(TEST_EMAIL),
        eq(listOf()),
        any(),
      )

    // check login hint
    clearInvocations(spyUiFacade)
    runBlocking {
      loginService.logIn(
        features = setOf(loginFeatureRule.FEATURE1),
        GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
        PreferredUser.User("user2@gmail.com"),
      )
    }

    verify(spyUiFacade)
      .interactWithBrowser(
        eq(
          (loginFeatureRule.FEATURE1.oAuthScopes + loginFeatureRule.ENFORCED.oAuthScopes).map {
            it.scope
          }
        ),
        eq("user2@gmail.com"),
        eq(listOf()),
        any(),
      )
  }

  @Test
  fun `maybe ask user to confirm user switch`() {
    val spyUiFacade: UiFacade = spy(FakeUiFacade())
    val loginService = initGoogleLoginService(uiFacade = spyUiFacade)

    httpTransport.email = "user1@gmail.com"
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
    httpTransport.email = "user2@gmail.com"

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
    httpTransport.email = "user2@gmail.com"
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
  fun `update active user irrespective of active user switch intention`() {
    val spyUiFacade: UiFacade = spy(FakeUiFacade())
    val loginService = initGoogleLoginService(uiFacade = spyUiFacade)

    httpTransport.email = "user1@gmail.com"
    runBlocking {
      loginService.logIn(
        features = setOf(loginFeatureRule.ENFORCED),
        preferredUser = PreferredUser.User("user1@gmail.com"),
        switchActiveUserIfApplicable = false,
      )
    }
    val (email1, user1) = loginService.allUsersFlow.value.entries.single()
    verify(spyUiFacade, never()).askYesOrNo(any(), any())
    assertThat(email1).isEqualTo("user1@gmail.com")
    assertThat(loginService.activeUserFlow.value).isEqualTo(user1)
    assertThat(user1.email).isEqualTo("user1@gmail.com")
    assertThat(loginService.activeUserFlow.value?.getAllowedFeatures())
      .containsExactly(loginFeatureRule.ENFORCED)

    // Has prompt as there's user switch during the authorization flow.
    clearInvocations(spyUiFacade)

    runBlocking {
      loginService.logIn(
        features = setOf(loginFeatureRule.FEATURE1),
        preferredUser = PreferredUser.User("user1@gmail.com"),
        switchActiveUserIfApplicable = false,
      )
    }
    verify(spyUiFacade, never()).askYesOrNo(any(), any())
    assertThat(loginService.allUsersFlow.value.keys).containsExactly("user1@gmail.com")
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user1@gmail.com")
    assertThat(loginService.activeUserFlow.value?.getAllowedFeatures())
      .containsExactly(loginFeatureRule.ENFORCED, loginFeatureRule.FEATURE1)
  }

  @Test
  fun `no active user switch if it's not required`() {
    val spyUiFacade: UiFacade = spy(FakeUiFacade())
    val loginService = initGoogleLoginService(uiFacade = spyUiFacade)

    httpTransport.email = "user1@gmail.com"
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

    clearInvocations(spyUiFacade)

    httpTransport.email = "user2@gmail.com"
    runBlocking {
      loginFeatureRule.FEATURE4.logIn(preferredUser = PreferredUser.User("user2@gmail.com"))
    }

    verify(spyUiFacade, never()).askYesOrNo(any(), any())
    assertThat(loginService.allUsersFlow.value.keys)
      .containsExactly("user1@gmail.com", "user2@gmail.com")
    assertThat(loginService.activeUserFlow.value?.email).isEqualTo("user1@gmail.com")
  }

  @Test
  fun `has active user switch if one of the feature requires active user switch`() {
    val spyUiFacade: UiFacade = spy(FakeUiFacade())
    val loginService = initGoogleLoginService(uiFacade = spyUiFacade)

    httpTransport.email = "user1@gmail.com"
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

    clearInvocations(spyUiFacade)

    httpTransport.email = "user2@gmail.com"
    runBlocking {
      loginService.logIn(
        features =
          setOf(loginFeatureRule.ENFORCED, loginFeatureRule.FEATURE1, loginFeatureRule.FEATURE4),
        preferredUser = PreferredUser.User("user2@gmail.com"),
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
      GoogleLoginServiceImpl(accountClient, httpTransport, uiFacade, oAuthServer, settings).apply {
        application.replaceService(GoogleLoginService::class.java, this, projectRule.disposable)
        Disposer.register(projectRule.disposable, this)
      }
    val activeUserFlow = service.activeUserFlow
    val allUsersFlow = service.allUsersFlow
    assertThat(activeUserFlow.value).isNull()
    assertThat(allUsersFlow.value).isEmpty()
    lock.release()
    invokeAndWaitIfNeeded {
      service.logInBlocking(loginType = GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE)
    }
    waitForCondition(1.seconds) { activeUserFlow.value?.email == "test_user@gmail.com" }
    waitForCondition(1.seconds) { allUsersFlow.value.containsKey("test_user@gmail.com") }
  }

  @Test
  fun `test vetoable listener returning true`() {
    val loginService = initGoogleLoginService()
    val countDownLatch = CountDownLatch(1)
    val logoutListener = createVetoableLogoutListener(true) { countDownLatch.countDown() }
    loginService.addVetoableLogoutListener(logoutListener)
    invokeAndWaitIfNeeded { loginService.logOutAllUsersAsync() }
    assertThat(countDownLatch.count).isEqualTo(0)
  }

  @Test
  fun `test vetoable listener returning false`() {
    val loginService = initGoogleLoginService()
    val countDownLatch = CountDownLatch(1)
    val logoutListener = createVetoableLogoutListener(false) { countDownLatch.countDown() }
    loginService.addVetoableLogoutListener(logoutListener)
    invokeAndWaitIfNeeded { loginService.logOutAllUsersAsync() }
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
    invokeAndWaitIfNeeded { loginService.logOutAllUsersAsync() }
    assertThat(countDownLatch.count).isEqualTo(5)
  }

  @Test
  fun `test signout prompt when logging out all users`() {
    val spyUiFacade = spy(FakeUiFacade())
    val service = initGoogleLoginService(uiFacade = spyUiFacade)

    invokeAndWaitIfNeeded { service.logOutAllUsersAsync() }

    verify(spyUiFacade)
      .askYesOrNo(
        eq("Sign out?"),
        eq("Are you sure you want to sign out? This will sign out all logged in users."),
      )
  }

  @Test
  fun `notification sign in tracks correct LoginType`() {
    settings.saveIncrementalOAuthData(
      OAuthDataStore(
        userEmail = TEST_EMAIL,
        refreshToken = "refresh_token1",
        setOf(loginFeatureRule.ENFORCED),
      )
    )
    settings.saveActiveUser(TEST_EMAIL)

    val serverTransport = FakeTokenServerTransport()
    val loginService = initGoogleLoginService(transport = serverTransport)
    serverTransport.mode = FakeTokenServerTransport.Mode.ERROR

    try {
      loginService.fetchOAuth2Token(loginFeatureRule.ENFORCED)
    } catch (ignored: Exception) {}

    val notification =
      NotificationsManager.getNotificationsManager()
        .getNotificationsOfType(Notification::class.java, projectRule.project)
        .first()
    val signInAction = notification.actions[0] as NotificationAction
    invokeAndWaitIfNeeded {
      signInAction.actionPerformed(TestActionEvent.createTestEvent(), notification)
    }

    val loginStudioEvent =
      tracker.usages
        .map { it.studioEvent.googleLoginEvent }
        .first { it.event == GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS }

    assertThat(loginStudioEvent.loginType)
      .isEqualTo(GoogleLoginPluginEvent.LoginType.AUTH_ERROR_NOTIFICATION_LOGIN)
  }

  private fun initGoogleLoginService(
    transport: HttpTransport = this.httpTransport,
    uiFacade: UiFacade = this.uiFacade,
    oAuthServer: OAuthServer = this.oAuthServer,
  ): GoogleLoginService {
    return GoogleLoginServiceImpl(accountClient, transport, uiFacade, oAuthServer, settings).apply {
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
