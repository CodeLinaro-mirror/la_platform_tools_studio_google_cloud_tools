package com.google.gct.login2

import com.android.testutils.waitForCondition
import com.google.common.truth.Truth.assertThat
import com.google.gct.login.GoogleLoginPrefsRule
import com.google.gct.login.common.OAuthData
import com.google.gct.login2.common.OAuthDataStore
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.DisposableRule
import kotlin.time.Duration.Companion.seconds
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class V2MigrationUtilsKtTest {
  private val applicationRule = ApplicationRule()
  private val loginFeatureRule = LoginFeatureRule()
  private val disposableRule = DisposableRule()
  private val prefsRule = GoogleLoginPrefsRule()

  private lateinit var settings: GoogleLoginApplicationSettings

  @get:Rule
  val rules =
    RuleChain.outerRule(applicationRule)
      .around(prefsRule)
      .around(loginFeatureRule)
      .around(disposableRule)

  @Before
  fun setUp() {
    settings = GoogleLoginApplicationSettings()
  }

  @Test
  fun `load from v2`() {
    fun setUpOldOAuthStorage() {
      prefsRule.prefs.saveActiveUser("foo@bar.com")
      prefsRule.prefs.saveOAuthData(
        OAuthData(
          "test-access-token",
          "test-refresh-token",
          "foo@bar.com",
          loginFeatureRule.FEATURE1.oAuthScopes.map { it.scope }.toSortedSet(),
          100,
        )
      )
    }

    fun setUpNewOAuthStorage() {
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

    setUpOldOAuthStorage()
    setUpNewOAuthStorage()

    val loginService = createGoogleLoginService()
    with(loginService.allUsersFlow.value) {
      assertThat(size).isEqualTo(1)
      assertThat(entries.single().key).isEqualTo(TEST_EMAIL)
      assertThat(entries.single().value.getAllowedFeatures())
        .containsExactlyElementsIn(setOf(loginFeatureRule.FEATURE1))
    }
  }

  @Test
  fun `load from v1, single user, single feature`() {
    fun setUpOldOAuthStorage() {
      prefsRule.prefs.saveActiveUser("foo@bar.com")
      prefsRule.prefs.saveOAuthData(
        OAuthData(
          "test-access-token",
          "test-refresh-token",
          "foo@bar.com",
          loginFeatureRule.FEATURE1.oAuthScopes.map { it.scope }.toSortedSet(),
          100,
        )
      )
    }

    setUpOldOAuthStorage()
    val loginService = createGoogleLoginService()

    val (email, user) = loginService.allUsersFlow.value.entries.single()
    assertThat(email).isEqualTo("foo@bar.com")
    assertThat(loginService.activeUserFlow.value).isEqualTo(user)
    assertThat(user.email).isEqualTo("foo@bar.com")
    assertThat(user.feature2LoginStateMap.keys).containsAllIn(setOf(loginFeatureRule.FEATURE1))
    assertThat(user.feature2LoginStateMap[loginFeatureRule.FEATURE1]!!.getAllowedFeatures())
      .isEqualTo(setOf(loginFeatureRule.FEATURE1))

    assertThat(settings.activeUser).isEqualTo("foo@bar.com")
    assertThat(settings.userEmail2FeaturesStore)
      .containsExactlyEntriesIn(mapOf("foo@bar.com" to setOf(loginFeatureRule.FEATURE1.key)))
  }

  @Test
  fun `old data is deleted after v1 to v2 migration`() {
    fun setUpOldOAuthStorage() {
      prefsRule.prefs.saveActiveUser("foo@bar.com")
      prefsRule.prefs.saveOAuthData(
        OAuthData(
          "test-access-token",
          "test-refresh-token",
          "foo@bar.com",
          (loginFeatureRule.FEATURE1.oAuthScopes +
              loginFeatureRule.FEATURE2.oAuthScopes +
              loginFeatureRule.ENFORCED.oAuthScopes)
            .map { it.scope }
            .toSortedSet(),
          100,
        )
      )

      assertThat(prefsRule.prefs.getActiveUser()).isEqualTo("foo@bar.com")
      assertThat(prefsRule.prefs.getStoredUsers()).containsExactly("foo@bar.com")
    }

    setUpOldOAuthStorage()
    val loginService = createGoogleLoginService()

    val (email, user) = loginService.allUsersFlow.value.entries.single()
    assertThat(email).isEqualTo("foo@bar.com")
    assertThat(loginService.activeUserFlow.value).isEqualTo(user)
    assertThat(user.email).isEqualTo("foo@bar.com")
    assertThat(user.feature2LoginStateMap.keys)
      .containsAllIn(
        setOf(loginFeatureRule.FEATURE1, loginFeatureRule.FEATURE2, loginFeatureRule.ENFORCED)
      )

    assertThat(settings.activeUser).isEqualTo("foo@bar.com")
    assertThat(settings.userEmail2FeaturesStore)
      .containsExactlyEntriesIn(
        mapOf(
          "foo@bar.com" to
            setOf(
              loginFeatureRule.FEATURE1.key,
              loginFeatureRule.FEATURE2.key,
              loginFeatureRule.ENFORCED.key,
            )
        )
      )

    // check old data is deleted
    assertThat(prefsRule.prefs.getActiveUser()).isNull()
    assertThat(prefsRule.prefs.getStoredUsers()).isEmpty()
  }

  @Test
  fun `load from v1, single user, multiple features`() {
    fun setUpOldOAuthStorage() {
      prefsRule.prefs.saveActiveUser("foo@bar.com")
      prefsRule.prefs.saveOAuthData(
        OAuthData(
          "test-access-token",
          "test-refresh-token",
          "foo@bar.com",
          (loginFeatureRule.FEATURE1.oAuthScopes + loginFeatureRule.ENFORCED.oAuthScopes)
            .map { it.scope }
            .toSortedSet(),
          100,
        )
      )
    }

    setUpOldOAuthStorage()
    val loginService = createGoogleLoginService()

    val (email, user) = loginService.allUsersFlow.value.entries.single()
    assertThat(email).isEqualTo("foo@bar.com")
    assertThat(loginService.activeUserFlow.value).isEqualTo(user)
    assertThat(user.email).isEqualTo("foo@bar.com")
    assertThat(user.feature2LoginStateMap.keys)
      .containsAllIn(setOf(loginFeatureRule.FEATURE1, loginFeatureRule.ENFORCED))
    assertThat(user.feature2LoginStateMap[loginFeatureRule.FEATURE1]!!.getAllowedFeatures())
      .isEqualTo(setOf(loginFeatureRule.FEATURE1, loginFeatureRule.ENFORCED))
    assertThat(user.feature2LoginStateMap[loginFeatureRule.ENFORCED]!!.getAllowedFeatures())
      .isEqualTo(setOf(loginFeatureRule.FEATURE1, loginFeatureRule.ENFORCED))

    assertThat(settings.activeUser).isEqualTo("foo@bar.com")
    assertThat(settings.userEmail2FeaturesStore)
      .containsExactlyEntriesIn(
        mapOf("foo@bar.com" to setOf(loginFeatureRule.FEATURE1.key, loginFeatureRule.ENFORCED.key))
      )
  }

  @Test
  fun `load from v1, multiple users`() {
    fun setUpOldOAuthStorage() {
      prefsRule.prefs.saveActiveUser("foo@bar.com")
      prefsRule.prefs.saveOAuthData(
        OAuthData(
          "test-access-token1",
          "test-refresh-token1",
          "foo@bar.com",
          loginFeatureRule.FEATURE1.oAuthScopes.map { it.scope }.toSortedSet(),
          100,
        )
      )
      prefsRule.prefs.saveOAuthData(
        OAuthData(
          "test-access-token2",
          "test-refresh-token2",
          TEST_EMAIL,
          loginFeatureRule.FEATURE2.oAuthScopes.map { it.scope }.toSortedSet(),
          100,
        )
      )
    }

    setUpOldOAuthStorage()
    val loginService = createGoogleLoginService()
    with(loginService.allUsersFlow.value) {
      assertThat(size).isEqualTo(2)
      assertThat(keys).containsExactly("foo@bar.com", TEST_EMAIL)

      val user1 = loginService.allUsersFlow.value["foo@bar.com"]!!
      assertThat(loginService.activeUserFlow.value).isEqualTo(user1)
      assertThat(user1.email).isEqualTo("foo@bar.com")
      assertThat(user1.feature2LoginStateMap.keys).containsAllIn(setOf(loginFeatureRule.FEATURE1))
      assertThat(user1.feature2LoginStateMap[loginFeatureRule.FEATURE1]!!.getAllowedFeatures())
        .isEqualTo(setOf(loginFeatureRule.FEATURE1))

      val user2 = loginService.allUsersFlow.value[TEST_EMAIL]!!
      assertThat(user2.email).isEqualTo(TEST_EMAIL)
      assertThat(user2.feature2LoginStateMap.keys).containsAllIn(setOf(loginFeatureRule.FEATURE2))
      assertThat(user2.feature2LoginStateMap[loginFeatureRule.FEATURE2]!!.getAllowedFeatures())
        .isEqualTo(setOf(loginFeatureRule.FEATURE2))

      assertThat(settings.activeUser).isEqualTo("foo@bar.com")
      assertThat(settings.userEmail2FeaturesStore)
        .containsExactlyEntriesIn(
          mapOf(
            "foo@bar.com" to setOf(loginFeatureRule.FEATURE1.key),
            TEST_EMAIL to setOf(loginFeatureRule.FEATURE2.key),
          )
        )
    }
  }

  private fun createGoogleLoginService(): GoogleLoginServiceImpl {
    val transport = FakeTokenServerTransport()
    return GoogleLoginServiceImpl(
        FakeGoogleAccountClient(transport),
        transport,
        FakeUiFacade(),
        FakeOAuthServer(transport),
        settings,
        prefsRule.prefs,
      )
      .apply {
        Disposer.register(disposableRule.disposable, this)
        waitForCondition(1.seconds) { isInitialized }
      }
  }
}
