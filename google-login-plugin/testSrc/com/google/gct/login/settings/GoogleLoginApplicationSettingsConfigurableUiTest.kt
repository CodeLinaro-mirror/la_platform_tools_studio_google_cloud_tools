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
package com.google.gct.login.settings

import com.android.testutils.MockitoKt.mock
import com.android.testutils.MockitoKt.whenever
import com.google.common.truth.Truth.assertThat
import com.google.gct.login.CredentialedUser
import com.google.gct.login.GoogleLogin
import com.google.gct.login.LoginFeature
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.replaceService
import com.intellij.ui.components.JBList
import com.intellij.util.application
import javax.swing.DefaultListModel
import org.junit.Rule
import org.junit.Test

class GoogleLoginApplicationSettingsConfigurableUiTest {
  @get:Rule val applicationRule = ApplicationRule()

  @get:Rule val disposableRule = DisposableRule()

  @Test
  fun testUserModel() {
    val user1: CredentialedUser = mock()
    val user2: CredentialedUser = mock()
    val fakeService: GoogleLogin = mock()
    whenever(fakeService.allUsers).thenReturn(mapOf("user1" to user1, "user2" to user2))
    application.replaceService(GoogleLogin::class.java, fakeService, disposableRule.disposable)
    val list = GoogleLoginApplicationSettingsConfigurableUi().createUserListPanel()
    assertThat(((list as JBList<*>).model as DefaultListModel).elements().toList())
      .containsExactly(user1, user2)
  }

  @Test
  fun testFeatureModel() {
    val ep = application.extensionArea.getExtensionPoint(LoginFeature.EP_NAME)
    val feature1: LoginFeature = mock()
    val feature2: LoginFeature = mock()
    ep.registerExtension(feature1, disposableRule.disposable)
    ep.registerExtension(feature2, disposableRule.disposable)
    val list = GoogleLoginApplicationSettingsConfigurableUi().createFeatureListPanel()
    assertThat(((list as JBList<*>).model as DefaultListModel).elements().toList())
      .containsExactly(feature1, feature2)
  }
}
