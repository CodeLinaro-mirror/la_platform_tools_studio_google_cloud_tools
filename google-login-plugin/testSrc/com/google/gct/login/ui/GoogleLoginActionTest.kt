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
package com.google.gct.login.ui

import com.android.flags.junit.FlagRule
import com.android.testutils.MockitoKt.mock
import com.android.testutils.MockitoKt.whenever
import com.android.testutils.waitForCondition
import com.android.tools.adtui.swing.HeadlessDialogRule
import com.android.tools.adtui.swing.findDescendant
import com.android.tools.adtui.swing.popup.FakeJBPopup
import com.android.tools.adtui.swing.popup.JBPopupRule
import com.android.tools.idea.flags.StudioFlags
import com.android.tools.idea.testing.ApplicationServiceRule
import com.google.common.truth.Truth.assertThat
import com.google.gct.login.settings.GoogleLoginApplicationSettingsConfigurableProvider
import com.intellij.ide.impl.HeadlessDataManager
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.application.invokeLater
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.options.ConfigurableGroup
import com.intellij.openapi.options.newEditor.SettingsDialog
import com.intellij.openapi.options.newEditor.SettingsDialogFactory
import com.intellij.openapi.options.newEditor.SettingsTreeView
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.wm.IdeFrame
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.TestActionEvent
import com.intellij.ui.ComponentUtil
import com.intellij.ui.awt.RelativePoint
import com.intellij.ui.navigation.History
import com.intellij.util.ui.UIUtil
import java.awt.Dimension
import java.awt.Point
import java.awt.event.HierarchyEvent
import java.awt.event.MouseEvent
import java.util.concurrent.TimeUnit
import javax.swing.JPanel
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class GoogleLoginActionTest {
  private val popupRule = JBPopupRule()
  @get:Rule val chain: RuleChain = RuleChain.outerRule(ApplicationRule()).around(popupRule)

  @Test
  fun testPopupLocation() {
    val source = JPanel()
    source.size = Dimension(100, 200)
    val inputEvent = MouseEvent(source, 0, 0, 0, 12, 34, 1, false)
    GoogleLoginAction().actionPerformed(TestActionEvent.createTestEvent(null, null, inputEvent))
    var popup: FakeJBPopup<Any> = popupRule.fakePopupFactory.getNextPopup()
    assertThat(popup.showStyle).isEqualTo(FakeJBPopup.ShowStyle.SHOW_UNDERNEATH_OF)
    assertThat(popup.showArgs).containsExactly(source)

    val fakeFrame: IdeFrame = mock()
    whenever(fakeFrame.component).thenReturn(source)
    val dataContext = DataContext { dataId ->
      when (dataId) {
        IdeFrame.KEY.name -> fakeFrame
        else -> null
      }
    }

    GoogleLoginAction().actionPerformed(TestActionEvent.createTestEvent(dataContext))
    popup = popupRule.fakePopupFactory.getNextPopup()
    assertThat(popup.showStyle).isEqualTo(FakeJBPopup.ShowStyle.SHOW)
    // Sadly RelativePoint doesn't implement equals()
    assertThat(popup.showArgs.toString()).isEqualTo("[${RelativePoint(source, Point(50, 100))}]")
  }

  @Test
  fun testEnablement() {
    val source = JPanel()
    source.size = Dimension(100, 200)
    val inputEvent = MouseEvent(source, 0, 0, 0, 12, 34, 1, false)
    val action = GoogleLoginAction()
    val eventWithInput = TestActionEvent.createTestEvent(null, null, inputEvent)
    action.update(eventWithInput)

    assertThat(eventWithInput.presentation.isEnabled).isFalse()

    val fakeFrame: IdeFrame = mock()
    val dataContext = DataContext { dataId ->
      when (dataId) {
        IdeFrame.KEY.name -> fakeFrame
        else -> null
      }
    }

    val eventWithFrame = TestActionEvent.createTestEvent(dataContext)
    action.update(eventWithFrame)

    assertThat(eventWithFrame.presentation.isEnabled).isTrue()
  }
}

class GoogleLoginActionTestNewUi {
  private class TestSettingsDialogFactory : SettingsDialogFactory() {
    var dialog: DialogWrapper? = null

    override fun create(
      project: Project,
      groups: List<ConfigurableGroup>,
      configurable: Configurable?,
      filter: String?
    ): DialogWrapper {
      return super.create(project, groups, configurable, filter).also {
        // Required because otherwise the MergingUpdateQueue in SettingsTreeView won't run.
        it.isModal = false
        dialog = it
        val treeView = dialog!!.contentPane.findDescendant<SettingsTreeView> { true }!!
        ComponentUtil.markAsShowing(treeView, true)
      }
    }
  }

  private val disposableRule = DisposableRule()

  private val settingsFactory = TestSettingsDialogFactory()
  @get:Rule
  val chain: RuleChain =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, true))
      .around(disposableRule)
      .around(ApplicationRule())
      .around(ApplicationServiceRule(SettingsDialogFactory::class.java, settingsFactory))
      .around(HeadlessDialogRule())

  @Test
  fun testSettingsUi() {
    // Invoke the login action with a test event
    val inputEvent = MouseEvent(JPanel(), 0, 0, 0, 12, 34, 1, false)
    invokeLater {
      GoogleLoginAction().actionPerformed(TestActionEvent.createTestEvent(null, null, inputEvent))
    }
    // Wait for the dialog to show
    waitForCondition(10, TimeUnit.SECONDS) { settingsFactory.dialog != null }
    val dialog = settingsFactory.dialog as SettingsDialog

    // In headless mode the data context system is mocked out, so set what's necessary here.
    (HeadlessDataManager.getInstance() as HeadlessDataManager).setTestDataProvider { dataId ->
      if (PlatformDataKeys.UI_DISPOSABLE.`is`(dataId)) disposableRule.disposable else null
    }

    var path: String? = null
    val isHeadless = System.getProperty("java.awt.headless")
    try {
      // It's tricky to get the MergingUpdateQueue that sets the selected configurable to run --
      // the UiNotifyConnector only fires if we're not headless and the view is showing.
      System.setProperty("java.awt.headless", "false")
      invokeLater {
        val treeView = dialog.contentPane.findDescendant<SettingsTreeView> { true }!!
        // Pretend that the tree is actually showing
        @Suppress("UnstableApiUsage") ComponentUtil.markAsShowing(treeView, true)
        // Dispatch an event so the MergingUpdateQueue starts running
        treeView.dispatchEvent(
          HierarchyEvent(
            dialog.contentPane,
            HierarchyEvent.HIERARCHY_CHANGED,
            treeView,
            dialog.contentPane,
            HierarchyEvent.SHOWING_CHANGED.toLong()
          )
        )
      }
      // Wait until the setting is set
      waitForCondition(10, TimeUnit.SECONDS) {
        path =
          (dialog.getData(History.KEY.name) as History)
            .query()
            .getPath("settings.editor.selected.configurable") as? String?
        path != null
      }
    } finally {
      System.setProperty("java.awt.headless", isHeadless)
    }
    // Check that the right configurable is selected
    assertThat(path).isEqualTo(GoogleLoginApplicationSettingsConfigurableProvider::class.java.name)
    invokeLater {
      UIUtil.dispatchAllInvocationEvents()
      dialog.close(0)
    }
    waitForCondition(10, TimeUnit.SECONDS) { dialog.isDisposed }
  }
}
