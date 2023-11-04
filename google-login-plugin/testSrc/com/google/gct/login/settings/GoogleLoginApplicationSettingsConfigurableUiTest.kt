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

import com.android.flags.junit.FlagRule
import com.android.testutils.ImageDiffUtil
import com.android.testutils.MockitoKt.mock
import com.android.testutils.MockitoKt.whenever
import com.android.testutils.TestUtils
import com.android.testutils.waitForCondition
import com.android.tools.idea.flags.StudioFlags
import com.google.common.truth.Truth.assertThat
import com.google.gct.login.CredentialedUser
import com.google.gct.login.GoogleLogin
import com.google.gct.login.LoginFeature
import com.google.gct.login.LoginStateRule
import com.google.gct.login.LoginStatus
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.replaceService
import com.intellij.ui.components.JBList
import com.intellij.util.application
import icons.GoogleLoginIcons
import java.awt.Color
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.image.BufferedImage
import java.util.concurrent.TimeUnit
import javax.swing.DefaultListModel
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class GoogleLoginApplicationSettingsConfigurableUiTest {
  private val disposableRule = DisposableRule()
  private val loginStateRule = LoginStateRule()

  @get:Rule
  val chain =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, true))
      .around(disposableRule)
      .around(ApplicationRule())
      .around(loginStateRule)!!

  private val TEST_DATA_ROOT =
    TestUtils.resolveWorkspacePath("tools/studio/google/cloud/tools/google-login-plugin/testData")

  @Test
  fun testUserModel() {
    val user1: CredentialedUser = mock()
    val user2: CredentialedUser = mock()
    val fakeService: GoogleLogin = mock()
    whenever(fakeService.allUsers).thenReturn(mapOf("user1" to user1, "user2" to user2))
    application.replaceService(GoogleLogin::class.java, fakeService, disposableRule.disposable)
    val list =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .createUserListPanel()
    val model = ((list as JBList<*>).model as DefaultListModel)
    synchronized(model) { assertThat(model.elements().toList()).containsExactly(user1, user2) }

    val user3: CredentialedUser = mock()
    whenever(fakeService.allUsers).thenReturn(mapOf("user1" to user1, "user3" to user3))
    loginStateRule.state.value = LoginStatus.LoggedIn("user3")

    waitForCondition(10, TimeUnit.SECONDS) { model.elements().toList().contains(user3) }
    assertThat(model.elements().toList()).containsExactly(user1, user3)
  }

  @Test
  fun testFeatureModel() {
    val ep = application.extensionArea.getExtensionPoint(LoginFeature.EP_NAME)
    val feature1: LoginFeature = mock()
    val feature2: LoginFeature = mock()
    ep.registerExtension(feature1, disposableRule.disposable)
    ep.registerExtension(feature2, disposableRule.disposable)
    val list =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .createFeatureListPanel()
    assertThat(((list as JBList<*>).model as DefaultListModel).elements().toList())
      .containsExactly(feature1, feature2)
  }

  @Test
  fun testUserIcons() {
    val userImage = BufferedImage(220, 220, BufferedImage.TYPE_INT_ARGB)
    (userImage.graphics as Graphics2D).run {
      paint = GradientPaint(0f, 0f, Color.RED, 220f, 220f, Color.BLUE)
      fillRect(0, 0, 220, 220)
    }
    val configurable =
      GoogleLoginApplicationSettingsConfigurableUi().also {
        Disposer.register(disposableRule.disposable, it)
      }
    val icon = configurable.getOrCreateAvatar(userImage, mock())
    val image = BufferedImage(icon.iconWidth, icon.iconHeight, BufferedImage.TYPE_INT_ARGB)
    icon.paintIcon(mock(), image.createGraphics(), 0, 0)
    ImageDiffUtil.assertImageSimilar(TEST_DATA_ROOT.resolve("user.png"), image, 0.1)

    val icon2 = configurable.getOrCreateAvatar(userImage, mock())
    assertThat(icon2).isSameAs(icon)

    assertThat(configurable.getOrCreateAvatar(null, mock()))
      .isSameAs(GoogleLoginIcons.LOGGED_OUT_USER_AVATAR)
  }
}
