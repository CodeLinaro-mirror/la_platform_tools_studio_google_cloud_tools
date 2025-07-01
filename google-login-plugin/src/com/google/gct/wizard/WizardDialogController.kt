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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.intellij.openapi.diagnostic.Logger
import javax.swing.JComponent
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.Orientation
import org.jetbrains.jewel.ui.component.Divider
import org.jetbrains.jewel.ui.theme.defaultButtonStyle

private val log
  get() = Logger.getInstance(WizardDialogController::class.java)

/**
 * Base class for managing the flow and state of a wizard dialog.
 *
 * This class provides a core framework for implementing multi-step wizard dialogs. It handles:
 *
 * **1. Navigation:**
 * - Manages the navigation flow between wizard pages using a stack.
 * - Supports `goNext()`, `goBack()`, and `finish()` operations.
 * - Determines the next/previous page based on navigation rules and page states.
 *
 * **2. State Management:**
 * - Controls the visibility and state of each wizard page.
 * - Provides a `stateProvider` to manage page states and handle state changes.
 * - Enables dynamic updates to page states based on user interactions.
 *
 * **3. Page Rendering:**
 * - Defines the `CurrentComposablePage()` composable function to render the currently active wizard
 *   page.
 *
 * **Key Features:**
 * - **Page Registry:** Stores a list of all wizard pages, defining the wizard's structure.
 * - **Navigation Stack:** Tracks the order of visited pages, enabling back navigation.
 * - **Flexible State Management:** Allows for custom state management logic within each page.
 * - **Navigation Handling:** Provides a `navigationHandler` to control navigation actions (cancel,
 *   back, proceed) and their states.
 *
 * @param pageRegistry A list of [WizardPage]s that define the steps of the wizard. The order of the
 *   pages in the list determines the default navigation order.
 */
