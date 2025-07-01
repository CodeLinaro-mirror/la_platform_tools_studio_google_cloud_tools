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

import androidx.compose.ui.awt.ComposeWindow
import com.android.tools.adtui.compose.standaloneSingleWindowApplication
import javax.swing.JComponent
import javax.swing.SwingUtilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import org.jetbrains.jewel.intui.standalone.theme.IntUiTheme
import org.mockito.kotlin.mock

class StateForPage1() : WizardStateElement {
  override val handleFinishedTask = HandleFinishedTask(description = "work 1") { delay(3000) }
}

class StateForPage2() : WizardStateElement {
  override val handleFinishedTask = HandleFinishedTask(description = "work 2") { delay(3000) }
}

class StateForPage3() : WizardStateElement {
  override val handleFinishedTask = HandleFinishedTask(description = "work 3") { delay(5000) }
}

class StateForPage4() : WizardStateElement {
  override val handleFinishedTask = HandleFinishedTask(description = "work 4") { delay(5000) }
}

class StateForPage5() : WizardStateElement

private val wizardState =
  WizardState().apply {
    getOrCreateState { StateForPage1() }
    getOrCreateState { StateForPage2() }
    getOrCreateState { StateForPage3() }
    getOrCreateState { StateForPage4() }
    getOrCreateState { StateForPage5() }
  }

private val page1 =
  createPage("Page 1") { stateContext ->
    object : WizardPageControl() {
      override suspend fun shouldShow(): Boolean {
        delay(5000)
        return true
      }

      override fun canCancel() = true

      override fun canGoBack() = true

      override fun canProceed() = true
    }
  }

private val page2 =
  createPage("Page 2") { stateContext ->
    object : WizardPageControl() {
      override suspend fun shouldShow(): Boolean {
        delay(5000)
        return true
      }

      override fun canCancel() = true

      override fun canGoBack() = true

      override fun canProceed() = true
    }
  }

private var retryCnt = 3

private val page3 =
  createPage("Page 3") { stateContext ->
    object : WizardPageControl() {
      override suspend fun shouldShow(): Boolean {
        delay(2000)

        if (retryCnt > 0) {
          retryCnt--
          throw RetryableException("Unknown error, will pass after 2 retries :)")
        }

        return true
      }

      override fun canCancel() = true

      override fun canGoBack() = true

      override fun canProceed() = true
    }
  }

private val page4 =
  createPage("Page 4", isCommitPoint = true) { stateContext ->
    object : WizardPageControl() {
      override suspend fun shouldShow(): Boolean {
        return true
      }

      override fun canCancel() = true

      override fun canGoBack() = true

      override fun canProceed() = true
    }
  }

private val page5 =
  createPage("Page 5") { stateContext ->
    object : WizardPageControl() {
      override suspend fun shouldShow(): Boolean {
        return true
      }

      override fun canCancel() = true

      override fun canGoBack() = true

      override fun canProceed() = true
    }
  }

/** Test the page navigation flow: page1 → page2 → page3 -> page4 -> page5. */
fun main() {
  var parentProvider: (() -> ComposeWindow)? = null
  val scope = CoroutineScope(Dispatchers.Unconfined)

  try {
    val controller =
      object :
        WizardDialogController(listOf(page1, page2, page3, page4, page5), wizardState, scope) {
        override val component: JComponent
          get() = mock<JComponent>()

        override fun close() = dispose()

        override fun cancel() = dispose()

        private fun dispose() {
          SwingUtilities.invokeLater { parentProvider?.invoke()?.dispose() }
        }
      }

    standaloneSingleWindowApplication(title = "Test Basic Navigations") {
      IntUiTheme {
        parentProvider = { window }
        controller.CurrentComposablePage()
      }
    }
  } finally {
    scope.cancel()
  }
}
