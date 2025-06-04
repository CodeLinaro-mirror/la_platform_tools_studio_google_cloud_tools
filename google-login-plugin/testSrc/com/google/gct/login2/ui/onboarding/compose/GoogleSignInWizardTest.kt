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
package com.google.gct.login2.ui.onboarding.compose

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import com.android.testutils.VirtualTimeScheduler
import com.android.tools.adtui.compose.utils.StudioComposeTestRule.Companion.createStudioComposeTestRule
import com.android.tools.adtui.swing.HeadlessDialogRule
import com.android.tools.analytics.TestUsageTracker
import com.android.tools.analytics.UsageTracker
import com.android.tools.idea.flags.StudioFlags
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.LoginFeature
import com.google.gct.login2.LoginFeatureRule
import com.google.gct.login2.LoginUsersRule
import com.google.gct.login2.TEST_EMAIL
import com.google.gct.login2.buildLoginFeatures
import com.google.gct.login2.checkStudioEvent
import com.google.gct.login2.ui.onboarding.allowedFeaturesList
import com.google.gct.wizard.FakeController
import com.google.gct.wizard.WizardState
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.testFramework.EdtRule
import com.intellij.testFramework.ProjectRule
import com.intellij.testFramework.RunsInEdt
import icons.StudioIcons
import icons.StudioIllustrationsCompose
import javax.swing.Icon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.jewel.ui.icon.IconKey
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

// Tests for compose version of combined sign-in wizard
@RunsInEdt
class GoogleSignInWizardTest {
  private val composeTestRule = createStudioComposeTestRule()
  private val loginFeatureRule = LoginFeatureRule()
  private val loginUsersRule = LoginUsersRule()

  @get:Rule
  val chain =
    RuleChain.outerRule(EdtRule())
      .around(ProjectRule())
      .around(HeadlessDialogRule())
      .around(composeTestRule)
      .around(loginFeatureRule)
      .around(loginUsersRule)!!

  private lateinit var tracker: TestUsageTracker
  private val scope = CoroutineScope(Dispatchers.Unconfined)

  @Before
  fun setUp() {
    tracker = TestUsageTracker(VirtualTimeScheduler())
    UsageTracker.setWriterForTest(tracker)
  }

  @After
  fun tearDown() {
    tracker.close()
    UsageTracker.cleanAfterTesting()
  }

  @Test
  fun `test cloud service step contents`() {
    loginFeatureRule.prepareFeatures()

    val signInPage = SignInStepPage()
    val state = WizardState()
    val controller = FakeController(listOf(signInPage), state, scope)

    // verify the current page: signInPage
    assertThat(controller.currentPage).isEqualTo(signInPage)
    assertThat(controller.hasPreviousPage()).isFalse()
    assertThat(controller.hasNextPage()).isFalse()
    composeTestRule.setContent { controller.CurrentComposablePage() }

    composeTestRule.onNodeWithText(loginFeatureRule.FEATURE1.title).assertIsDisplayed()

    composeTestRule.onNodeWithText(loginFeatureRule.FEATURE2.title).assertIsDisplayed()

    // verify that all features are checked by default
    assertThat(state.getOrCreateState { GoogleSignInWizard.SignInState() }.requiredIntegrations)
      .containsExactly(loginFeatureRule.FEATURE1, loginFeatureRule.FEATURE2)
  }