abstract class WizardDialogController(
  private val pageRegistry: List<WizardPage>,
  private val state: WizardState,
  private val scope: CoroutineScope,
) {
  // This is to handle navigation actions (cancel, back, proceed) and their states.
  private val navigationHandler: WizardNavigationHandler = WizardNavigationHandler()

  // This tracks the order in which pages have been visited, enabling back navigation.
  private val visitedPages = mutableStateListOf<WizardPage>()

  val currentPage: WizardPage?
    get() = visitedPages.lastOrNull()

  // State to track if we are busy calculating the next page.
  var navigationState by mutableStateOf<NavigationState>(NavigationState.Ready)
    private set

  private var navigationJob: Job? = null

  init {
    advanceToNextVisiblePage(startIndex = 0)
  }

  /** Renders the currently active wizard page. */
  @Composable
  fun CurrentComposablePage() {
    val targetPage = currentPage
    Column {
      Box(Modifier.weight(1f)) {
        with(navigationHandler) { targetPage?.updateNavigation() }

        when (val navigationState = this@WizardDialogController.navigationState) {
          is NavigationState.InProgress -> {
            // Draw loading...
            InProgress(navigationState.message)
          }
          is NavigationState.Error -> {
            // Draw error message and retry button
            Error(errorMessage = navigationState.message ?: "Unknown error", onRetry = { goNext() })
          }
          is NavigationState.Ready -> {
            // For temporary null target page case, we show nothing.
            targetPage ?: return

            // Only the Ready state truly depends on the targetPage.
            // This effect will re-launch whenever the dependency keys
            // (i.e. keys that future navigation depends on for the current page)
            // change, automatically updating the proceed button's state.
            LaunchedEffect(with(targetPage) { state.navigationStateDependency }) {
              navigationHandler.updateProceedButtonState()
            }

            with(targetPage) {
              // Draw main page content
              state.composableContent()
            }
          }
        }
      }

      Divider(Orientation.Horizontal)

      Row(
        Modifier.padding(vertical = 8.dp, horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Draw bottom left panel (only when ready)
        if (navigationState is NavigationState.Ready && targetPage != null) {
          with(targetPage) { state.navigationLeftPanel() }
        }

        navigationHandler.NavigationActions()
      }
    }
  }

  /** The component of the current dialog. */
  abstract val component: JComponent

  /** Closes the wizard dialog. */
  abstract fun close()

  /** Cancels the wizard dialog and potentially discards any unsaved changes. */
  abstract fun cancel()

  /** Navigates back to the previous step in the wizard or abort navigation in progress. */
  fun goPrevious() {
    when (navigationState) {
      is NavigationState.Error,
      is NavigationState.InProgress -> {
        navigationJob?.cancel()
        navigationJob = null
        navigationState = NavigationState.Ready
      }
      is NavigationState.Ready -> {
        visitedPages.removeLast()
        navigationHandler.updateProceedButtonState()
      }
    }
  }

  private fun advanceToNextVisiblePage(startIndex: Int) {
    val fromPage = currentPage

    // Capture the job so it can be cancelled.
    navigationJob =
      scope.launch {
        navigationState = NavigationState.InProgress()
        try {
          val nextPage = findNextVisiblePage(startIndex)

          if (nextPage != null) {
            handlePageNavigation(fromPage, nextPage)
          } else {
            handleFinalTasks()
            close()
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: RetryableException) {
          navigationState = NavigationState.Error(e.message, e.cause)
        } catch (e: FinishWizardException) {
          navigationState = NavigationState.Error(e.message, e.cause)
        } catch (throwable: Throwable) {
          navigationState = NavigationState.Error("Unknown error", throwable)
          log.warn("Finding next page", throwable)
        } finally {
          navigationJob = null
        }
      }
  }

  private fun handlePageNavigation(fromPage: WizardPage?, nextPage: WizardPage) {
    //  Handle the commit point logic. If the page we are leaving is marked
    //  as a point of no return, we wipe the entire navigation history.
    //  This effectively "commits" the user's progress and prevents them
    //  from navigating back to any preceding pages.
    if (fromPage?.isCommitPoint == true) {
      visitedPages.clear()
    }

    visitedPages.add(nextPage)
    navigationHandler.updateProceedButtonState()
    navigationState = NavigationState.Ready
  }

  /**
   * Handles final tasks concurrently, with on-the-fly progress update.
   *
   * @throws FinishWizardException containing a map of all failures if one or more tasks do not
   *   complete successfully.
   */
  private suspend fun handleFinalTasks() {
    val tasks = state.getAllCurrentStateElements().mapNotNull { it.handleFinishedTask }

    if (tasks.isEmpty()) {
      navigationState = NavigationState.Ready
      return
    }

    val remainingTasks = tasks.toMutableList()
    val failures = mutableMapOf<HandleFinishedTask, Throwable>()

    supervisorScope {
      val resultsChannel = Channel<Pair<HandleFinishedTask, Result<Unit>>>()

      // Launch all tasks concurrently.
      // Each task will send its result to the channel upon completion.
      tasks.forEach { task ->
        launch {
          val result = runCatching { with(task) { state.action() } }
          resultsChannel.send(task to result)
        }
      }

      // Process results as they arrive from the channel.
      // This loop runs once for each task.
      repeat(tasks.size) {
        // Show on-the-fly progress update.
        val message = "Configuring ${remainingTasks.joinToString(", ") { it.description }}..."
        navigationState = NavigationState.InProgress(message)

        val (task, result) = resultsChannel.receive()

        // Record failure if the result was an exception.
        result.exceptionOrNull()?.let { exception -> failures[task] = exception }

        remainingTasks.remove(task)
      }
    }

    if (failures.isNotEmpty()) {
      throw FinishWizardException(failures.mapKeys { (task, _) -> task.description })
    }
  }

  private suspend fun findNextVisiblePage(startIndex: Int): WizardPage? {
    for (i in startIndex until pageRegistry.size) {
      val page = pageRegistry[i]
      if (page.controlProvider(state).shouldShow()) {
        return page
      }
    }
    return null
  }

  /** Navigates to the next step in the wizard or finish. */
  fun goNext() {
    val page = currentPage ?: return advanceToNextVisiblePage(startIndex = 0)
    advanceToNextVisiblePage(indexOf(page) + 1)
  }

  /**
   * Checks if a previous page is available.
   *
   * This allows for standard back navigation in a `Ready` state, or for canceling an
   * action/dismissing an error in `InProgress` or `Error` states.
   */
  fun hasPreviousPage(): Boolean {
    return when (navigationState) {
      is NavigationState.Error,
      is NavigationState.InProgress -> {
        currentPage != null
      }
      is NavigationState.Ready -> {
        visitedPages.size > 1
      }
    }
  }

  /**
   * Checks if there are any further steps available in the wizard.
   *
   * @return `true` if there are more steps, `false` otherwise.
   */
  fun hasNextPage(): Boolean {
    return navigationHandler.hasNextPage
  }

  private fun indexOf(page: WizardPage): Int {
    return pageRegistry.indexOf(page)
  }

  /**
   * Handles navigation actions within the wizard dialog.
   *
   * This inner class provides methods for:
   * - **Defining navigation actions:**
   *     - Sets the available actions (cancel, back, proceed) and their enabled/disabled states.
   * - **Rendering navigation actions:**
   *     - Provides a `NavigationActions` composable function to render UI elements for the
   *       available navigation actions.
   *
   * This class is used by wizard pages to control navigation flow and provide visual feedback to
   * the user about available actions.
   */
  inner class WizardNavigationHandler {
    private var onCancel by mutableStateOf<WizardNavigationAction>(WizardNavigationAction.Cancel())
    private var onBack by
      mutableStateOf<WizardNavigationAction>(WizardNavigationAction.Back.disabled)
    private var onProceed by
      mutableStateOf<WizardNavigationAction>(WizardNavigationAction.Proceed.disabled)

    // State for the "Proceed" button's text ('Next' vs 'Finish').
    // Defaults to true, assuming there's a next page until calculated otherwise.
    var hasNextPage by mutableStateOf(true)
      private set

    fun WizardPage.updateNavigation() {
      val control = controlProvider(state)

      updateNavigation(
        onCancel = control.cancelAction(),
        onBack = control.backAction(),
        onProceed = control.proceedAction(),
      )
    }

    private fun updateNavigation(
      onCancel: WizardNavigationAction,
      onBack: WizardNavigationAction,
      onProceed: WizardNavigationAction,
    ) {
      this.onCancel = onCancel
      this.onBack = if (!hasPreviousPage()) WizardNavigationAction.Back.disabled else onBack
      this.onProceed =
        when (navigationState) {
          is NavigationState.Error,
          is NavigationState.InProgress -> WizardNavigationAction.Proceed.disabled
          is NavigationState.Ready -> onProceed
        }
    }

    /** Asynchronously determines if a next page exists and updates the state. */
    fun updateProceedButtonState() {
      scope.launch {
        val page = currentPage

        if (page == null) {
          hasNextPage = false
          return@launch
        }

        try {
          val next = findNextVisiblePage(indexOf(page) + 1)
          hasNextPage = next != null
        } catch (e: CancellationException) {
          throw e
        } catch (throwable: Throwable) {
          log.warn("Finding next page", throwable)
        }
      }
    }

    @Composable
    fun NavigationActions() {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Spacer(Modifier.weight(1f))
        WizardActionButton(onCancel, this@WizardDialogController)
        WizardActionButton(onBack, this@WizardDialogController)
        WizardActionButton(onProceed, this@WizardDialogController, JewelTheme.defaultButtonStyle)
      }
    }
  }
}

/**
 * An exception representing a transient failure where the failed operation can be retried.
 *
 * This is typically used for issues like a temporary network hiccup or a service that is
 * momentarily busy.
 *
 * @param message The user-facing error message.
 * @param cause The optional, underlying throwable that caused this retryable failure.
 */
class RetryableException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Exception thrown when one or more wizard configuration changes fail during the final application
 * step.
 *
 * This exception encapsulates a map of failures, where each key represents the description of the
 * configuration element that failed, and the value is the [Throwable] that caused the failure.
 */
class FinishWizardException(failures: Map<String, Throwable>) :
  Exception(
    "One or more applying changes didn't go through.\n" +
      failures
        .map { (description, failure) -> description + ": " + failure.message }
        .joinToString("\n")
  )
