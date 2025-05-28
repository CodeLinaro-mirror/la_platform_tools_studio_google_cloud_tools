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
package com.google.gct.login2

import com.android.tools.idea.flags.StudioFlags
import com.google.gct.login2.chime.HttpChimeApi
import com.google.gct.login2.ui.onboarding.compose.MarketingSignUpDialog
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.invokeLater

class NotificationsEnforcedFeature : LoginFeature {
  override val key: String = "Notifications"
  override val title: String = "Notifications"
  override val description: String = "This is for signing up users for marketing emails"
  override val infoUrl: String? = null
  override val infoUrlDisplayText: String? = null
  override val settingsAction: AnAction? = null
  override val oAuthScopes: Collection<OAuthScope>
    get() = setOf(OAuthScope.Notifications)

  override val onboardingWizardEntry: LoginFeature.OnboardingWizardEntry?
    get() = throw IllegalStateException("Shouldn't reach this since it's an internal feature.")

  override val isAvailable: Boolean
    get() = StudioFlags.USE_1P_LOGIN_UI.get()

  override val isInternal = true

  override val onLoginCompleted: LoginCompletedCallback?
    get() = LoginCompletedCallback { user, loginType ->
      if (StudioFlags.SHOW_MARKETING_DIALOG.get()) {
        invokeLater(ModalityState.nonModal()) {
          MarketingSignUpDialog(HttpChimeApi { credential() }).show()
        }
      }
    }

  companion object {
    const val KEY = "Notifications"
  }
}