  @Test
  fun `test user interactions`() {
    loginFeatureRule.prepareFeatures()

    val signInPage = SignInStepPage()
    val state = WizardState()
    val controller = FakeController(listOf(signInPage), state, scope)

    composeTestRule.setContent { controller.CurrentComposablePage() }

    if (StudioFlags.USE_1P_LOGIN_UI.get()) {
      check1pLabel(5)
    }

    // uncheck feature 1 by clicking on the name
    composeTestRule
      .onNodeWithText(loginFeatureRule.FEATURE1.title)
      .assertIsDisplayed()
      .performClick()

    if (StudioFlags.USE_1P_LOGIN_UI.get()) {
      check1pLabel(3)
    }

    // uncheck feature 2 by clicking on the name
    composeTestRule
      .onNodeWithText(loginFeatureRule.FEATURE2.title)
      .assertIsDisplayed()
      .performClick()

    if (StudioFlags.USE_1P_LOGIN_UI.get()) {
      check1pLabel(2)
    }

    // verify that none features are checked
    assertThat(state.getOrCreateState { GoogleSignInWizard.SignInState() }.requiredIntegrations)
      .isEmpty()

    // check feature 1 by clicking on the description section
    composeTestRule
      .onNodeWithText(loginFeatureRule.FEATURE1.onboardingWizardEntry!!.description)
      .assertIsDisplayed()
      .performClick()

    if (StudioFlags.USE_1P_LOGIN_UI.get()) {
      check1pLabel(4)
    }

    // check feature 2 by clicking on the description section
    composeTestRule
      .onNodeWithText(loginFeatureRule.FEATURE2.onboardingWizardEntry!!.description)
      .assertIsDisplayed()
      .performClick()

    if (StudioFlags.USE_1P_LOGIN_UI.get()) {
      check1pLabel(5)
    }

    // verify that all features are checked
    assertThat(state.getOrCreateState { GoogleSignInWizard.SignInState() }.requiredIntegrations)
      .containsExactly(loginFeatureRule.FEATURE1, loginFeatureRule.FEATURE2)
  }

  @Test
  fun `test login action and metrics`() {
    loginFeatureRule.prepareFeatures()

    val signInPage = SignInStepPage()
    val state = WizardState()
    val controller = FakeController(listOf(signInPage), state, scope)
    composeTestRule.setContent { controller.CurrentComposablePage() }

    composeTestRule.onNodeWithText("Finish").performClick()

    assertThat(loginUsersRule.getUser(TEST_EMAIL)!!.getAllowedFeatures())
      .containsExactly(
        loginFeatureRule.FEATURE1,
        loginFeatureRule.FEATURE2,
        loginFeatureRule.ENFORCED,
      )

    tracker.checkTrackedContents(listOf(loginFeatureRule.FEATURE1, loginFeatureRule.FEATURE2))
  }

  private fun check1pLabel(numScopes: Int) =
    composeTestRule
      .onNodeWithText("will be requested", substring = true)
      .assertIsDisplayed()
      .assertTextEquals("$numScopes scopes will be requested.")
}

private fun LoginFeatureRule.prepareFeatures() {
  FEATURE1.apply {
    onboardingWizardEntry =
      object : LoginFeature.OnboardingWizardEntry {
        override val icon: Icon
          get() = StudioIcons.Common.ANDROID_HEAD

        override val composeIconKey: IconKey
          get() = StudioIllustrationsCompose.Common.GoogleLogo

        override val title: String = this@apply.title
        override val annotatedTitle: AnnotatedString
          get() = buildAnnotatedString { append(title) }

        override val description: String = "description of $key"
      }
  }

  FEATURE2.apply {
    onboardingWizardEntry =
      object : LoginFeature.OnboardingWizardEntry {
        override val icon: Icon
          get() = StudioIcons.Common.ANDROID_HEAD

        override val composeIconKey: IconKey
          get() = StudioIllustrationsCompose.Common.GoogleLogo

        override val title: String = this@apply.title
        override val annotatedTitle: AnnotatedString
          get() = buildAnnotatedString { append(title) }

        override val description: String = "description of $key"
      }
  }

  // Make sure our features are list in [CloudServicesChooserStep] by the predefined order.
  allowedFeaturesList.apply {
    clear()
    addAll(listOf(FEATURE1.key, FEATURE2.key, FEATURE3.key))
  }
}

internal fun TestUsageTracker.checkTrackedContents(expectedFeatures: List<LoginFeature>) {
  val loginUsage = usages
  assertThat(loginUsage.size).isEqualTo(1)
  val loginStudioEvent = loginUsage[0].studioEvent
  loginStudioEvent.checkStudioEvent(
    GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS,
    buildLoginFeatures(*expectedFeatures.toTypedArray()),
    GoogleLoginPluginEvent.LoginType.COMBINED_LOGIN,
  )
}
