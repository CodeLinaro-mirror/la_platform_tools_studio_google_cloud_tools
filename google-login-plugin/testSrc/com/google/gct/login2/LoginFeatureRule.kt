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

import com.android.tools.idea.testing.NamedExternalResource
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import org.junit.runner.Description

class LoginFeatureRule : NamedExternalResource() {
  val FEATURE1 =
    FakeLoginFeature(
      "test_feature_1",
      setOf(OAuthScope.CloudPlatform, OAuthScope.Firebase),
      availability = true,
    )
  val FEATURE2 =
    FakeLoginFeature("test_feature_2", setOf(OAuthScope.DriveAppData), availability = true)
  val FEATURE3 =
    FakeLoginFeature(
      "test_feature_3",
      setOf(OAuthScope.PlayDeveloperReporting),
      availability = false,
    )
  val FEATURE4 =
    FakeLoginFeature(
      "test_feature_4",
      setOf(OAuthScope.Firebase),
      availability = true,
      activeUserSwitchRequired = false,
    )
  val ENFORCED = UserInfoEnforcedFeature()

  private lateinit var disposable: Disposable

  override fun before(description: Description) {
    disposable = Disposer.newDisposable()

    ExtensionTestUtil.maskExtensions(
      LoginFeature.EP_NAME,
      listOf(FEATURE1, FEATURE2, ENFORCED),
      disposable,
      false,
    )
  }

  override fun after(description: Description) {
    Disposer.dispose(disposable)
  }
}

open class FakeLoginFeature(
  featureName: String,
  scopes: Set<OAuthScope>,
  availability: Boolean = true,
  activeUserSwitchRequired: Boolean = true,
) : LoginFeature {
  override val key: String = featureName
  override var title: String = "Title for $featureName"
  override var description: String = "This is for testing"
  override var infoUrl: String? = null
  override var infoUrlDisplayText: String? = null
  override var settingsAction: AnAction? = null
  override var oAuthScopes: Collection<OAuthScope> = scopes
  override var onboardingWizardEntry: LoginFeature.OnboardingWizardEntry? = null
  override var isAvailable: Boolean = availability
  override var activeUserSwitchRequired = activeUserSwitchRequired
}
