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
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.android.tools.adtui.compose.utils.StudioComposeTestRule.Companion.createStudioComposeTestRule
import com.google.common.truth.Truth.assertThat
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.common.waitUntil
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class WizardFlowTest {
  @get:Rule val composeTestRule = createStudioComposeTestRule()
  @get:Rule val applicationRule = ApplicationRule()

  private val dispatcher = UnconfinedTestDispatcher()

  /** Check navigation flow and see if correct actions are shown. */
  @Test
  fun `basic flow, no state change on the fly`() =
    runTest(dispatcher) {
      val wizardState = WizardState()
      val page1 =
        createPage("Page 1") { stateContext ->
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean = true

            override fun canCancel() = true

            override fun canGoBack() = true

            override fun canProceed() = true
          }
        }

      val page2 =
        createPage("Page 2") { stateContext ->
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean = true

            override fun canCancel() = true

            override fun canGoBack() = true

            override fun canProceed() = true
          }
        }

      val page3 =
        createPage("Page 3") { stateContext ->
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean = true

            override fun canCancel() = false

            override fun canGoBack() = false

            override fun canProceed() = true
          }
        }
      val controller = FakeController(listOf(page1, page2, page3), wizardState, this)

      // 1. check current page: page1
      waitUntil { controller.currentPage != null }
      assertThat(controller.currentPage).isEqualTo(page1)
      assertThat(controller.hasPreviousPage()).isFalse()
      assertThat(controller.hasNextPage()).isTrue()
      composeTestRule.setContent { controller.CurrentComposablePage() }

      composeTestRule.onNodeWithText("Cancel").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Previous").assertExists().assertIsNotEnabled()
      composeTestRule.onNodeWithText("Next").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Finish").assertDoesNotExist()

      // 2. check current page: page2
      controller.goNext()

      waitUntil { controller.currentPage != page1 }
      assertThat(controller.currentPage).isEqualTo(page2)
      composeTestRule.setContent { controller.CurrentComposablePage() }

      composeTestRule.onNodeWithText("Cancel").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Previous").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Next").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Finish").assertDoesNotExist()

      // 3. check current page: page3
      controller.goNext()

      waitUntil { controller.currentPage != page2 }
      assertThat(controller.currentPage).isEqualTo(page3)
      composeTestRule.setContent { controller.CurrentComposablePage() }

      composeTestRule.onNodeWithText("Cancel").assertExists().assertIsNotEnabled()
      composeTestRule.onNodeWithText("Previous").assertExists().assertIsNotEnabled()
      composeTestRule.onNodeWithText("Next").assertDoesNotExist()
      composeTestRule.onNodeWithText("Finish").assertExists().assertIsEnabled()
    }

  /** Check navigation flow and see if correct actions are shown based on the state change. */
  @Test
  fun `basic flow, state change on the fly, action button availability gets changed`() =
    runTest(dispatcher) {
      class PageState : WizardStateElement {
        var canCancel by mutableStateOf<Boolean>(false)
        var canProceed by mutableStateOf<Boolean>(false)
      }

      val wizardState = WizardState()

      val page =
        createPage("State Dependent Page") { stateContext ->
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean = true

            override fun canCancel() = pageState.canCancel

            override fun canProceed() = pageState.canProceed

            val pageState: PageState
              get() = stateContext.getOrCreateState { PageState() }
          }
        }

      val controller = FakeController(listOf(page), wizardState, this)

      // 1. check current page: State Dependent Page
      waitUntil { controller.currentPage != null }
      assertThat(controller.currentPage).isEqualTo(page)
      assertThat(controller.hasPreviousPage()).isFalse()
      assertThat(controller.hasNextPage()).isFalse()
      composeTestRule.setContent { controller.CurrentComposablePage() }

      composeTestRule.onNodeWithText("Cancel").assertExists().assertIsNotEnabled()
      composeTestRule.onNodeWithText("Previous").assertExists().assertIsNotEnabled()
      composeTestRule.onNodeWithText("Next").assertDoesNotExist()
      composeTestRule.onNodeWithText("Finish").assertExists().assertIsNotEnabled()

      // 2. change state and check again
      wizardState.getOrCreateState { PageState() }.canCancel = true
      wizardState.getOrCreateState { PageState() }.canProceed = true

      composeTestRule.onNodeWithText("Cancel").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Previous").assertExists().assertIsNotEnabled()
      composeTestRule.onNodeWithText("Next").assertDoesNotExist()
      composeTestRule.onNodeWithText("Finish").assertExists().assertIsEnabled()
    }

  /** Check navigation flow and see if correct actions are shown based on the state change. */
  @OptIn(ExperimentalTestApi::class)
  @Test
  fun `basic flow, show next or finish action button based on the page visibility`() =
    runTest(dispatcher) {
      class Page1State : WizardStateElement {
        var canShow by mutableStateOf<Boolean>(true)
      }

      class Page2State : WizardStateElement {
        var canShow by mutableStateOf<Boolean>(true)
      }

      val wizardState = WizardState()

      val page1 =
        createPage(
          "Page1",
          navigationStateDependencyProvider = {
            wizardState.getOrCreateState { Page2State() }.canShow
          },
        ) { stateContext ->
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean = pageState.canShow

            val pageState: Page1State
              get() = stateContext.getOrCreateState { Page1State() }
          }
        }

      val page2 =
        createPage("Page2") { stateContext ->
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean = pageState.canShow

            val pageState: Page2State
              get() = stateContext.getOrCreateState { Page2State() }
          }
        }

      val controller = FakeController(listOf(page1, page2), wizardState, this)

      // 1. check current page: page1
      waitUntil { controller.currentPage != null }
      assertThat(controller.currentPage).isEqualTo(page1)
      assertThat(controller.hasPreviousPage()).isFalse()
      assertThat(controller.hasNextPage()).isTrue()
      composeTestRule.setContent { controller.CurrentComposablePage() }

      composeTestRule.onNodeWithText("Cancel").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Previous").assertExists().assertIsNotEnabled()
      composeTestRule.onNodeWithText("Next").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Finish").assertDoesNotExist()

      // 2. change state and check again
      wizardState.getOrCreateState { Page2State() }.canShow = false

      composeTestRule.onNodeWithText("Cancel").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Previous").assertExists().assertIsNotEnabled()

      composeTestRule.waitUntilDoesNotExist(hasText("Next"))

      composeTestRule.onNodeWithText("Next").assertDoesNotExist()
      composeTestRule.onNodeWithText("Finish").assertExists().assertIsEnabled()
    }

  @Test
  fun `transition to loading state and then ready state on next click`() =
    runTest(dispatcher) {
      // Prepare
      val wizardState = WizardState()

      val page1 =
        createPage("Page1") { stateContext ->
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean = true
          }
        }

      // Create page2 with some delay in its visibility check.
      val page2 =
        createPage("Page2") { stateContext ->
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean {
              delay(2.seconds) // Injected delay
              return true
            }
          }
        }

      val controller = FakeController(listOf(page1, page2), wizardState, this)
      composeTestRule.setContent { controller.CurrentComposablePage() }
      waitUntil { controller.currentPage == page1 }

      // Act
      controller.goNext()

      // Assert: Mid-Transition State
      assertThat(controller.navigationState).isEqualTo(NavigationState.InProgress())

      // The UI should reflect the transition by showing a loading indicator.
      composeTestRule.onNodeWithText("Loading...").assertExists()

      // During the transition, the navigation buttons should be disabled to prevent
      // conflicting actions, as per the logic we added to `updateNavigation`.
      composeTestRule.onNodeWithText("Next").assertIsNotEnabled()
      composeTestRule.onNodeWithText("Previous").assertIsEnabled()

      // Advance time
      advanceTimeBy(2.1.seconds)

      // Assert
      assertThat(controller.navigationState).isEqualTo(NavigationState.Ready)
      assertThat(controller.currentPage).isEqualTo(page2)
      composeTestRule.onNodeWithText("Loading...").assertDoesNotExist()
      composeTestRule.onNodeWithText("Finish").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Previous").assertExists().assertIsEnabled()
    }

  @Test
  fun `goNext when shouldShow throws exception enters ErrorState`() =
    runTest(dispatcher) {
      // Prepare
      val wizardState = WizardState()

      val page1 =
        createPage("Page1") { stateContext ->
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean = true
          }
        }

      // Configure page2's control provider to throw an exception
      val page2 =
        createPage("Page2") {
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean {
              throw RetryableException("Failed to load page configuration")
            }
          }
        }

      val controller = FakeController(listOf(page1, page2), wizardState, this)
      composeTestRule.setContent { controller.CurrentComposablePage() }
      waitUntil { controller.currentPage == page1 }

      // Act
      controller.goNext()

      waitUntil { controller.navigationState != NavigationState.Ready }

      // Assert
      // 1. Check the controller's internal state
      assertThat(controller.navigationState).isInstanceOf(NavigationState.Error::class.java)
      val errorState = controller.navigationState as NavigationState.Error
      assertThat(errorState.message).isEqualTo("Failed to load page configuration")

      // 2. Check the UI for the error message and Retry button
      composeTestRule
        .onNodeWithText("Failed to load page configuration", substring = true)
        .assertExists()
      composeTestRule.onNodeWithText("Retry").assertExists().assertIsEnabled()

      // 3. Check the main navigation buttons at the bottom
      composeTestRule.onNodeWithText("Previous").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Cancel").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Finish").assertDoesNotExist()
      composeTestRule.onNodeWithText("Next").assertIsNotEnabled()
    }

  @Test
  fun `goNext from commit point page clears navigation history`() =
    runTest(dispatcher) {
      // Prepare
      val wizardState = WizardState()

      val page1 =
        createPage("Page1") { stateContext ->
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean = true
          }
        }

      val page2 =
        createPage("Page2", isCommitPoint = true) { stateContext ->
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean = true
          }
        }

      val page3 =
        createPage("Page3") { stateContext ->
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean = true
          }
        }

      val controller = FakeController(listOf(page1, page2, page3), wizardState, this)
      composeTestRule.setContent { controller.CurrentComposablePage() }

      // Act (step 1): Navigate from page1 to page2
      waitUntil { controller.currentPage == page1 }
      controller.goNext()
      waitUntil { controller.currentPage == page2 }

      // On the commit point page, we should be able to go back.
      assertThat(controller.hasPreviousPage()).isTrue()
      composeTestRule.onNodeWithText("Previous").assertExists().assertIsEnabled()

      // Act (step 2): Navigate from page2 to page3. This is the action that should clear the
      // history.
      controller.goNext()
      waitUntil { controller.currentPage == page3 }

      // Assert
      assertThat(controller.hasPreviousPage()).isFalse()
      composeTestRule.onNodeWithText("Previous").assertExists().assertIsNotEnabled()
      composeTestRule.onNodeWithText("Cancel").assertExists().assertIsEnabled()
      composeTestRule.onNodeWithText("Next").assertDoesNotExist()
      composeTestRule.onNodeWithText("Finish").assertExists().assertIsEnabled()
    }

  @Test
  fun `applyChangesOnFinish when all sub-tasks succeed completes without error`() =
    runTest(dispatcher) {
      val workHitLog = MutableStateFlow<List<String>>(emptyList())
      // Prepare
      val wizardState = WizardState()

      class Page1State : WizardStateElement {
        override val handleFinishedTask =
          HandleFinishedTask(description = "task 1") {
            delay(1000)
            workHitLog.update { it + "task 1" }
          }
      }

      val page1 =
        createPage("Page1") { stateContext ->
          object : WizardPageControl() {
            private val page1State = stateContext.getOrCreateState { Page1State() }

            override suspend fun shouldShow(): Boolean = true
          }
        }

      class Page2State : WizardStateElement {
        override val handleFinishedTask =
          HandleFinishedTask(description = "task 2") {
            delay(1000)
            workHitLog.update { it + "task 2" }
          }
      }

      val page2 =
        createPage("Page2") { stateContext ->
          object : WizardPageControl() {
            private val page2State = stateContext.getOrCreateState { Page2State() }

            override suspend fun shouldShow(): Boolean = true
          }
        }

      val controller = FakeController(listOf(page1, page2), wizardState, this)
      composeTestRule.setContent { controller.CurrentComposablePage() }
      waitUntil { controller.currentPage == page1 }

      // Action
      controller.goNext()
      waitUntil { controller.currentPage != page1 }
      assertThat(controller.currentPage).isEqualTo(page2)
      composeTestRule.onNodeWithText("Finish").assertIsEnabled().performClick()

      // Assert
      waitUntil { workHitLog.value.size == 2 }
      assertThat(workHitLog.value).containsExactlyElementsIn(listOf("task 1", "task 2"))
    }

  @Test
  fun `applyChangesOnFinish when one sub-task fails throws FinishOperationException`() =
    runTest(dispatcher) {
      // Prepare
      val workHitLog = MutableStateFlow<List<String>>(emptyList())
      val wizardState = WizardState()

      class Page1State : WizardStateElement {
        override val handleFinishedTask =
          HandleFinishedTask(description = "task 1") {
            delay(1000)
            workHitLog.update { it + "task 1" }
          }
      }

      val page1 =
        createPage("Page1") { stateContext ->
          object : WizardPageControl() {
            private val page1State = stateContext.getOrCreateState { Page1State() }

            override suspend fun shouldShow(): Boolean = true
          }
        }

      class Page2State : WizardStateElement {
        override val handleFinishedTask =
          HandleFinishedTask(description = "task 2") {
            delay(1000)
            workHitLog.update { it + "task 2" }

            throw Exception("Error")
          }
      }

      val page2 =
        createPage("Page2") { stateContext ->
          object : WizardPageControl() {
            private val page2State = stateContext.getOrCreateState { Page2State() }

            override suspend fun shouldShow(): Boolean = true
          }
        }

      val controller = FakeController(listOf(page1, page2), wizardState, this)
      composeTestRule.setContent { controller.CurrentComposablePage() }
      waitUntil { controller.currentPage == page1 }

      // Action
      controller.goNext()
      waitUntil { controller.currentPage != page1 }
      assertThat(controller.currentPage).isEqualTo(page2)

      composeTestRule.onNodeWithText("Finish").assertIsEnabled().performClick()

      // Assert
      waitUntil { workHitLog.value.size == 2 }
      assertThat(workHitLog.value).containsExactlyElementsIn(listOf("task 1", "task 2"))

      waitUntil { controller.navigationState is NavigationState.Error }
      composeTestRule
        .onNodeWithText("One or more applying changes didn't go through", substring = true)
        .assertExists()
      composeTestRule.onNodeWithText("Retry").assertExists().assertIsEnabled()
    }

  @Test
  fun `initial load error`() =
    runTest(dispatcher) {
      // Prepare: A wizard where the very first page will fail to load.
      val wizardState = WizardState()
      val page1 =
        createPage("Page 1") {
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean {
              throw RetryableException("Failed to initialize")
            }
          }
        }
      val controller = FakeController(listOf(page1), wizardState, this)

      // Act
      // Set the content, which triggers the initial page load.
      composeTestRule.setContent { controller.CurrentComposablePage() }

      // Verify
      waitUntil { controller.navigationState is NavigationState.Error }
      assertThat(controller.currentPage).isNull()

      composeTestRule.onNodeWithText("Loading...").assertDoesNotExist()
      composeTestRule.onNodeWithText("Failed to initialize", substring = true).assertExists()
      composeTestRule.onNodeWithText("Retry").assertExists().assertIsEnabled()
    }

  @Test
  fun `can retry on initial load error`() =
    runTest(dispatcher) {
      // Prepare: A page that fails the first time but succeeds on retry.
      var shouldFail = true
      val wizardState = WizardState()
      val page1 =
        createPage("Page 1") {
          object : WizardPageControl() {
            override suspend fun shouldShow(): Boolean {
              if (shouldFail) {
                shouldFail = false // Ensure the next attempt succeeds
                throw RetryableException("Initial failure")
              }
              return true
            }
          }
        }
      val controller = FakeController(listOf(page1), wizardState, this)
      composeTestRule.setContent { controller.CurrentComposablePage() }

      // Initial State: Let the first load fail.
      waitUntil { controller.navigationState is NavigationState.Error }
      composeTestRule.onNodeWithText("Retry").assertExists().performClick()

      // Act
      // Let the retry action complete.
      waitUntil { controller.navigationState is NavigationState.Ready }

      // Verify
      // The wizard has recovered and is now on the first page.
      assertThat(controller.currentPage).isEqualTo(page1)
      composeTestRule.onNodeWithText("Initial failure", substring = true).assertDoesNotExist()
      composeTestRule.onNodeWithText("Finish").assertExists().assertIsEnabled()
    }
}
