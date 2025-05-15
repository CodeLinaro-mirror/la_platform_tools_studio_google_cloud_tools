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
package com.google.gct.login2

import com.android.tools.idea.testing.disposable
import com.google.common.truth.Truth.assertThat
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.ProjectRule
import javax.swing.JLabel
import org.junit.Rule
import org.junit.Test

class LoginFeatureTest {

  @get:Rule val projectRule = ProjectRule()

  @Test
  fun testExtensionFinder() {
    val feature1 = FakeLoginFeature("test_feature_1", setOf(OAuthScope.Email))
    class MyFakeFeature : FakeLoginFeature("test_feature_2", setOf(OAuthScope.Profile))
    class MyFakeFeature2 : FakeLoginFeature("test_feature_3", setOf(OAuthScope.Aida))

    val mf1 = MyFakeFeature()
    val mf2 = MyFakeFeature2()
    ExtensionTestUtil.maskExtensions(
      LoginFeature.EP_NAME,
      listOf(feature1, mf1, mf2, UserInfoEnforcedFeature()),
      projectRule.disposable,
      false,
    )

    val f1: MyFakeFeature = LoginFeature.feature()
    assertThat(f1).isSameAs(mf1)
    val f2: MyFakeFeature2 = LoginFeature.feature()
    assertThat(f2).isSameAs(mf2)
  }

  @Test
  fun testHelpTooltip() {
    var isLoggedIn = false
    val feature =
      object : FakeLoginFeature("test_feature_1", setOf(OAuthScope.Email, OAuthScope.Profile)) {
        override fun isLoggedIn() = isLoggedIn
      }
    val tipPanel = feature.createHelpTooltip().createTipPanel()

    val (header, desc) = tipPanel.components.filterIsInstance<JLabel>()
    assertThat(header.text).contains("<b>Requested scopes<b>")
    assertThat(desc.text)
      .contains(
        "Title for test_feature_1 will request the provided authorization scopes from your Google Account.\n" +
          "<ul>" +
          "<li>${OAuthScope.Email.description}</li>" +
          "<li>${OAuthScope.Profile.description}</li>" +
          "</ul>"
      )

    isLoggedIn = true

    val tipPanel2 = feature.createHelpTooltip().createTipPanel()
    val (header2, desc2) = tipPanel2.components.filterIsInstance<JLabel>()
    assertThat(header2.text).contains("<b>Requested scopes<b>")
    assertThat(desc2.text)
      .contains(
        "Title for test_feature_1 has requested the provided authorization scopes from your Google Account.\n" +
          "<ul>" +
          "<li>${OAuthScope.Email.description}</li>" +
          "<li>${OAuthScope.Profile.description}</li>" +
          "</ul>"
      )
  }

  @Test
  fun test1pScopeNotShownToUser() {
    val feature =
      object :
        FakeLoginFeature("test_feature_1", setOf(OAuthScope.Email, OAuthScope.Notifications)) {
        override fun isLoggedIn() = false
      }
    val tipPanel = feature.createHelpTooltip().createTipPanel()

    val (header, desc) = tipPanel.components.filterIsInstance<JLabel>()
    assertThat(header.text).contains("<b>Requested scopes<b>")
    assertThat(desc.text)
      .contains(
        "Title for test_feature_1 will request the provided authorization scopes from your Google Account.\n" +
          "<ul>" +
          "<li>${OAuthScope.Email.description}</li>" +
          "</ul>"
      )
  }
}
