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
package com.google.gct.login2.settings

import com.android.flags.junit.FlagRule
import com.android.tools.idea.flags.StudioFlags
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.FakeLoginFeature
import com.google.gct.login2.LoginFeatureRule
import com.google.gct.login2.common.OAuthDataStore
import com.intellij.openapi.application.ApplicationManager
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.replaceService
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

private const val USER1 = "user1@test.com"
private const val USER2 = "user2@test.com"
private const val REFRESH_TOKEN_1 = "test_refresh_token_1"
private const val REFRESH_TOKEN_2 = "test_refresh_token_2"

class GoogleLoginApplicationSettingsTest {
  private val applicationRule = ApplicationRule()
  private val loginFeatureRule = LoginFeatureRule()
  private val disposableRule = DisposableRule()

  @get:Rule
  val rules =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, true))
      .around(applicationRule)
      .around(loginFeatureRule)
      .around(disposableRule)

  private lateinit var secretStore: GoogleLoginSecretStore
  private lateinit var settings: GoogleLoginApplicationSettings

  @Before
  fun setUp() {
    secretStore = GoogleLoginSecretStore()
    settings = GoogleLoginApplicationSettings(secretStore)

    ApplicationManager.getApplication()
      .replaceService(
        GoogleLoginApplicationSettings::class.java,
        settings,
        disposableRule.disposable,
      )
  }

  @Test
  fun `test clear all oAuth data`() {
    fun prepareInitialState() {
      val state =
        GoogleLoginApplicationSettings().apply {
          activeUser = USER1
          userEmail2FeaturesStore[USER1] =
            setOf(loginFeatureRule.FEATURE1.name, loginFeatureRule.FEATURE2.name)

          secretStore.save(
            getKey(USER1),
            """
              {"${loginFeatureRule.FEATURE1.name}":"test_refresh_token_1","${loginFeatureRule.FEATURE2.name}":"test_refresh_token_2"}
            """
              .trimIndent(),
          )
        }

      settings.loadState(state)
    }

    prepareInitialState()
    settings.clearAllStoredOAuthData()
    settings.clearActiveUser()

    with(settings.state) {
      assertThat(activeUser).isNull()
      assertThat(userEmail2FeaturesStore).isEmpty()

      assertThat(secretStore.retrieve(getKey(USER1))).isNull()
    }
  }

  @Test
  fun `test clear single user oAuth data`() {
    fun prepareInitialState() {
      val state =
        GoogleLoginApplicationSettings().apply {
          activeUser = USER1

          userEmail2FeaturesStore[USER1] =
            setOf(loginFeatureRule.FEATURE1.name, loginFeatureRule.FEATURE2.name)
          userEmail2FeaturesStore[USER2] =
            setOf(loginFeatureRule.FEATURE1.name, loginFeatureRule.FEATURE2.name)

          secretStore.save(
            getKey(USER1),
            """
              {"${loginFeatureRule.FEATURE1.name}":"1.1","${loginFeatureRule.FEATURE2.name}":"1.2"}
            """
              .trimIndent(),
          )
          secretStore.save(
            getKey(USER2),
            """
              {"${loginFeatureRule.FEATURE1.name}":"1.1","${loginFeatureRule.FEATURE2.name}":"1.2"}
            """
              .trimIndent(),
          )
        }

      settings.loadState(state)
    }

    prepareInitialState()

    settings.clearStoredOAuthData(USER2)
    settings.clearActiveUserIfApplicable(USER2)

    with(settings.state) {
      assertThat(activeUser).isEqualTo(USER1)
      assertThat(userEmail2FeaturesStore)
        .containsExactlyEntriesIn(
          mapOf(USER1 to setOf(loginFeatureRule.FEATURE1.name, loginFeatureRule.FEATURE2.name))
        )

      assertThat(secretStore.retrieve(getKey(USER2))).isNull()
      assertThat(secretStore.retrieve(getKey(USER1)))
        .isEqualTo(
          """
          {"test_feature_1":"1.1","test_feature_2":"1.2"}
        """
            .trimIndent()
        )
    }
  }

  @Test
  fun `test save and load oAuth data for a single user`() {
    ensureInitialEmptyState()
    settings.saveAllOAuthDataByUser(
      USER1,
      listOf(
        OAuthDataStore(
          userEmail = USER1,
          refreshToken = REFRESH_TOKEN_1,
          setOf(loginFeatureRule.FEATURE1),
        ),
        OAuthDataStore(
          userEmail = USER1,
          refreshToken = REFRESH_TOKEN_1,
          setOf(loginFeatureRule.FEATURE2),
        ),
      ),
    )

    settings.saveActiveUser(USER1)

    with(settings.state) {
      assertThat(activeUser).isEqualTo(USER1)
      assertThat(userEmail2FeaturesStore)
        .containsExactly(
          USER1,
          setOf(loginFeatureRule.FEATURE1.name, loginFeatureRule.FEATURE2.name),
        )
    }

    assertThat(settings.loadOAuthData())
      .containsExactly(
        USER1,
        mapOf(
          loginFeatureRule.FEATURE1 to
            OAuthDataStore(
              userEmail = USER1,
              refreshToken = REFRESH_TOKEN_1,
              setOf(loginFeatureRule.FEATURE1),
            ),
          loginFeatureRule.FEATURE2 to
            OAuthDataStore(
              userEmail = USER1,
              refreshToken = REFRESH_TOKEN_1,
              setOf(loginFeatureRule.FEATURE2),
            ),
        ),
      )
  }

  @Test
  fun `test save and load incremental oAuth data for a single user`() {
    ensureInitialEmptyState()
    settings.saveIncrementalOAuthData(
      OAuthDataStore(
        userEmail = USER1,
        refreshToken = REFRESH_TOKEN_1,
        setOf(loginFeatureRule.FEATURE1),
      )
    )
    settings.saveIncrementalOAuthData(
      OAuthDataStore(
        userEmail = USER1,
        refreshToken = REFRESH_TOKEN_1,
        setOf(loginFeatureRule.FEATURE2),
      )
    )
    settings.saveActiveUser(USER1)

    with(settings.state) {
      assertThat(activeUser).isEqualTo(USER1)
      assertThat(userEmail2FeaturesStore)
        .containsExactly(
          USER1,
          setOf(loginFeatureRule.FEATURE1.name, loginFeatureRule.FEATURE2.name),
        )
    }

    assertThat(settings.loadOAuthData())
      .containsExactly(
        USER1,
        mapOf(
          loginFeatureRule.FEATURE1 to
            OAuthDataStore(
              userEmail = USER1,
              refreshToken = REFRESH_TOKEN_1,
              setOf(loginFeatureRule.FEATURE1),
            ),
          loginFeatureRule.FEATURE2 to
            OAuthDataStore(
              userEmail = USER1,
              refreshToken = REFRESH_TOKEN_1,
              setOf(loginFeatureRule.FEATURE2),
            ),
        ),
      )
  }

  @Test
  fun `test save and load oAuth data for multiple users`() {
    ensureInitialEmptyState()
    settings.saveIncrementalOAuthData(
      OAuthDataStore(
        userEmail = USER1,
        refreshToken = REFRESH_TOKEN_1,
        setOf(loginFeatureRule.FEATURE1),
      )
    )
    settings.saveIncrementalOAuthData(
      OAuthDataStore(
        userEmail = USER2,
        refreshToken = REFRESH_TOKEN_2,
        setOf(loginFeatureRule.FEATURE2),
      )
    )
    settings.saveActiveUser(USER2)

    with(settings.state) {
      assertThat(activeUser).isEqualTo(USER2)
      assertThat(userEmail2FeaturesStore)
        .containsExactly(
          USER1,
          setOf(loginFeatureRule.FEATURE1.name),
          USER2,
          setOf(loginFeatureRule.FEATURE2.name),
        )
    }

    assertThat(settings.loadOAuthData())
      .containsExactly(
        USER1,
        mapOf(
          loginFeatureRule.FEATURE1 to
            OAuthDataStore(
              userEmail = USER1,
              refreshToken = REFRESH_TOKEN_1,
              setOf(loginFeatureRule.FEATURE1),
            )
        ),
        USER2,
        mapOf(
          loginFeatureRule.FEATURE2 to
            OAuthDataStore(
              userEmail = USER2,
              refreshToken = REFRESH_TOKEN_2,
              setOf(loginFeatureRule.FEATURE2),
            )
        ),
      )
  }

  @Test
  fun `test no oAuth data restored for no longer available feature`() {
    ensureInitialEmptyState()

    val noLongerAvailableFeature = FakeLoginFeature("no_longer_available_feature", setOf("scope"))
    settings.saveIncrementalOAuthData(
      OAuthDataStore(
        userEmail = USER1,
        refreshToken = REFRESH_TOKEN_1,
        setOf(noLongerAvailableFeature, loginFeatureRule.FEATURE2),
      )
    )

    settings.saveActiveUser(USER1)

    with(settings.state) {
      assertThat(activeUser).isEqualTo(USER1)
      assertThat(userEmail2FeaturesStore)
        .containsExactly(
          USER1,
          setOf("no_longer_available_feature", loginFeatureRule.FEATURE2.name),
        )
    }

    // Check no "no_longer_available_feature" associated oAuth data is restored.
    assertThat(settings.loadOAuthData())
      .containsExactly(
        USER1,
        mapOf(
          loginFeatureRule.FEATURE2 to
            OAuthDataStore(
              userEmail = USER1,
              refreshToken = REFRESH_TOKEN_1,
              setOf(loginFeatureRule.FEATURE2),
            )
        ),
      )
  }

  @Test
  fun `test migration from the old key to the new key`() {
    ensureInitialEmptyState()
    settings.saveAllOAuthDataByUser(
      USER1,
      listOf(
        OAuthDataStore(
          userEmail = USER1,
          refreshToken = REFRESH_TOKEN_1,
          setOf(loginFeatureRule.FEATURE1),
        ),
        OAuthDataStore(
          userEmail = USER1,
          refreshToken = REFRESH_TOKEN_1,
          setOf(loginFeatureRule.FEATURE2),
        ),
      ),
      isStaleKey = true,
    )

    settings.saveActiveUser(USER1)

    with(settings.state) {
      assertThat(activeUser).isEqualTo(USER1)
      assertThat(userEmail2FeaturesStore)
        .containsExactly(
          USER1,
          setOf(loginFeatureRule.FEATURE1.name, loginFeatureRule.FEATURE2.name),
        )
    }

    val expectedFeature2OAuthDataStore =
      mapOf(
        loginFeatureRule.FEATURE1 to
          OAuthDataStore(
            userEmail = USER1,
            refreshToken = REFRESH_TOKEN_1,
            setOf(loginFeatureRule.FEATURE1),
          ),
        loginFeatureRule.FEATURE2 to
          OAuthDataStore(
            userEmail = USER1,
            refreshToken = REFRESH_TOKEN_1,
            setOf(loginFeatureRule.FEATURE2),
          ),
      )

    // check we load successfully from the old key
    assertThat(settings.loadOAuthData()).containsExactly(USER1, expectedFeature2OAuthDataStore)

    // check we load successfully from the new key (implicitly)
    assertThat(settings.loadOAuthData()).containsExactly(USER1, expectedFeature2OAuthDataStore)
  }

  private fun ensureInitialEmptyState() {
    settings.loadState(GoogleLoginApplicationSettings())
  }

  private fun getKey(user: String): String {
    return GoogleLoginApplicationSettings.getRefreshTokenKey(user)
  }
}
