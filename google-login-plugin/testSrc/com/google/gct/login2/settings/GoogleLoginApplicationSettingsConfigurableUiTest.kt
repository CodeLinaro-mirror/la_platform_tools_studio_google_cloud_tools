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
package com.google.gct.login2.settings

import com.android.flags.junit.FlagRule
import com.android.testutils.ImageDiffUtil
import com.android.testutils.MockitoKt.mock
import com.android.testutils.TestUtils
import com.android.testutils.waitForCondition
import com.android.tools.adtui.stdui.EmptyStatePanel
import com.android.tools.adtui.swing.findDescendant
import com.android.tools.idea.flags.StudioFlags
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.CredentialedUser
import com.google.gct.login2.LoginFeatureRule
import com.google.gct.login2.LoginUsersRule
import com.google.gct.login2.PreferredUser
import com.intellij.ide.DataManager
import com.intellij.ide.impl.HeadlessDataManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.EdtRule
import com.intellij.testFramework.RunsInEdt
import com.intellij.testFramework.TestActionEvent
import com.intellij.ui.ToolbarDecorator
import com.intellij.ui.components.JBList
import icons.GoogleLoginIcons
import java.awt.Color
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.image.BufferedImage
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.swing.DefaultListModel
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.mockito.Mockito.verify

class GoogleLoginApplicationSettingsConfigurableUiTest {
  private val loginFeatureRule = LoginFeatureRule()
  private val disposableRule = DisposableRule()
  private val loginUsersRule = LoginUsersRule()

  @get:Rule
  val chain =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, true))
      .around(EdtRule())
      .around(ApplicationRule())
      .around(loginFeatureRule)
      .around(loginUsersRule)
      .around(disposableRule)!!

  private val TEST_DATA_ROOT =
    TestUtils.resolveWorkspacePath("tools/studio/google/cloud/tools/google-login-plugin/testData")

  @RunsInEdt
  @Test
  fun testEmptyState() {
    val panel =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .component
        .findDescendant<EmptyStatePanel>()!!

    waitForCondition(1, TimeUnit.SECONDS) { panel.isVisible }
    assertThat(panel.reasonText)
      .isEqualTo(
        "No Google accounts added " +
          "Add a Google account to start using features like Studio Bot, Firebase Direct " +
          "Access, and App Quality Insights with Crashlytics."
      )
  }

  @Test
  fun testUserModel() {
    val user1 = CredentialedUser.createPlaceholder("user1")
    val user2 = CredentialedUser.createPlaceholder("user2")
    val user3 = CredentialedUser.createPlaceholder("user3")

    loginUsersRule.allUsersFlow.value = mapOf(user1.email to user1, user2.email to user2)

    val list =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .createUserListPanel()
        .findDescendant<JBList<CredentialedUser>>()!!
    val model = list.model as DefaultListModel
    assertThat(model.elements().toList()).containsExactly(user1, user2)

    loginUsersRule.allUsersFlow.value = mapOf(user1.email to user1, user3.email to user3)

    waitForCondition(1, TimeUnit.SECONDS) {
      (list.model as DefaultListModel).elements().toList().contains(user3)
    }
    assertThat((list.model as DefaultListModel).elements().toList()).containsExactly(user1, user3)
  }

  @Test
  fun testFeatureModel() {
    val list =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .createFeatureListPanel()
        .findDescendant<JBList<CredentialedUser>>()!!
    assertThat(((list as JBList<*>).model as DefaultListModel).elements().toList())
      .containsExactly(
        // No internal feature (loginFeatureRule.ENFORCED) is shown.
        loginFeatureRule.FEATURE1,
        loginFeatureRule.FEATURE2,
      )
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

  @RunsInEdt
  @Test
  fun testSwitchUser() {
    HeadlessDataManager.fallbackToProductionDataManager(disposableRule.disposable)
    val user1 = CredentialedUser.createPlaceholder("user1")
    val user2 = CredentialedUser.createPlaceholder("user2")
    val user3 = CredentialedUser.createPlaceholder("user3")

    loginUsersRule.allUsersFlow.value =
      mapOf(user1.email to user1, user2.email to user2, user3.email to user3)
    loginUsersRule.activeUserFlow.value = user2

    val list: JBList<CredentialedUser> =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .createUserListPanel()
        .findDescendant<JBList<CredentialedUser>> { true }!!

    // Expected list content: user2, user1, user3
    list.selectedIndex = 1 // select user1
    waitForCondition(1, TimeUnit.SECONDS) { list.selectedValue?.email == "user1" }
    val createEvent = {
      TestActionEvent.createTestEvent(DataManager.getInstance().getDataContext(list))
    }

    // Verify that the action is enabled if the inactive user is selected
    createEvent().also { event ->
      event.presentation.isEnabled = false
      SwitchUserAction.update(event)
      assertThat(event.presentation.isEnabled).isTrue()
    }

    // Verify that the action is disabled if the active user is selected
    list.selectedIndex = 0 // select user2
    createEvent().also { event ->
      SwitchUserAction.update(event)
      assertThat(event.presentation.isEnabled).isFalse()
    }

    // Check that the action switches the active user
    list.selectedIndex = 1 // select user1
    createEvent().also { event ->
      SwitchUserAction.actionPerformed(event)
      verify(loginUsersRule.loginService).setActiveUser("user1")
    }
  }

  @RunsInEdt
  @Test
  fun testLogin() {
    HeadlessDataManager.fallbackToProductionDataManager(disposableRule.disposable)
    val panel =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .createUserListPanel()
    val addButton = ToolbarDecorator.findAddButton(panel)!!
    addButton.actionPerformed(
      TestActionEvent.createTestEvent(DataManager.getInstance().getDataContext(panel))
    )
    verify(loginUsersRule.loginService).logInAsync(emptySet(), PreferredUser.None, null)
  }

  @RunsInEdt
  @Test
  fun testLogout() {
    HeadlessDataManager.fallbackToProductionDataManager(disposableRule.disposable)
    val list: JBList<CredentialedUser> =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .createUserListPanel()
        .findDescendant<JBList<CredentialedUser>>()!!

    val createEvent = {
      TestActionEvent.createTestEvent(DataManager.getInstance().getDataContext(list))
    }

    // Verify that the action is disabled if there are no users logged in
    createEvent().also { event ->
      event.presentation.isEnabled = true
      LogoutAction.update(event)
      assertThat(event.presentation.isEnabled).isFalse()
    }

    val countDownLatch = CountDownLatch(1)
    list.addListSelectionListener { countDownLatch.countDown() }

    val user1 = CredentialedUser.createPlaceholder("user1")
    val user2 = CredentialedUser.createPlaceholder("user2")
    loginUsersRule.allUsersFlow.value = mapOf(user1.email to user1, user2.email to user2)
    loginUsersRule.activeUserFlow.value = user2

    waitForCondition(1, TimeUnit.SECONDS) { list.model.size == 2 }
    countDownLatch.await(
      1,
      TimeUnit.SECONDS,
    ) // Make sure we have update from refreshing before next user selection.

    // Expected list content: user2, user1
    list.selectedIndex = 0 // select user2
    waitForCondition(1, TimeUnit.SECONDS) { list.selectedValue?.email == "user2" }

    // Verify that the action is enabled if there are users logged in
    createEvent().also { event ->
      LogoutAction.update(event)
      assertThat(event.presentation.isEnabled).isTrue()
    }

    // Check that the action calls logout
    createEvent().also { event ->
      LogoutAction.actionPerformed(event)
      verify(loginUsersRule.loginService).logOutSingleUserAsync(user2)
    }
  }
}
