/*
 * Copyright (C) 2024 The Android Open Source Project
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
package com.google.gct.login2.ui.onboarding

import com.android.tools.idea.observable.BindingsManager
import com.android.tools.idea.observable.ui.IconProperty
import com.android.tools.idea.observable.ui.TextProperty
import com.android.tools.idea.wizard.model.ModelWizard
import com.android.tools.idea.wizard.model.ModelWizardDialog
import com.android.tools.idea.wizard.ui.SimpleStudioWizardLayout
import com.android.tools.idea.wizard.ui.StudioWizardDialogBuilder
import com.google.gct.login2.GoogleLoginBundle.Companion.message
import com.intellij.openapi.observable.util.whenDisposed
import com.intellij.openapi.ui.OnePixelDivider
import com.intellij.openapi.util.SystemInfo
import com.intellij.ui.RelativeFont
import com.intellij.ui.border.CustomLineBorder
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Font
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
import javax.swing.UIManager
import javax.swing.border.CompoundBorder
import org.jetbrains.annotations.TestOnly

/**
 * Prioritized allowed features
 *
 * Please update this feature key list if your feature should be included in [GoogleSignInWizard].
 */
internal val allowedFeaturesList =
  mutableListOf("Gemini", "GiAS", "Backup and Sync", "Firebase", "Android Vitals")

class GoogleSignInWizard {
  private val wizard: ModelWizard
  private val modelWizardDialog: ModelWizardDialog
  private val bindings: BindingsManager = BindingsManager()

  init {
    wizard = setupWizard()
    modelWizardDialog =
      createModelWizardDialog(wizard).apply {
        @Suppress("UnstableApiUsage") disposable.whenDisposed { bindings.releaseAll() }
      }
  }

  fun show() {
    modelWizardDialog.show()
  }

  @TestOnly fun getComponent() = modelWizardDialog

  private fun setupWizard(): ModelWizard {
    return ModelWizard.Builder()
      .apply {
        val cloudServicesModel = GoogleSignInModel()
        addStep(CloudServicesChooserStep(cloudServicesModel))
      }
      .build()
  }

  private fun createModelWizardDialog(modelWizard: ModelWizard): ModelWizardDialog {
    return StudioWizardDialogBuilder(modelWizard, message("google.sign.in.wizard.title"))
      .build(CustomLayout())
  }

  private inner class CustomLayout : ModelWizardDialog.CustomLayout by SimpleStudioWizardLayout() {
    override fun decorate(titleHeader: ModelWizard.TitleHeader, innerPanel: JPanel): JPanel {
      val titleLabel: JLabel =
        JLabel().apply { font = RelativeFont.HUGE.derive(font.deriveFont(Font.BOLD)) }
      val subTitleLabel: JLabel = JLabel().apply { font = RelativeFont.HUGE.derive(font) }

      bindings.apply {
        bind(TextProperty(titleLabel), titleHeader.title().transform { it.splitByKey().first })
        bind(TextProperty(subTitleLabel), titleHeader.title().transform { it.splitByKey().second })
        bind(IconProperty(subTitleLabel), titleHeader.stepIcon())
      }

      val titleComponent =
        JPanel().apply {
          layout = BoxLayout(this, BoxLayout.X_AXIS)

          val color =
            UIManager.getColor("DialogWrapper.southPanelDivider") ?: OnePixelDivider.BACKGROUND
          val line =
            if (SystemInfo.isMac) {
              CustomLineBorder(color, 1, 0, 1, 0)
            } else {
              CustomLineBorder(color, 0, 0, 1, 0)
            }
          border = CompoundBorder(line, JBUI.Borders.empty(12, 15))

          add(titleLabel)
          add(Box.createHorizontalStrut(10))
          add(subTitleLabel)
        }

      val contentComponent =
        JBScrollPane(
            JPanel(BorderLayout()).apply {
              border = JBUI.Borders.empty(15, 25)
              add(innerPanel)
            }
          )
          .apply {
            horizontalScrollBarPolicy = HORIZONTAL_SCROLLBAR_NEVER
            border = JBUI.Borders.empty()
          }

      return JPanel(BorderLayout()).apply {
        add(titleComponent, BorderLayout.NORTH)
        add(contentComponent, BorderLayout.CENTER)
      }
    }
  }

  enum class Key(val string: String) {
    SIGN_IN("Sign In"),
    CONFIGURE("Configure"),
  }

  private fun String.splitByKey(): Pair<String, String> {
    for (key in Key.entries) {
      if (startsWith(key.string)) {
        return key.string to removePrefix(key.string).trim()
      }
    }

    error("$this doesn't start with a valid key defined in ${Key.entries.toTypedArray()}")
  }
}
