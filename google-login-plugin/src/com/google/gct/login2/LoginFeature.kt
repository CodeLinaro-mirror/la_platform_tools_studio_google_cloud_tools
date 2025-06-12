/*
 * Copyright (C) 2023 The Android Open Source Project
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

import androidx.compose.ui.text.AnnotatedString
import com.google.api.client.auth.oauth2.Credential
import com.google.gct.login2.common.LoginCallbackHandler
import com.google.gct.wizard.WizardPage
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.ide.HelpTooltip
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.extensions.ExtensionPointName
import javax.swing.Icon
import javax.swing.JComponent
import kotlin.collections.single
import org.jetbrains.jewel.ui.icon.IconKey

/**
 * Extension representing a feature that requires google login with certain [oAuthScopes]. The
 * feature will show up on the login settings page, where it can be individually enabled.
 */
interface LoginFeature {
  companion object {
    val EP_NAME = ExtensionPointName<LoginFeature>("com.google.gct.login.googleLoginFeature")

    fun getExtensionByKey(key: String): LoginFeature? {
      val extensions = EP_NAME.extensionList.filter { it.isAvailable && (it.key == key) }
      return when (extensions.size) {
        1 -> extensions.single()
        0 -> null
        else -> throw RuntimeException("Duplicated extension ($key) registered.")
      }
    }

    inline fun <reified T : LoginFeature> feature(): T =
      EP_NAME.findExtension(T::class.java)
        ?: throw RuntimeException(
          "Couldn't find ${T::class}. Is your extension registered properly?"
        )
  }

  val key: String
  val title: String
  val description: String
  val infoUrl: String?
  val infoUrlDisplayText: String?
  val settingsAction: AnAction?
  val oAuthScopes: Collection<OAuthScope>
  val onboardingWizardEntry: OnboardingWizardEntry?
  val onLoginCompleted: LoginCompletedCallback?
    get() = null

  val isAvailable: Boolean
    get() = true

  val activeUserSwitchRequired: Boolean
    get() = true

  val isInternal: Boolean
    get() = false

  val showInIntegrations: Boolean
    get() = isAvailable && !isInternal

  val handler: LoginCallbackHandler?
    get() = null

  fun credential(): Credential? = GoogleLoginService.instance.getCredential(this)

  fun credential(userEmail: String): Credential? =
    GoogleLoginService.instance.getCredential(this, userEmail)

  fun oAuthToken(): String? = GoogleLoginService.instance.fetchOAuth2Token(this)

  /** Checks if the active user is logged in to this feature. */
  fun isLoggedIn() = GoogleLoginService.instance.isLoggedIn(this)

  /** Checks if the given user is logged in to this feature. */
  fun isLoggedIn(email: String) = GoogleLoginService.instance.isLoggedIn(email, this)

  fun logInBlocking(
    preferredUser: PreferredUser = PreferredUser.ActiveUser,
    switchUserIfApplicable: Boolean = activeUserSwitchRequired,
    parentComponent: JComponent? = null,
    loginCompletedCallback: LoginCompletedCallback? = null,
  ) =
    GoogleLoginService.instance.logInBlocking(
      features = setOf(this),
      loginType = GoogleLoginPluginEvent.LoginType.FEATURE_LOGIN,
      preferredUser = preferredUser,
      switchActiveUserIfApplicable = switchUserIfApplicable,
      parentComponent = parentComponent,
      loginCompletedCallback = loginCompletedCallback,
    )

  suspend fun logIn(
    preferredUser: PreferredUser = PreferredUser.ActiveUser,
    switchUserIfApplicable: Boolean = activeUserSwitchRequired,
    parentComponent: JComponent? = null,
    loginCompletedCallback: LoginCompletedCallback? = null,
  ) =
    GoogleLoginService.instance.logIn(
      features = setOf(this),
      loginType = GoogleLoginPluginEvent.LoginType.FEATURE_LOGIN,
      preferredUser = preferredUser,
      switchActiveUserIfApplicable = switchUserIfApplicable,
      parentComponent = parentComponent,
      loginCompletedCallback = loginCompletedCallback,
    )

  /** Wizard entry provided for onboarding users via the [GoogleSignInWizard]. */
  interface OnboardingWizardEntry {
    val icon: Icon
    val composeIconKey: IconKey
    val title: String
    val annotatedTitle: AnnotatedString
    val description: String

    fun getPages(): List<WizardPage> = emptyList()
  }
}

class UserInfoEnforcedFeature : LoginFeature {
  override val key = KEY

  override val title = "User Info"

  override val description: String
    get() = "This is for getting user info (email)."

  override val infoUrl: String?
    get() = null

  override val infoUrlDisplayText: String?
    get() = null

  override val settingsAction: AnAction?
    get() = null

  override val oAuthScopes: Collection<OAuthScope>
    get() = setOf(OAuthScope.Email, OAuthScope.Profile)

  override val onboardingWizardEntry: LoginFeature.OnboardingWizardEntry
    get() = throw IllegalStateException("Shouldn't reach this since it's an internal feature.")

  override val isInternal = true

  companion object {
    internal const val KEY = "User Info"
  }
}

// TODO(b/414421374): Add URL for helptooltip when available.
fun LoginFeature.createHelpTooltip(): HelpTooltip =
  HelpTooltip()
    .setTitle("<b>Requested scopes<b>")
    .setDescription(
      """
      $title ${if (isLoggedIn()) { "has requested" } else { "will request" }} the provided authorization scopes from your Google Account.
      ${oAuthScopes.filter { !it.is1P }.joinToString("</li><li>", "<ul><li>", "</li></ul>") { it.description }}
    """
        .trimIndent()
    )
