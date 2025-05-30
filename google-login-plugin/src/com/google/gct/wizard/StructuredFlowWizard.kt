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

import androidx.compose.runtime.CompositionLocalProvider
import com.android.tools.adtui.compose.LocalProject
import com.android.tools.adtui.compose.StudioComposePanel
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.asContextElement
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.util.ui.JBUI
import java.awt.Dimension
import javax.swing.Action
import javax.swing.JComponent
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.jetbrains.jewel.foundation.ExperimentalJewelApi
import org.jetbrains.jewel.foundation.enableNewSwingCompositing

/**
 * A wizard dialog that presents a structured flow of pages to the user.
 *
 * This class provides a framework for creating multi-step wizards using Jetpack Compose within a
 * Swing dialog. It manages the navigation between wizard pages and provides a controller for
 * interacting with the wizard.
 *
 * @param project The project associated with the wizard, or null if there is no associated project.
 * @param title The title of the wizard dialog.
 * @param wizardPages A list of [WizardPage] objects representing the steps in the wizard.
 * @param minimumSize The minimum size of the wizard dialog. Defaults to [DEFAULT_MIN_SIZE].
 * @param preferredSize The preferred size of the wizard dialog. Defaults to
 *   [DEFAULT_PREFERRED_SIZE].
 */
class StructuredFlowWizard(
  val project: Project?,
  title: String,
  val wizardState: WizardState,
  val wizardPages: List<WizardPage>,
  private val minimumSize: Dimension = DEFAULT_MIN_SIZE,
  private val preferredSize: Dimension = DEFAULT_PREFERRED_SIZE,
) : DialogWrapper(project) {

  // A CoroutineScope tied to the lifecycle of this wizard dialog.
  private val scope =
    CoroutineScope(
      SupervisorJob() +
        Dispatchers.EDT +
        ModalityState.any().asContextElement() +
        CoroutineName(javaClass.simpleName)
    )

  private val controller: WizardDialogController

  init {
    this.title = title
    init()

    controller =
      object : WizardDialogController(wizardPages, wizardState, scope) {
        override val component: JComponent
          get() = rootPane

        override fun close() {
          close(OK_EXIT_CODE)
        }

        override fun cancel() {
          close(CANCEL_EXIT_CODE)
        }
      }
  }

  override fun createActions(): Array<Action> {
    return arrayOf()
  }

  // Don't include the default border; our banners need to span the entire width
  override fun createContentPaneBorder() = null

  // Don't include the bottom panel; we'll make buttons ourselves
  override fun createSouthPanel(): JComponent? = null

  override fun createCenterPanel(): JComponent {
    @OptIn(ExperimentalJewelApi::class) enableNewSwingCompositing()
    val component = StudioComposePanel {
      CompositionLocalProvider(LocalProject provides project) { controller.CurrentComposablePage() }
    }

    component.preferredSize = preferredSize
    component.minimumSize = minimumSize

    return component
  }

  override fun dispose() {
    super.dispose()
    scope.cancel("The wizard dialog is being disposed.")
  }
}

private val DEFAULT_PREFERRED_SIZE: Dimension = JBUI.size(900, 650)
private val DEFAULT_MIN_SIZE: Dimension = JBUI.size(600, 350)
