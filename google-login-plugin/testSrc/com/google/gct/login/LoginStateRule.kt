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
package com.google.gct.login

import com.android.testutils.MockitoKt.mock
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.replaceService
import com.studiogrpc.testutils.ForwardingInterceptor
import org.junit.rules.ExternalResource
import org.mockito.Mockito.`when`

/**
 * Rule for faking the login state of Studio.
 *
 * Note this rule overrides [GoogleLogin] service with a faked version, so it's incompatible with
 * any tests/rules requiring the real [GoogleLogin].
 */
class LoginStateRule : ExternalResource() {
  private lateinit var disposable: Disposable
  private lateinit var mockGoogleLogin: GoogleLogin

  fun setLoginStatus(status: Boolean) {
    `when`(mockGoogleLogin.isLoggedIn).thenReturn(status)
    GoogleLoginListener.EP_NAME.extensionList.forEach { it.statusChanged() }
  }

  override fun before() {
    disposable = Disposer.newDisposable()
    mockGoogleLogin = mock<GoogleLogin>()
    `when`(mockGoogleLogin.isLoggedIn).thenReturn(true)
    `when`(mockGoogleLogin.getActiveUserAuthInterceptor()).thenReturn(ForwardingInterceptor)
    ApplicationManager.getApplication()
      .replaceService(GoogleLogin::class.java, mockGoogleLogin, disposable)
  }

  override fun after() {
    Disposer.dispose(disposable)
  }
}
