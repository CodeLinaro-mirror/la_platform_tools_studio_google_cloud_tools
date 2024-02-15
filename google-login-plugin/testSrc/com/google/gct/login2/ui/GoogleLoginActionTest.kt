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
package com.google.gct.login2.ui

import com.android.flags.junit.FlagRule
import com.android.testutils.ImageDiffUtil
import com.android.testutils.MockitoKt.mock
import com.android.testutils.MockitoKt.whenever
import com.android.testutils.TestUtils
import com.android.tools.adtui.swing.popup.JBPopupRule
import com.android.tools.idea.flags.StudioFlags
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.GoogleLoginService
import com.google.gct.login2.LoginUsersRule
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.EdtRule
import com.intellij.testFramework.RunsInEdt
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.replaceService
import icons.GoogleLoginIcons
import java.awt.Color
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.image.BufferedImage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

@RunsInEdt
class GoogleLoginActionTest {
  private val disposableRule = DisposableRule()
  private val popupRule = JBPopupRule()
  private val loginUsersRule = LoginUsersRule()

  @get:Rule
  val chain: RuleChain =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, true))
      .around(disposableRule)
      .around(ApplicationRule())
      .around(popupRule)
      .around(loginUsersRule)

  @Test
  fun testPopup() {
    val action = GoogleLoginAction()
    // note the popup won't actually get shown, but for our purposes that's fine.
    action.actionPerformed(TestActionEvent.createTestEvent())
    val popup = popupRule.fakePopupFactory.getPopup<JBPopup>(0)
    assertThat(popup.content).isInstanceOf(GoogleLoginUsersPanel::class.java)
  }

  @Test
  fun testPresentation() {
    val action = GoogleLoginAction()
    val testEvent = TestActionEvent.createTestEvent()
    action.update(testEvent)
    assertThat(testEvent.presentation.text).isEqualTo("Sign in to Google...")
    assertThat(testEvent.presentation.icon).isSameAs(GoogleLoginIcons.LOGGED_OUT_USER_AVATAR)

    loginUsersRule.setActiveUser("test")

    action.update(testEvent)
    assertThat(testEvent.presentation.text).isEqualTo("test")
    assertThat(testEvent.presentation.icon)
      .isSameAs(GoogleLoginIcons.LOGGED_IN_FALLBACK_USER_AVATAR)

    val userImage = BufferedImage(220, 220, BufferedImage.TYPE_INT_ARGB)
    (userImage.graphics as Graphics2D).run {
      paint = GradientPaint(0f, 0f, Color.RED, 220f, 220f, Color.BLUE)
      fillRect(0, 0, 220, 220)
    }
    loginUsersRule.setActiveUser("test2", picture = userImage)
    action.update(testEvent)
    assertThat(testEvent.presentation.text).isEqualTo("test2")

    val actualIcon = testEvent.presentation.icon
    val actualIconImage =
      BufferedImage(actualIcon.iconWidth, actualIcon.iconHeight, BufferedImage.TYPE_INT_ARGB)
    actualIcon.paintIcon(null, actualIconImage.graphics, 0, 0)
    val testDataRoot =
      TestUtils.resolveWorkspacePath("tools/studio/google/cloud/tools/google-login-plugin/testData")
    ImageDiffUtil.assertImageSimilar(
      testDataRoot.resolve("GoogleLoginActionTest_testPresentation.png"),
      actualIconImage,
      1.0,
      0,
    )
  }
}

@RunsInEdt
class GoogleLoginActionWithUninitializedServiceTest {
  private val disposableRule = DisposableRule()

  @get:Rule
  val ruleChain =
    RuleChain.outerRule(EdtRule())
      .around(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, true))
      .around(disposableRule)
      .around(ApplicationRule())

  @Test
  fun testPresentation() {
    val service: GoogleLoginService = mock()
    whenever(service.isInitialized).thenReturn(false)
    whenever(service.activeUserFlow).thenReturn(MutableStateFlow(null))
    ApplicationManager.getApplication()
      .replaceService(GoogleLoginService::class.java, service, disposableRule.disposable)
    val action = GoogleLoginAction()
    val testEvent = TestActionEvent.createTestEvent()
    action.update(testEvent)
    assertThat(testEvent.presentation.text).isEqualTo("Initializing...")
    assertThat(testEvent.presentation.icon).isSameAs(GoogleLoginIcons.LOGGED_OUT_USER_AVATAR)
  }
}
