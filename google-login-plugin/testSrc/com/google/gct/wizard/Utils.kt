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
import javax.swing.JComponent
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.jewel.ui.component.Text
import org.mockito.Mockito.mock

fun createPage(
  name: String,
  navigationStateDependencyProvider: () -> Any? = {},
  isCommitPoint: Boolean = false,
  controlProvider: (WizardState) -> WizardPageControl,
): WizardPage {
  return object : WizardPage() {
    override val description: String = name
    override val composableContent: @Composable WizardState.() -> Unit = { Text(description) }
    override val controlProvider: (WizardState) -> WizardPageControl = controlProvider
    override val WizardState.navigationStateDependency: Any?
      get() = navigationStateDependencyProvider()

    override val isCommitPoint: Boolean = isCommitPoint
  }
}

fun createPage(name: String, shouldShow: Boolean): WizardPage {
  return object : WizardPage() {
    override val description: String = name
    override val composableContent: @Composable WizardState.() -> Unit = { Text(description) }
    override val controlProvider: (WizardState) -> WizardPageControl = { stateProvider ->
      object : WizardPageControl() {
        override suspend fun shouldShow(): Boolean {
          return shouldShow
        }
      }
    }
  }
}

class FakeController(pages: List<WizardPage>, state: WizardState, scope: CoroutineScope) :
  WizardDialogController(pages, state, scope) {
  override val component: JComponent
    get() = mock(JComponent::class.java)

  override fun close() = Unit

  override fun cancel() = Unit
}
