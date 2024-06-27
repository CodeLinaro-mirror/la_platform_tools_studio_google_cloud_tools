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
package com.google.gct.login2.ui

import com.android.flags.junit.FlagRule
import com.android.testutils.ImageDiffUtil
import com.android.testutils.MockitoKt.mock
import com.android.testutils.TestUtils
import com.android.testutils.waitForCondition
import com.android.tools.adtui.swing.createModalDialogAndInteractWithIt
import com.android.tools.adtui.swing.enableHeadlessDialogs
import com.android.tools.idea.flags.StudioFlags
import com.android.tools.idea.testing.ui.flatten
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.GoogleLoginBundle.Companion.message
import com.google.gct.login2.LoginFeature
import com.google.gct.login2.LoginFeatureRule
import com.google.gct.login2.LoginUsersRule
import com.intellij.ide.ui.search.SearchUtil
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.options.ex.ConfigurableExtensionPointUtil
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.EdtRule
import com.intellij.testFramework.ProjectRule
import com.intellij.testFramework.RunsInEdt
import com.intellij.testFramework.replaceService
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.BrowserLink
import com.intellij.ui.components.JBList
import com.intellij.util.ui.UIUtil
import icons.GoogleLoginIcons
import java.awt.Color
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import javax.swing.DefaultListModel
import javax.swing.Icon
import javax.swing.JButton
import javax.swing.JLabel
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import org.mockito.Mockito

@RunWith(Parameterized::class)
@RunsInEdt
class GoogleLoginUsersPanelTest(private val combinedLoginFlagOnOff: Boolean) {
  companion object {
    @JvmStatic @Parameterized.Parameters(name = "{0}") fun data() = listOf(true, false)
  }

  private val TEST_DATA_ROOT =
    TestUtils.resolveWorkspacePath("tools/studio/google/cloud/tools/google-login-plugin/testData")

  private val projectRule = ProjectRule()
  private val disposableRule = DisposableRule()
  private val loginUsersRule = LoginUsersRule()
  private val loginFeatureRule = LoginFeatureRule()

