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
import com.android.testutils.MockitoKt.mock
import com.android.tools.idea.testing.NamedExternalResource
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.replaceService
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.runner.Description

class LoginUsersRule : NamedExternalResource() {

  val allUsersFlow = MutableStateFlow<Map<String, CredentialedUser>>(emptyMap())
  val activeUserFlow = MutableStateFlow<CredentialedUser?>(null)

  lateinit var loginService: GoogleLoginService
  private lateinit var disposable: Disposable

  override fun before(description: Description) {
    disposable = Disposer.newDisposable()

    loginService = mock()
    MockitoKt.whenever(loginService.allUsersFlow).thenReturn(allUsersFlow)
    MockitoKt.whenever(loginService.activeUserFlow).thenReturn(activeUserFlow)
    ApplicationManager.getApplication()
      .replaceService(GoogleLoginService::class.java, loginService, disposable)
  }

  override fun after(description: Description) {
    Disposer.dispose(disposable)
  }
}
