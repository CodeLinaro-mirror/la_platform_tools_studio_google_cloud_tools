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
package com.google.gct.login2.ui.onboarding.compose

import androidx.compose.runtime.mutableStateListOf
import com.android.tools.idea.flags.StudioFlags
import com.google.gct.login2.GoogleLoginBundle
import com.google.gct.login2.LoginFeature
import com.google.gct.login2.PreferredUser
import com.google.gct.login2.ui.onboarding.allowedFeaturesList
import com.google.gct.wizard.StructuredFlowWizard
import com.google.gct.wizard.WizardState
import com.google.gct.wizard.WizardStateElement
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.util.ui.JBUI

internal fun showGoogleSignInWizard() {
  if (StudioFlags.ENABLE_COMBINED_LOGIN_COMPOSE_UI.get())
    GoogleSignInWizard().createDialog().showAndGet()
  else com.google.gct.login2.ui.onboarding.GoogleSignInWizard().show()
}

class GoogleSignInWizard {
  class SignInState : WizardStateElement {
    var requiredIntegrations =
      mutableStateListOf<LoginFeature>().apply {
        addAll(
          allowedFeaturesList
            .mapNotNull { LoginFeature.getExtensionByKey(it) }
            .filter { it.onboardingWizardEntry != null }
        )
      }

    var signedInUser: PreferredUser = PreferredUser.None
    var loginType: GoogleLoginPluginEvent.LoginType = GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE

    override fun WizardState.handleFinished() = Unit
  }

  fun createDialog(): StructuredFlowWizard {
    val allPages =
      listOf(SignInStepPage()) +
        allowedFeaturesList
          .mapNotNull { LoginFeature.getExtensionByKey(it)?.onboardingWizardEntry?.getPages() }
          .flatten()

    return StructuredFlowWizard(
      project = null,
      title = GoogleLoginBundle.message("google.sign.in.wizard.title"),
      wizardState = WizardState(),
      wizardPages = allPages,
      minimumSize = SIGN_IN_DIALOG_MIN_SIZE,
    )
  }
}

internal val SIGN_IN_DIALOG_MIN_SIZE
  get() = JBUI.size(750, 550)
