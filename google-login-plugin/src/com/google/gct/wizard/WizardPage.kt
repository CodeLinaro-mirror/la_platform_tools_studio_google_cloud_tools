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

import androidx.compose.runtime.Composable

/**
 * Represents a single page within a wizard flow. This abstract class provides the structure for a
 * wizard page, including its key, description, composable content, and control logic. Concrete
 * implementations of this class define the specific UI and behavior of each page.
 */
abstract class WizardPage {
  /**
   * A human-readable description of the wizard page.
   *
   * This string should provide a brief, user-friendly overview of the page's purpose or content. It
   * is typically used for debugging or testing purposes.
   */
  abstract val description: String

  /**
   * The composable content to be displayed for this wizard page.
   *
   * This property provides a composable function that defines the UI for the wizard page. It *must*
   * be a `@Composable` function. This function will receive the current `WizardStateProvider` as a
   * parameter, allowing the UI to react to state changes.
   */
  abstract val composableContent: @Composable WizardState.() -> Unit

  /**
   * The composable content to be displayed in the bottom left for this page.
   *
   * This property provides a composable function that defines the UI for bottom left panel inline
   * with the navigation buttons.
   */
  open val navigationLeftPanel: @Composable WizardState.() -> Unit
    get() = {}

  /**
   * The control logic associated with this wizard page.
   *
   * This property provides a function that creates a [WizardPageControl] instance. This control
   * manages the behavior of the wizard page, including visibility and navigation actions (cancel,
   * back, proceed) based on the state context.
   */
  abstract val controlProvider: (WizardState) -> WizardPageControl

  /**
   * Provides a key (or set of keys) representing the state that future page navigation depends on.
   * The `LaunchedEffect` in the controller will monitor this key. When the key changes, the
   * controller will re-evaluate the 'Next'/'Finish' button state.
   *
   * @return A single value, Pair, Triple, or any object whose equality change signals a need to
   *   update navigation. Default is `Unit`, meaning no updates are triggered from this page.
   */
  open val WizardState.navigationStateDependency: Any?
    get() = Unit

  /**
   * If `true`, proceeding past this page will clear the navigation history, preventing the user
   * from returning to any previous steps. This marks the page as a "point of no return" in the
   * wizard flow.
   */
  open val isCommitPoint: Boolean
    get() = false // Default to false, as most pages are not commit points
}

/**
 * An abstract base class for wizard page controls.
 *
 * This control manages the visibility and navigation actions (cancel, back, proceed) for the page.
 * Implementations of this interface determine how these properties are calculated, often based on
 * the current state of the wizard.
 */
abstract class WizardPageControl() {
  open suspend fun shouldShow(): Boolean = true

  open fun canCancel() = true

  fun cancelAction(): WizardNavigationAction = WizardNavigationAction.Cancel(enabled = canCancel())

  open fun canGoBack() = true

  fun backAction(): WizardNavigationAction = WizardNavigationAction.Back(enabled = canGoBack())

  open fun canProceed() = true

  open fun onProceed(): WizardDialogController.() -> Boolean = { true }

  fun proceedAction(): WizardNavigationAction =
    WizardNavigationAction.Proceed(enabled = canProceed(), onProceedProvider = onProceed())
}
