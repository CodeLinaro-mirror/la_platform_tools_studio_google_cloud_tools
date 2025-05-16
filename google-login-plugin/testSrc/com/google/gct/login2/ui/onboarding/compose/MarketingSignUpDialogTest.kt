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

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.android.flags.junit.FlagRule
import com.android.tools.adtui.compose.utils.StudioComposeTestRule.Companion.createStudioComposeTestRule
import com.android.tools.idea.concurrency.createCoroutineScope
import com.android.tools.idea.flags.StudioFlags
import com.android.tools.idea.testing.disposable
import com.google.common.truth.Truth.assertThat
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.EdtRule
import com.intellij.testFramework.ProjectRule
import com.intellij.testFramework.RunsInEdt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.sync.Mutex
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.mockito.kotlin.mock

@RunsInEdt
class MarketingSignUpDialogTest {

  private val composeTestRule = createStudioComposeTestRule()
  private val projectRule = ProjectRule()

  @get:Rule
  val ruleChain: RuleChain =
    RuleChain.outerRule(EdtRule())
      .around(projectRule)
      .around(composeTestRule)
      .around(FlagRule(StudioFlags.ENABLE_COMBINED_LOGIN_COMPOSE_UI, true))
      .around(FlagRule(StudioFlags.USE_1P_LOGIN_UI, true))

  private lateinit var scope: CoroutineScope
  private lateinit var dialog: MarketingSignUpDialog

  @Before
  fun setup() {
    scope = projectRule.disposable.createCoroutineScope()
    dialog = MarketingSignUpDialog(mock())
    Disposer.register(projectRule.disposable, dialog.disposable)
  }

  @Test
  fun `clicking on finish closes the dialog`() {
    composeTestRule.setContent { dialog.MarketingSignUpPage {} }
    composeTestRule.onNodeWithText("Finish").performClick()
    assertThat(dialog.isShowing).isFalse()
  }

  @Test
  fun `marketing sign up page executes onclick`() {
    val lock = Mutex(true)
    composeTestRule.setContent { dialog.MarketingSignUpPage { lock.unlock() } }
    composeTestRule.onNodeWithText("Finish").performClick()
    assertThat(lock.isLocked).isFalse()
  }
}
