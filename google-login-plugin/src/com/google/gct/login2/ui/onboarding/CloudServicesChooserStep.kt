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

import com.android.tools.idea.wizard.model.ModelWizard
import com.android.tools.idea.wizard.model.ModelWizardStep
import com.google.gct.login2.GoogleLoginService
import com.google.gct.login2.LoginFeature
import com.google.gct.login2.LoginLogoutCompletedCallback
import com.google.gct.login2.PreferredUser
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.JBColor
import com.intellij.ui.dsl.builder.Panel
import com.intellij.ui.dsl.builder.RightGap
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.builder.selected
import com.intellij.util.ui.JBUI
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.JComponent
import kotlinx.coroutines.runBlocking

class CloudServicesChooserStep(model: GoogleSignInModel) :
  ModelWizardStep<GoogleSignInModel>(model, "Sign In Choose cloud services") {

  private val dialogPanel: DialogPanel = panel { featureListPanel() }

  override fun getComponent(): JComponent = dialogPanel

  override fun onProceeding() {
    dialogPanel.apply()

    val loggedInUser = runBlocking {
      GoogleLoginService.instance.logIn(
        features = model.requiredIntegrations,
        loginType = GoogleLoginPluginEvent.LoginType.COMBINED_LOGIN,
        preferredUser = PreferredUser.None,
        loginCompletedCallback =
          model.requiredIntegrations
            .map { it.onLoginCompleted }
            .fold(LoginLogoutCompletedCallback.EMPTY) { acc, callback -> acc + callback },
        parentComponent = dialogPanel,
      )
    }

    if (loggedInUser == PreferredUser.None) {
      throw ModelWizard.ActionCancellationException("Log-in failed or aborted.", null)
    }
  }

  private fun Panel.featureListPanel() {
    row {
      text(
        "Please choose the services and features you'd like to enable when you sign into Android Studio with your Google account."
      )
    }

    buttonsGroup(indent = true) {
      allowedFeaturesList
        .mapNotNull { LoginFeature.getExtensionByKey(it) }
        .forEach { feature ->
          val onboardingWizardEntry = feature.onboardingWizardEntry ?: return@forEach

          // All are required by default.
          model.requiredIntegrations.add(feature)

          row {
            val checkBox =
              checkBox("")
                .bindSelected(
                  { model.requiredIntegrations.contains(feature) },
                  { isSelected ->
                    if (isSelected) {
                      model.requiredIntegrations.add(feature)
                    } else {
                      model.requiredIntegrations.remove(feature)
                    }
                  },
                )
                .gap(RightGap.SMALL)

            val onMouseClicked =
              object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent?) {
                  toggleCheckBox()
                }

                private fun toggleCheckBox() = checkBox.selected(!checkBox.component.isSelected)
              }

            icon(onboardingWizardEntry.icon)
              .applyToComponent { addMouseListener(onMouseClicked) }
              .gap(RightGap.SMALL)
            label("<html>${onboardingWizardEntry.title}</html>").applyToComponent {
              addMouseListener(onMouseClicked)
            }
          }

          indent {
            row {
              val color = String.format("%06X", JBColor.GRAY.rgb and 0xFFFFFF)
              text("<div style='color:#$color'>${onboardingWizardEntry.description}</div><br>")
                .applyToComponent { border = JBUI.Borders.emptyRight(50) }
            }
          }
        }
    }
  }
}
