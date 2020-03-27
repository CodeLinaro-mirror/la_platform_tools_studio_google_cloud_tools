/*
 * Copyright (C) 2020 The Android Open Source Project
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

import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.ex.ActionManagerEx
import com.intellij.testFramework.ApplicationRule
import com.intellij.util.Function
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import org.mockito.Mockito

class GoogleLoginActionTest {
  /** This ensures that all the extension points are loaded. This is needed by [GoogleLoginAction.update]. */
  @get:Rule
  val appRule = ApplicationRule()

  private val action: GoogleLoginAction = GoogleLoginAction()
  private val actionManager: ActionManagerEx = Mockito.mock(ActionManagerEx::class.java)
  private val context: DataContext = Mockito.mock(DataContext::class.java)
  private val actionEvent: AnActionEvent
    get() = AnActionEvent(null, context, "PanPlace", action.templatePresentation.clone(), actionManager, 0)

  @Test
  fun testIsCompatibleOS() {
    val event = actionEvent
    action.incompatibilityOverride = Function { false }
    action.update(event)
    assertTrue(event.presentation.isEnabledAndVisible)
  }

  @Test
  fun testIsIncompatibleOS() {
    val event = actionEvent
    action.incompatibilityOverride = Function { true }
    action.update(event)
    assertFalse(event.presentation.isEnabledAndVisible)
  }
}