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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.google.gct.login2.GoogleLoginService
import com.google.gct.login2.LoginFeature
import com.google.gct.login2.LoginLogoutCompletedCallback
import com.google.gct.login2.PreferredUser
import com.google.gct.login2.ui.onboarding.allowedFeaturesList
import com.google.gct.login2.ui.onboarding.compose.GoogleSignInWizard.SignInState
import com.google.gct.wizard.WizardDialogController
import com.google.gct.wizard.WizardPage
import com.google.gct.wizard.WizardPageControl
import com.google.gct.wizard.WizardState
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import javax.swing.JComponent
import kotlinx.coroutines.runBlocking
import org.jetbrains.jewel.ui.component.Text

private val combinedSignedInPageTitle = buildAnnotatedString {
  withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) { append("Sign in") }
  append(" Choose cloud service")
}

internal class SignInStepPage : WizardPage() {
  override val description: String = "Features/Services Sign in page"

  override val composableContent: @Composable WizardState.() -> Unit = {
    CloudServicesChooserStep()
  }

  override val controlProvider: (WizardState) -> WizardPageControl = { stateProvider ->
    object : WizardPageControl() {
      override fun onProceed(): WizardDialogController.() -> Boolean {
        return { logIn(stateProvider, component) }
      }
    }
  }

  private fun logIn(stateContext: WizardState, parentComponent: JComponent): Boolean {
    val signInState = stateContext.getOrCreateState { SignInState() }
    val requiredIntegrations = signInState.requiredIntegrations

    return runBlocking {
      val features = requiredIntegrations.toSet()
      signInState.signedInUser =
        GoogleLoginService.instance.logIn(
          features = features,
          loginType = GoogleLoginPluginEvent.LoginType.COMBINED_LOGIN,
          preferredUser = PreferredUser.None,
          loginCompletedCallback =
            features
              .map { it.onLoginCompleted }
              .fold(LoginLogoutCompletedCallback.EMPTY) { acc, callback -> acc + callback },
          parentComponent = parentComponent,
        )

      signInState.signedInUser != PreferredUser.None
    }
  }
}

@Composable
internal fun WizardState.CloudServicesChooserStep() {
  val requiredIntegrations = getOrCreateState { SignInState() }.requiredIntegrations

  InnerWizardContentPage(combinedSignedInPageTitle) {
    Column(Modifier.padding(vertical = 16.dp, horizontal = 32.dp)) {
      Text(
        "Please choose the services and features you'd like to enable when you sign into Android Studio with your Google account."
      )
      Spacer(modifier = Modifier.height(8.dp))

      Column(modifier = Modifier.padding(start = 16.dp, end = 32.dp)) {
        allowedFeaturesList
          .mapNotNull { LoginFeature.getExtensionByKey(it) }
          .forEach { feature ->
            val onboardingWizardEntry = feature.onboardingWizardEntry ?: return@forEach

            CheckboxWithComment(
              annotatedString = onboardingWizardEntry.annotatedTitle,
              iconKey = onboardingWizardEntry.composeIconKey,
              comment = onboardingWizardEntry.description,
              checked = requiredIntegrations.contains(feature),
            ) {
              if (it) requiredIntegrations.add(feature) else requiredIntegrations.remove(feature)
            }

            Spacer(modifier = Modifier.height(16.dp))
          }
      }
    }
  }
}
