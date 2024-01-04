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
package com.google.gct.login2

import com.android.testutils.MockitoKt
import com.android.tools.idea.testing.disposable
import com.intellij.ide.DataManager
import com.intellij.ide.impl.HeadlessDataManager
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.wm.WindowManager
import com.intellij.openapi.wm.ex.WindowManagerEx
import com.intellij.testFramework.ProjectRule
import com.intellij.testFramework.TestDataProvider
import com.intellij.testFramework.replaceService
import java.awt.Window

internal fun ensureCurrentProject(projectRule: ProjectRule) {
  val mockWindowManager: WindowManagerEx = MockitoKt.mock()
  val mockWindow: Window = MockitoKt.mock()
  ApplicationManager.getApplication()
    .replaceService(WindowManager::class.java, mockWindowManager, projectRule.disposable)
  MockitoKt.whenever(mockWindowManager.mostRecentFocusedWindow).thenReturn(mockWindow)
  (DataManager.getInstance() as HeadlessDataManager).setTestDataProvider(
    TestDataProvider(projectRule.project),
    projectRule.disposable
  )
}
