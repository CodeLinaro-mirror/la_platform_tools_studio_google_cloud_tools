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
import com.android.testutils.MockitoKt.any
import com.android.testutils.MockitoKt.eq
import com.android.testutils.MockitoKt.mock
import com.android.testutils.TestUtils
import com.android.testutils.waitForCondition
import com.android.tools.adtui.stdui.EmptyStatePanel
import com.android.tools.adtui.swing.HeadlessDialogRule
import com.android.tools.adtui.swing.createModalDialogAndInteractWithIt
import com.android.tools.adtui.swing.findDescendant
import com.android.tools.idea.flags.StudioFlags
import com.android.tools.idea.testing.ui.flatten
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.CredentialedUser
import com.google.gct.login2.FakeLoginFeature
import com.google.gct.login2.LoginFeature
import com.google.gct.login2.LoginFeatureRule
import com.google.gct.login2.LoginUsersRule
import com.google.gct.login2.PreferredUser
import com.intellij.ide.DataManager
import com.intellij.ide.impl.HeadlessDataManager
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.EdtRule
import com.intellij.testFramework.RunsInEdt
import com.intellij.testFramework.TestActionEvent
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.ToolbarDecorator
import com.intellij.ui.components.AnActionLink
import com.intellij.ui.components.BrowserLink
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import icons.GoogleLoginIcons
import java.awt.Color
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.image.BufferedImage
import java.util.concurrent.TimeUnit
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JComponent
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
      .around(HeadlessDialogRule())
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

  @RunsInEdt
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

    executeInModalDialog(list) {
      val model = list.model as DefaultListModel
      assertThat(model.elements().toList()).containsExactly(user1, user2)

      loginUsersRule.allUsersFlow.value = mapOf(user1.email to user1, user3.email to user3)

      waitForCondition(1, TimeUnit.SECONDS) {
        (list.model as DefaultListModel).elements().toList().contains(user3)
      }
      assertThat((list.model as DefaultListModel).elements().toList()).containsExactly(user1, user3)
    }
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

    executeInModalDialog(list) {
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
  }

  @RunsInEdt
  @Test
  fun testLogin() {
    HeadlessDataManager.fallbackToProductionDataManager(disposableRule.disposable)
    val panel =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .createUserListPanel()
    executeInModalDialog(panel) {
      val addButton = ToolbarDecorator.findAddButton(panel)!!
      addButton.actionPerformed(
        TestActionEvent.createTestEvent(DataManager.getInstance().getDataContext(panel))
      )
      verify(loginUsersRule.loginService)
        .logInAsync(eq(emptySet()), eq(PreferredUser.None), eq(null), any())
    }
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

    executeInModalDialog(list) {
      val createEvent = {
        TestActionEvent.createTestEvent(DataManager.getInstance().getDataContext(list))
      }

      // Verify that the action is disabled if there are no users logged in
      createEvent().also { event ->
        event.presentation.isEnabled = true
        LogoutAction.update(event)
        assertThat(event.presentation.isEnabled).isFalse()
      }

      var selectionCount = 0
      list.addListSelectionListener {
        // If we're getting in here more than once it's a sign that there might be more flakiness
        // coming
        assertThat(selectionCount++).isEqualTo(0)
      }

      val user1 = CredentialedUser.createPlaceholder("user1")
      val user2 = CredentialedUser.createPlaceholder("user2")
      loginUsersRule.allUsersFlow.value = mapOf(user1.email to user1, user2.email to user2)
      loginUsersRule.activeUserFlow.value = user2

      waitForCondition(1, TimeUnit.SECONDS) { list.model.size == 2 }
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

  @RunsInEdt
  @Test
  fun testFeaturePanel() {
    (LoginFeature.getExtensionByName("test_feature_1") as FakeLoginFeature).apply {
      description = "this is test feature 1"
      infoUrl = "http://example.com/feature1"
      infoUrlDisplayText = "Here's URL 1"
    }
    val feature2Action =
      object : AnAction("Feature 2 Action") {
        override fun actionPerformed(e: AnActionEvent) {}
      }
    (LoginFeature.getExtensionByName("test_feature_2") as FakeLoginFeature).apply {
      description = "this is test feature 2"
      settingsAction = feature2Action
    }

    val component =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .component
    val feature1panel = component.flatten().single { it.name == "test_feature_1 panel" }
    val feature2panel = component.flatten().single { it.name == "test_feature_2 panel" }

    executeInModalDialog(component) {
      val title = feature1panel.flatten().filterIsInstance<SimpleColoredComponent>().first()
      assertThat(title.toString()).isEqualTo("test_feature_1")

      val description = feature1panel.flatten().filterIsInstance<JBLabel>().first()
      // description text isn't set until there's a resize event
      description.componentListeners.forEach { it.componentResized(null) }
      assertThat(description.text)
        .isEqualTo(
          "<html><body><div style='color:#808080;width:250px'>this is test feature 1</div></body></html>"
        )

      val enableButton1 = feature1panel.flatten().filterIsInstance<JButton>().first()
      assertThat(enableButton1.text).isEqualTo("Allow")

      val feature1Link = feature1panel.flatten().filterIsInstance<BrowserLink>().first()
      assertThat(feature1Link.text).isEqualTo("Here's URL 1")
      assertThat(feature1Link.url).isEqualTo("http://example.com/feature1")

      val title2 = feature2panel.flatten().filterIsInstance<SimpleColoredComponent>().first()
      assertThat(title2.toString()).isEqualTo("test_feature_2")

      val description2 = feature2panel.flatten().filterIsInstance<JBLabel>().first()
      // description text isn't set until there's a resize event
      description2.componentListeners.forEach { it.componentResized(null) }
      assertThat(description2.text)
        .isEqualTo(
          "<html><body><div style='color:#808080;width:250px'>this is test feature 2</div></body></html>"
        )

      val enableButton2 = feature2panel.flatten().filterIsInstance<JButton>().first()
      assertThat(enableButton2.text).isEqualTo("Allow")

      val feature2Link = feature2panel.flatten().filterIsInstance<AnActionLink>().first()
      assertThat(feature2Link.text).isEqualTo("Feature 2 Action")
    }
  }

  private fun executeInModalDialog(component: JComponent, body: () -> Unit) {
    // Create a dialog so the code is executed in a modal context
    val dialog =
      object : DialogWrapper(true) {
        override fun createCenterPanel() = component
      }
    createModalDialogAndInteractWithIt({ dialog.show() }) { body() }
  }
}
