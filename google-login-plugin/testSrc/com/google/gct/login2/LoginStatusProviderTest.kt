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
@file:OptIn(ExperimentalCoroutinesApi::class)

package com.google.gct.login2

import com.android.tools.idea.testing.disposable
import com.google.api.client.auth.oauth2.Credential
import com.google.api.services.oauth2.model.Userinfo
import com.google.gct.login2.common.OAuthData
import com.intellij.openapi.components.service
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.EdtRule
import com.intellij.testFramework.ProjectRule
import com.intellij.testFramework.RunsInEdt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@RunsInEdt
class LoginStatusProviderTest {
  @get:Rule val projectRule = ProjectRule()
  @get:Rule val edtRule = EdtRule()
  @get:Rule val prefsRule = GoogleLoginPrefsRule()

  private val googleAccountClient =
    object : GoogleAccountClient {
      override fun getUserPicture(userInfo: Userinfo) = null

      override fun getUserInfo(credential: Credential) = null
    }

  @Test
  fun `initialization with no saved users`() = runTest {
    val googleLogin =
      GoogleLoginServiceImpl(
        googleAccountClient,
        FakeUiFacade(),
        FakeOAuthServer(),
        prefsRule.prefs,
        sortedSetOf()
      )
    Disposer.register(projectRule.disposable, googleLogin)

    service<LoginStatusProvider>().loginStatus.first { it is LoginStatus.LoggedOut }
  }

  @Test
  fun `initialization with saved user`() = runTest {
    prefsRule.prefs.saveActiveUser("foo@bar.com")
    prefsRule.prefs.saveOAuthData(
      OAuthData("test-access-token", "test-refresh-token", "foo@bar.com", sortedSetOf(), 100)
    )

    val googleLogin =
      GoogleLoginServiceImpl(
        googleAccountClient,
        FakeUiFacade(),
        FakeOAuthServer(),
        prefsRule.prefs,
        sortedSetOf()
      )
    Disposer.register(projectRule.disposable, googleLogin)

    service<LoginStatusProvider>().loginStatus.first { it == LoginStatus.LoggedIn("foo@bar.com") }
  }

  @Test
  fun `logIn updates status with new user`() = runTest {
    val login =
      GoogleLoginServiceImpl(
        googleAccountClient,
        FakeUiFacade(),
        FakeOAuthServer(),
        prefsRule.prefs,
        sortedSetOf()
      )
    Disposer.register(projectRule.disposable, login)

    login.logIn(null)

    service<LoginStatusProvider>().loginStatus.first {
      it == LoginStatus.LoggedIn("test_user@gmail.com")
    }
  }

  @Test
  fun `logOut updates status if user is logged in`() = runTest {
    val login =
      GoogleLoginServiceImpl(
        googleAccountClient,
        FakeUiFacade(),
        FakeOAuthServer(),
        prefsRule.prefs,
        sortedSetOf()
      )
    Disposer.register(projectRule.disposable, login)

    login.logIn(null)

    service<LoginStatusProvider>().loginStatus.first {
      it == LoginStatus.LoggedIn("test_user@gmail.com")
    }

    login.logOut(true)

    service<LoginStatusProvider>().loginStatus.first { it is LoginStatus.LoggedOut }
  }

  @Test
  fun `switch users result in LoggedIn update`() = runTest {
    prefsRule.prefs.saveOAuthData(
      OAuthData("test-access-token", "test-refresh-token", "foo@bar.com", sortedSetOf(), 100)
    )
    prefsRule.prefs.saveOAuthData(
      OAuthData("test-access-token", "test-refresh-token", "user2@bar.com", sortedSetOf(), 100)
    )
    prefsRule.prefs.saveActiveUser("foo@bar.com")

    val googleLogin =
      GoogleLoginServiceImpl(
        googleAccountClient,
        FakeUiFacade(),
        FakeOAuthServer(),
        prefsRule.prefs,
        sortedSetOf()
      )
    Disposer.register(projectRule.disposable, googleLogin)

    service<LoginStatusProvider>().loginStatus.first { it == LoginStatus.LoggedIn("foo@bar.com") }

    googleLogin.setActiveUser("user2@bar.com")

    service<LoginStatusProvider>().loginStatus.first { it == LoginStatus.LoggedIn("user2@bar.com") }
  }
}
