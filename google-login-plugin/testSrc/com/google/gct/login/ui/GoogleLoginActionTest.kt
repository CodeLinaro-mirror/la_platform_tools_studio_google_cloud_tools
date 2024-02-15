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
import com.android.tools.adtui.swing.popup.FakeJBPopup
import com.android.tools.adtui.swing.popup.JBPopupRule
import com.android.tools.idea.flags.StudioFlags
import com.google.common.truth.Truth.assertThat
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.wm.IdeFrame
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.TestActionEvent
import com.intellij.ui.awt.RelativePoint
import java.awt.Dimension
import java.awt.Point
import java.awt.event.MouseEvent
import javax.swing.JPanel
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class GoogleLoginActionTest {
  private val popupRule = JBPopupRule()
  @get:Rule
  val chain: RuleChain =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, false))
      .around(ApplicationRule())
      .around(popupRule)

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
