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

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.android.tools.adtui.compose.LingeringTooltip
import com.android.tools.idea.flags.StudioFlags
import com.google.gct.login2.GoogleLoginService
import com.google.gct.login2.LoginFeature
import com.google.gct.login2.NotificationsEnforcedFeature
import com.google.gct.login2.OAuthScope
import com.google.gct.login2.PreferredUser
import com.google.gct.login2.UserInfoEnforcedFeature
import com.google.gct.login2.toText
import com.google.gct.login2.ui.onboarding.allowedFeaturesList
import com.google.gct.login2.ui.onboarding.compose.GoogleSignInWizard.SignInState
import com.google.gct.wizard.WizardDialogController
import com.google.gct.wizard.WizardPage
import com.google.gct.wizard.WizardPageControl
import com.google.gct.wizard.WizardState
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import javax.swing.JComponent
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.icons.AllIconsKeys

@Composable
internal fun CombinedSignedInPageTitle() =
  PageHeaderText(
    title =
      buildAnnotatedString {
        withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) { append("Sign in ") }
        append(" Choose cloud service")
      }
  )

internal class SignInStepPage : WizardPage() {
  override val description: String = "Features/Services Sign in page"

  override val composableContent: @Composable WizardState.() -> Unit = {
    CloudServicesChooserStep()
  }

  override val navigationLeftPanel: @Composable (WizardState.() -> Unit) = {
    if (StudioFlags.USE_1P_LOGIN_UI.get()) {
      CloudServicesNavigationLeftPanel()
    }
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

    val features = requiredIntegrations.toSet()
    signInState.signedInUser =
      GoogleLoginService.instance.logInBlocking(
        features = features,
        loginType = GoogleLoginPluginEvent.LoginType.COMBINED_LOGIN,
        preferredUser = PreferredUser.None,
        loginCompletedCallback = { user, loginType ->
          for (feature in features) {
            feature.onLoginCompleted?.onCompleted(user, loginType)
          }
        },
        parentComponent = parentComponent,
      )

    return signInState.signedInUser != PreferredUser.None
  }

  override val WizardState.navigationStateDependency: Any?
    get() {
      val signInState = getOrCreateState { SignInState() }
      return signInState.requiredIntegrations.toList()
    }

  /**
   * This page acts as a commit point because it logs the user into their selected features after a
   * successful consent flow. This action is final.
   */
  override val isCommitPoint = true
}

@Composable
internal fun WizardState.CloudServicesChooserStep() {
  val requiredIntegrations = getOrCreateState { SignInState() }.requiredIntegrations

  InnerWizardContentPage(header = { CombinedSignedInPageTitle() }) {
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

@Composable
internal fun scopeText(features: Set<OAuthScope>) = "${features.toText() } will be requested."

@Composable
internal fun WizardState.CloudServicesNavigationLeftPanel() {
  val requiredIntegrations =
    (getOrCreateState { SignInState() }.requiredIntegrations +
        listOfNotNull(
          LoginFeature.getExtensionByKey(UserInfoEnforcedFeature.KEY),
          LoginFeature.getExtensionByKey(NotificationsEnforcedFeature.KEY),
        ))
      .flatMap { it.oAuthScopes }
      .filter { !it.is1P }
      .toSet()

  Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(
      scopeText(requiredIntegrations),
      Modifier.padding(end = 8.dp),
      color = JewelTheme.globalColors.text.info,
    )
    @OptIn(ExperimentalFoundationApi::class)
    LingeringTooltip(
      {
        Column(Modifier.widthIn(max = 300.dp).padding(start = 4.dp, end = 4.dp, bottom = 8.dp)) {
          Text("Requested scopes")
          Spacer(Modifier.height(8.dp))
          TooltipText(
            "Android Studio will request the following authorization scopes from your Google account."
          )
          Spacer(Modifier.height(4.dp))
          requiredIntegrations.forEach { integration ->
            Row {
              Spacer(Modifier.width(4.dp))
              TooltipText("\u2022")
              Spacer(Modifier.width(4.dp))
              TooltipText(integration.description)
            }
          }
        }
      },
      lingerMillis = 100,
    ) {
      Icon(AllIconsKeys.General.ContextHelp, null)
    }
  }
}

@Composable
private fun TooltipText(text: String) =
  Text(
    text,
    color = JewelTheme.globalColors.text.info,
    fontWeight = JewelTheme.defaultTextStyle.fontWeight,
  )
