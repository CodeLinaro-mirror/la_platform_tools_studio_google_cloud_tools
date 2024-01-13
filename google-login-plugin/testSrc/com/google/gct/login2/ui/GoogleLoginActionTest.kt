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
import com.android.testutils.MockitoKt.mock
import com.android.tools.idea.flags.StudioFlags
import com.google.common.truth.Truth.assertThat
import com.intellij.ide.ui.search.SearchUtil
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.options.ex.ConfigurableExtensionPointUtil
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.RunsInEdt
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.replaceService
import java.awt.event.MouseEvent
import javax.swing.JPanel
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.mockito.Mockito.verify

@RunsInEdt
class GoogleLoginActionTest {
  private val disposableRule = DisposableRule()

  @get:Rule
  val chain: RuleChain =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, true))
      .around(disposableRule)
      .around(ApplicationRule())

  @Test
  fun testSettingsUi() {
    val settingsUtil: ShowSettingsUtil = mock()
    ApplicationManager.getApplication()
      .replaceService(ShowSettingsUtil::class.java, settingsUtil, disposableRule.disposable)
    // Invoke the login action with a test event
    val inputEvent = MouseEvent(JPanel(), 0, 0, 0, 12, 34, 1, false)
    GoogleLoginAction().actionPerformed(TestActionEvent.createTestEvent(null, null, inputEvent))
    // validate that we're trying to show the correct configurable
    verify(settingsUtil).showSettingsDialog(null, "Google Accounts")

    // validate that the accounts configurable actually exists
    val groups = ConfigurableExtensionPointUtil.getConfigurableGroup(null, true)
    assertThat(SearchUtil.expandGroup(groups).map { it.displayName }).contains("Google Accounts")
  }
}
