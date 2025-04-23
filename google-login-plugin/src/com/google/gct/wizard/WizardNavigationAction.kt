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
import com.android.tools.adtui.compose.catchAndShowErrors
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.styling.ButtonStyle
import org.jetbrains.jewel.ui.theme.outlinedButtonStyle

/**
 * Represents a navigation action within a wizard dialog.
 *
 * This sealed class defines the available navigation actions (Cancel, Back, Proceed) within a
 * wizard dialog. Each action includes:
 * - **Navigation type:** An enum representing the type of navigation (Cancel, Back, Proceed).
 * - **Enabled state:** Indicates whether the action is currently enabled or disabled.
 * - **Action function:** A lambda function that performs the corresponding navigation action (e.g.,
 *   `cancel()`, `goBack()`, `goNext()`).
 *
 * This class provides a structured way to define and manage navigation actions within the wizard
 * dialog, allowing for flexible control over their availability and behavior.
 */
sealed class WizardNavigationAction(
  val enabled: Boolean,
  val action: (WizardDialogController.() -> Unit),
  val text: String? = null, // Fall back to default if not specified.
) {
  class Cancel(enabled: Boolean = true) : WizardNavigationAction(enabled, { cancel() }) {
    companion object {
      val disabled = Cancel(enabled = false)
    }
  }

  class Back(enabled: Boolean = true) : WizardNavigationAction(enabled, { goPrevious() }) {
    companion object {
      val disabled = Back(enabled = false)
    }
  }

  /**
   * Represents the "Proceed" navigation action.
   * - If `onProceedProvider` returns `true`, navigates to the next page.
   * - If `onProceedProvider` returns `false`, remains on the current page.
   */
  class Proceed(
    enabled: Boolean = true,
    onProceedProvider: WizardDialogController.() -> Boolean = { true },
  ) : WizardNavigationAction(enabled, { if (onProceedProvider()) goNext() }) {
    companion object {
      val disabled = Proceed(enabled = false)
    }
  }

  /**
   * Returns the display text for this navigation action.
   *
   * If a custom [text] is provided, that value is returned. Otherwise, a default text is used based
   * on the [navigation] type. For the "Proceed" action, the text dynamically changes to "Finish" if
   * there are no more pages to proceed to.
   */
  fun WizardDialogController.displayText(): String {
    return text
      ?: when (this@WizardNavigationAction) {
        is Back -> "Previous"
        is Cancel -> "Cancel"
        is Proceed -> if (hasNextPage()) "Next" else "Finish"
      }
  }

  internal fun WizardDialogController.invoke() {
    catchAndShowErrors<StructuredFlowWizard>(parent = component) { action.invoke(this) }
  }
}

@Composable
internal fun WizardActionButton(
  action: WizardNavigationAction,
  wizardContext: WizardDialogController,
  style: ButtonStyle = JewelTheme.outlinedButtonStyle,
) {
  OutlinedButton(
    onClick = { with(action) { wizardContext.invoke() } },
    enabled = action.enabled,
    style = style,
  ) {
    Text(with(action) { wizardContext.displayText() })
  }
}