  @get:Rule
  val ruleChain =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, true))
      .around(FlagRule(StudioFlags.ENABLE_COMBINED_LOGIN_UI, combinedLoginFlagOnOff))
      .around(disposableRule)
      .around(projectRule)
      .around(EdtRule())
      .around(loginFeatureRule)
      .around(loginUsersRule)!!

  private fun validateSettingsOpenedTest(testBody: (GoogleLoginUsersPanel) -> (() -> Unit)) {
    val settingsUtil: ShowSettingsUtil = mock()
    ApplicationManager.getApplication()
      .replaceService(ShowSettingsUtil::class.java, settingsUtil, disposableRule.disposable)

    var closeInvoked = false
    val panel = GoogleLoginUsersPanel(projectRule.project) { closeInvoked = true }

    val invokeAction = testBody(panel)

    assertThat(closeInvoked).isFalse()
    invokeAction()
    assertThat(closeInvoked).isTrue()

    // validate that we're trying to show the correct configurable
    Mockito.verify(settingsUtil).showSettingsDialog(projectRule.project, "Google Accounts")

    // validate that the accounts configurable actually exists
    val groups = ConfigurableExtensionPointUtil.getConfigurableGroup(null, true)
    assertThat(SearchUtil.expandGroup(groups).map { it.displayName }).contains("Google Accounts")
  }

  private fun validateCombinedLoginUiOpenedTest(testBody: (GoogleLoginUsersPanel) -> (() -> Unit)) {
    enableHeadlessDialogs(disposableRule.disposable)
    var closeInvoked = false
    val panel = GoogleLoginUsersPanel(projectRule.project) { closeInvoked = true }

    val invokeAction = testBody(panel)

    assertThat(closeInvoked).isFalse()
    createModalDialogAndInteractWithIt(dialogTrigger = { invokeAction() }) { dialogWrapper ->
      assertThat(dialogWrapper.title).isEqualTo(message("google.sign.in.wizard.title"))
      dialogWrapper.rootPane
        .flatten()
        .filterIsInstance<JButton>()
        .single { it.text == "Cancel" }
        .doClick()
    }
    assertThat(closeInvoked).isTrue()
  }

  @Test
  fun testNotLoggedIn() {
    val testBody = { panel: GoogleLoginUsersPanel ->
      val learnMore = panel.flatten().filterIsInstance<BrowserLink>().first()
      assertThat(learnMore.text).isEqualTo("Learn more")
      assertThat(learnMore.url).isEqualTo("https://d.android.com/r/studio-ui/sign-in/help")

      val settingsButton = panel.flatten().find { (it as? JButton)?.text == "Sign In" } as JButton

      { settingsButton.doClick() }
    }

    if (combinedLoginFlagOnOff) validateCombinedLoginUiOpenedTest(testBody)
    else validateSettingsOpenedTest(testBody)
  }

  @Test
  fun testNoFeatures() {
    loginUsersRule.setActiveUser("foo@example.com", features = listOf())
    validateSettingsOpenedTest { panel ->
      val link =
        panel.flatten().find { (it as? ActionLink)?.text == "Enable integrations..." } as ActionLink
      { link.doClick() }
    }
  }

  @Test
  fun testManageAccounts() {
    loginUsersRule.setActiveUser("foo@example.com", features = listOf())
    validateSettingsOpenedTest { panel ->
      val link = panel.flatten().find { (it as? JLabel)?.text == "Manage Accounts..." } as JLabel
      { link.parent.mouseListeners.forEach { it.mouseClicked(mock()) } }
    }
  }

  @Test
  fun testSignOut() {
    loginUsersRule.setActiveUser("foo@example.com")
    loginUsersRule.setActiveUser("bar@example.com")
    val panel = GoogleLoginUsersPanel(projectRule.project) {}
    val link = panel.flatten().find { (it as? JLabel)?.text == "Sign Out All" } as JLabel
    link.parent.mouseListeners.forEach { it.mouseClicked(mock()) }
    UIUtil.dispatchAllInvocationEvents()
    waitForCondition(1.seconds) { loginUsersRule.loginService.allUsersFlow.value.isEmpty() }
  }

  @Test
  fun testSwitchUsers() {
    loginUsersRule.setActiveUser("foo@example.com", name = "It's Foo")
    val picture = createUserImage()
    loginUsersRule.setActiveUser(
      "bar@example.com",
      picture = picture,
      features = listOf(loginFeatureRule.FEATURE1),
    )
    loginUsersRule.setActiveUser("mainUser@example.com")

    val panel = GoogleLoginUsersPanel(projectRule.project) {}
    val list = panel.flatten().filterIsInstance<JBList<*>>().first()
    val foo = loginUsersRule.getUser("foo@example.com")
    assertThat((list.model as DefaultListModel<*>).elements().toList())
      .containsExactly(foo, loginUsersRule.getUser("bar@example.com"))

    val location = list.indexToLocation(0)
    list.mouseListeners.forEach {
      it.mouseClicked(
        MouseEvent(
          list,
          MouseEvent.MOUSE_CLICKED,
          0,
          0,
          location.x,
          location.y,
          1,
          false,
          MouseEvent.BUTTON1,
        )
      )
    }

    assertThat(loginUsersRule.loginService.activeUserFlow.value).isEqualTo(foo)
  }

  @Test
  fun testActiveUser() {
    // preconditions
    val allFeatures = LoginFeature.EP_NAME.extensionList
    // make sure we have some features
    assertThat(allFeatures.size).isGreaterThan(1)
    // make sure we have at least one internal feature
    assertThat(allFeatures.any { it.isInternal }).isTrue()

    loginUsersRule.setActiveUser(
      "u1@example.com",
      name = "my active user",
      picture = createUserImage(),
      features = listOf(loginFeatureRule.FEATURE2),
    )
    val panel = GoogleLoginUsersPanel(projectRule.project) {}

    val panelContents = panel.flatten()
    val activeUserPanelContents = panelContents.single { it.name == "ActiveUserPanel" }.flatten()
    val activeUserIcon =
      activeUserPanelContents.filterIsInstance<JLabel>().mapNotNull { it.icon }.single()
    ImageDiffUtil.assertImageSimilar(
      TEST_DATA_ROOT.resolve("testUserList_active.png"),
      activeUserIcon.toImage(),
      1.0,
    )
    activeUserPanelContents.single { it is JLabel && it.text == "my active user" }
    activeUserPanelContents.single { it is JLabel && it.text == "u1@example.com" }
    val scopesPanelContents = panelContents.single { it.name == "ScopesPanel" }.flatten()
    scopesPanelContents.single { it is JLabel && it.text == loginFeatureRule.FEATURE2.name }
    for (feature in allFeatures.minus(loginFeatureRule.FEATURE2)) {
      assertThat(scopesPanelContents.find { it is JLabel && it.text == feature.name }).isNull()
    }
    assertThat(panelContents.none { it is ActionLink && it.text == "Enable integrations..." })
      .isTrue()

    loginUsersRule.setActiveUser("u2@example.com", features = listOf())
    val panel2 = GoogleLoginUsersPanel(projectRule.project) {}

    val panel2Contents = panel2.flatten()
    val activeUserPanel2Contents = panel2Contents.single { it.name == "ActiveUserPanel" }.flatten()
    val activeUserIcon2 =
      activeUserPanel2Contents.filterIsInstance<JLabel>().mapNotNull { it.icon }.single()
    assertThat(activeUserIcon2).isSameAs(GoogleLoginIcons.LOGGED_IN_FALLBACK_USER_AVATAR)
    assertThat(activeUserPanel2Contents.filter { it is JLabel && it.text == "u2@example.com" })
      .hasSize(2)
    panel2Contents.single { it is ActionLink && it.text == "Enable integrations..." }
  }

  @Test
  fun testUserIcons() {
    val userImage = createUserImage()
    val icon = createAvatar(userImage, 0.5f, false)
    ImageDiffUtil.assertImageSimilar(TEST_DATA_ROOT.resolve("user.png"), icon.toImage(), 1.0)

    assertThat(createAvatar(null, 0.5f, isLoggedIn = false))
      .isSameAs(GoogleLoginIcons.LOGGED_OUT_USER_AVATAR)
    assertThat(createAvatar(null, 0.5f, isLoggedIn = true))
      .isSameAs(GoogleLoginIcons.LOGGED_IN_FALLBACK_USER_AVATAR)
  }

  private fun Icon.toImage(): BufferedImage {
    val image = BufferedImage(iconWidth, iconHeight, BufferedImage.TYPE_INT_ARGB)
    paintIcon(mock(), image.createGraphics(), 0, 0)
    return image
  }

  private var imageCount = 0

  private fun createUserImage(): BufferedImage {
    val (c1, c2) =
      when (imageCount) {
        0 -> Color.RED to Color.BLUE
        1 -> Color.BLUE to Color.GREEN
        2 -> Color.YELLOW to Color.RED
        else -> throw Exception("add more colors")
      }
    val userImage = BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB)
    (userImage.graphics as Graphics2D).run {
      paint = GradientPaint(0f, 0f, c1, 64f, 64f, c2)
      fillRect(0, 0, 64, 64)
    }
    imageCount++
    return userImage
  }
}
