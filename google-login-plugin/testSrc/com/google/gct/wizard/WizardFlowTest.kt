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
package com.google.gct.wizard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import com.android.tools.adtui.compose.utils.StudioComposeTestRule
import com.android.tools.adtui.compose.utils.StudioComposeTestRule.Companion.createStudioComposeTestRule
import com.google.common.truth.Truth.assertThat
import com.intellij.testFramework.EdtRule
import com.intellij.testFramework.RunsInEdt
import org.junit.Rule
import org.junit.Test

@RunsInEdt
class WizardFlowTest {
  @get:Rule val edtRule = EdtRule()
  @get:Rule val composeTestRule = createStudioComposeTestRule()

  /** Check navigation flow and see if correct actions are shown. */
  @Test
  fun `basic flow, no state change on the fly`() {
    val page1 =
      createPage("Page 1") { stateContext ->
        object : WizardPageControl() {
          override fun shouldShow(): Boolean = true

          override fun canCancel() = true

          override fun canGoBack() = true

          override fun canProceed() = true
        }
      }

    val page2 =
      createPage("Page 2") { stateContext ->
        object : WizardPageControl() {
          override fun shouldShow(): Boolean = true

          override fun canCancel() = true

          override fun canGoBack() = true

          override fun canProceed() = true
        }
      }

    val page3 =
      createPage("Page 3") { stateContext ->
        object : WizardPageControl() {
          override fun shouldShow(): Boolean = true

          override fun canCancel() = false

          override fun canGoBack() = false

          override fun canProceed() = true
        }
      }
    val controller = FakeController(listOf(page1, page2, page3))

    // 1. check current page: page1
    assertThat(controller.currentPage).isEqualTo(page1)
    assertThat(controller.hasPreviousPage()).isFalse()
    assertThat(controller.hasNextPage()).isTrue()
    composeTestRule.setContent { controller.CurrentComposablePage() }

    composeTestRule.checkActionButtons("Cancel", enabled = true, exists = true)
    composeTestRule.checkActionButtons("Previous", enabled = false, exists = true)
    composeTestRule.checkActionButtons("Next", enabled = true, exists = true)
    composeTestRule.checkActionButtons("Finish", enabled = null, exists = false)

    // 2. check current page: page2
    controller.goNext()
    assertThat(controller.currentPage).isEqualTo(page2)
    composeTestRule.setContent { controller.CurrentComposablePage() }

    composeTestRule.checkActionButtons("Cancel", enabled = true, exists = true)
    composeTestRule.checkActionButtons("Previous", enabled = true, exists = true)
    composeTestRule.checkActionButtons("Next", enabled = true, exists = true)
    composeTestRule.checkActionButtons("Finish", enabled = null, exists = false)

    // 3. check current page: page3
    controller.goNext()
    assertThat(controller.currentPage).isEqualTo(page3)
    composeTestRule.setContent { controller.CurrentComposablePage() }

    composeTestRule.checkActionButtons("Cancel", enabled = false, exists = true)
    composeTestRule.checkActionButtons("Previous", enabled = false, exists = true)
    composeTestRule.checkActionButtons("Next", enabled = null, exists = false)
    composeTestRule.checkActionButtons("Finish", enabled = true, exists = true)
  }

  /** Check navigation flow and see if correct actions are shown based on the state change. */
  @Test
  fun `basic flow, state change on the fly, action button availability gets changed`() {
    class PageState : WizardStateElement {
      override fun WizardState.handleFinished() = Unit

      var canCancel by mutableStateOf<Boolean>(false)
      var canProceed by mutableStateOf<Boolean>(false)
    }

    val page =
      createPage("State Dependent Page") { stateContext ->
        object : WizardPageControl() {
          override fun shouldShow(): Boolean = true

          override fun canCancel() = pageState.canCancel

          override fun canProceed() = pageState.canProceed

          val pageState: PageState
            get() = stateContext.getOrCreateState { PageState() }
        }
      }

    val stateProvider = WizardState()
    val controller = FakeController(listOf(page), stateProvider)

    // 1. check current page: State Dependent Page
    assertThat(controller.currentPage).isEqualTo(page)
    assertThat(controller.hasPreviousPage()).isFalse()
    assertThat(controller.hasNextPage()).isFalse()
    composeTestRule.setContent { controller.CurrentComposablePage() }

    composeTestRule.checkActionButtons("Cancel", enabled = false, exists = true)
    composeTestRule.checkActionButtons("Previous", enabled = false, exists = true)
    composeTestRule.checkActionButtons("Next", enabled = null, exists = false)
    composeTestRule.checkActionButtons("Finish", enabled = false, exists = true)

    // 2. change state and check again
    stateProvider.getOrCreateState { PageState() }.canCancel = true
    stateProvider.getOrCreateState { PageState() }.canProceed = true

    composeTestRule.checkActionButtons("Cancel", enabled = true, exists = true)
    composeTestRule.checkActionButtons("Previous", enabled = false, exists = true)
    composeTestRule.checkActionButtons("Next", enabled = null, exists = false)
    composeTestRule.checkActionButtons("Finish", enabled = true, exists = true)
  }

  /** Check navigation flow and see if correct actions are shown based on the state change. */
  @Test
  fun `basic flow, show next or finish action button based on the page visibility`() {
    class Page1State : WizardStateElement {
      override fun WizardState.handleFinished() = Unit

      var canShown by mutableStateOf<Boolean>(true)
    }

    class Page2State : WizardStateElement {
      override fun WizardState.handleFinished() = Unit

      var canShown by mutableStateOf<Boolean>(true)
    }

    val page1 =
      createPage("Page1") { stateContext ->
        object : WizardPageControl() {
          override fun shouldShow(): Boolean = pageState.canShown

          val pageState: Page1State
            get() = stateContext.getOrCreateState { Page1State() }
        }
      }

    val page2 =
      createPage("Page2") { stateContext ->
        object : WizardPageControl() {
          override fun shouldShow(): Boolean = pageState.canShown

          val pageState: Page2State
            get() = stateContext.getOrCreateState { Page2State() }
        }
      }

    val stateProvider = WizardState()
    val controller = FakeController(listOf(page1, page2), stateProvider)

    // 1. check current page: page1
    assertThat(controller.currentPage).isEqualTo(page1)
    assertThat(controller.hasPreviousPage()).isFalse()
    assertThat(controller.hasNextPage()).isTrue()
    composeTestRule.setContent { controller.CurrentComposablePage() }

    composeTestRule.checkActionButtons("Cancel", enabled = true, exists = true)
    composeTestRule.checkActionButtons("Previous", enabled = false, exists = true)
    composeTestRule.checkActionButtons("Next", enabled = true, exists = true)
    composeTestRule.checkActionButtons("Finish", enabled = null, exists = false)

    // 2. change state and check again
    stateProvider.getOrCreateState { Page2State() }.canShown = false

    composeTestRule.checkActionButtons("Cancel", enabled = true, exists = true)
    composeTestRule.checkActionButtons("Previous", enabled = false, exists = true)
    composeTestRule.checkActionButtons("Next", enabled = null, exists = false)
    composeTestRule.checkActionButtons("Finish", enabled = true, exists = true)
  }

  private fun StudioComposeTestRule.checkActionButtons(
    text: String,
    enabled: Boolean?, // set null if not applicable.
    exists: Boolean,
  ) {
    if (enabled == true) onNode(hasText(text)).assertIsEnabled()
    else if (enabled == false) onNode(hasText(text)).assertIsNotEnabled()

    if (exists) onNode(hasText(text)).assertExists() else onNode(hasText(text)).assertDoesNotExist()
  }
}
