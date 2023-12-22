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
import com.android.testutils.MockitoKt.whenever
import com.android.testutils.TestUtils
import com.android.testutils.waitForCondition
import com.android.tools.adtui.swing.findDescendant
import com.android.tools.idea.flags.StudioFlags
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.CredentialedUser
import com.google.gct.login2.GoogleLoginService
import com.google.gct.login2.LoginFeature
import com.google.gct.login2.LoginStatus
import com.google.gct.login2.LoginStatusRule
import com.intellij.ide.DataManager
import com.intellij.ide.impl.HeadlessDataManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.EdtRule
import com.intellij.testFramework.RunsInEdt
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.replaceService
import com.intellij.ui.ToolbarDecorator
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
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.verify

class GoogleLoginApplicationSettingsConfigurableUiTest {
  private val disposableRule = DisposableRule()
  private val loginStateRule = LoginStatusRule()

  @get:Rule
  val chain =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, true))
      .around(EdtRule())
      .around(disposableRule)
      .around(ApplicationRule())
      .around(loginStateRule)!!

  private val TEST_DATA_ROOT =
    TestUtils.resolveWorkspacePath("tools/studio/google/cloud/tools/google-login-plugin/testData")

  @Test
  fun testUserModel() {
    val user1 = CredentialedUser("user1")
    val user2 = CredentialedUser("user2")
    val user3 = CredentialedUser("user3")
    val fakeService: GoogleLoginService = mock()
    whenever(fakeService.allUsers).thenReturn(mapOf("user1" to user1, "user2" to user2))
    application.replaceService(
      GoogleLoginService::class.java,
      fakeService,
      disposableRule.disposable
    )
    val list =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .createUserListPanel()
        .findDescendant<JBList<CredentialedUser>> { true }!!
    val model = list.model as DefaultListModel
    assertThat(model.elements().toList()).containsExactly(user1, user2)

    whenever(fakeService.allUsers).thenReturn(mapOf("user1" to user1, "user3" to user3))
    loginStateRule.status.value = LoginStatus.LoggedIn("user3")

    waitForCondition(1, TimeUnit.SECONDS) {
      (list.model as DefaultListModel).elements().toList().contains(user3)
    }
    assertThat((list.model as DefaultListModel).elements().toList()).containsExactly(user1, user3)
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
        .findDescendant<JBList<CredentialedUser>> { true }!!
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

  @RunsInEdt
  @Test
  fun testSwitchUser() {
    HeadlessDataManager.fallbackToProductionDataManager(disposableRule.disposable)
    val user1 = CredentialedUser("user1")
    val user2 = CredentialedUser("user2").apply { isActive = true }
    val fakeService: GoogleLoginService = mock()
    whenever(fakeService.allUsers).thenReturn(mapOf("user1" to user1, "user2" to user2))
    whenever(fakeService.activeUser).thenReturn(CredentialedUser("user2"))
    loginStateRule.status.value = LoginStatus.LoggedIn("user2")
    application.replaceService(
      GoogleLoginService::class.java,
      fakeService,
      disposableRule.disposable
    )
    val list: JBList<CredentialedUser> =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .createUserListPanel()
        .findDescendant<JBList<CredentialedUser>> { true }!!

    list.selectedIndex = 0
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
    list.selectedIndex = 1
    createEvent().also { event ->
      SwitchUserAction.update(event)
      assertThat(event.presentation.isEnabled).isFalse()
    }

    // Check that the action switches the active user
    list.selectedIndex = 0
    createEvent().also { event ->
      SwitchUserAction.actionPerformed(event)
      verify(fakeService).setActiveUser("user1")
    }
  }

  @RunsInEdt
  @Test
  fun testLogin() {
    HeadlessDataManager.fallbackToProductionDataManager(disposableRule.disposable)
    val fakeService: GoogleLoginService = mock()
    application.replaceService(
      GoogleLoginService::class.java,
      fakeService,
      disposableRule.disposable
    )
    val panel =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .createUserListPanel()
    val addButton = ToolbarDecorator.findAddButton(panel)!!
    addButton.actionPerformed(
      TestActionEvent.createTestEvent(DataManager.getInstance().getDataContext(panel))
    )
    verify(fakeService).logIn(null, null)
  }

  @RunsInEdt
  @Test
  fun testLogout() {
    HeadlessDataManager.fallbackToProductionDataManager(disposableRule.disposable)
    val fakeService: GoogleLoginService = mock()
    val allUsersMap = mutableMapOf<String, CredentialedUser>()
    doReturn(allUsersMap).whenever(fakeService).allUsers
    var activeUser: CredentialedUser? = null
    doAnswer { activeUser }.whenever(fakeService).activeUser
    application.replaceService(
      GoogleLoginService::class.java,
      fakeService,
      disposableRule.disposable
    )
    val list: JBList<CredentialedUser> =
      GoogleLoginApplicationSettingsConfigurableUi()
        .also { Disposer.register(disposableRule.disposable, it) }
        .createUserListPanel()
        .findDescendant<JBList<CredentialedUser>> { true }!!

    val createEvent = {
      TestActionEvent.createTestEvent(DataManager.getInstance().getDataContext(list))
    }

    // Verify that the action is disabled if there are no users logged in
    createEvent().also { event ->
      event.presentation.isEnabled = true
      LogoutAction.update(event)
      assertThat(event.presentation.isEnabled).isFalse()
    }

    val user1 = CredentialedUser("user1")
    val user2 = CredentialedUser("user2").apply { isActive = true }
    allUsersMap["user1"] = user1
    allUsersMap["user2"] = user2
    activeUser = user2

    // Verify that the action is enabled if there are users logged in
    createEvent().also { event ->
      LogoutAction.update(event)
      assertThat(event.presentation.isEnabled).isTrue()
    }

    // Check that the action calls logout
    createEvent().also { event ->
      LogoutAction.actionPerformed(event)
      verify(fakeService).logOut(showPrompt = true, isForced = false)
    }
  }
}
