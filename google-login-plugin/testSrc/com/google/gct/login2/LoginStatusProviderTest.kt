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

import com.google.api.services.oauth2.model.Userinfo
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.replaceService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test

class LoginStatusProviderTest {
  @get:Rule val disposableRule = DisposableRule()
  @get:Rule val applicationRule = ApplicationRule()

  private lateinit var oAuthServer: FakeOAuthServer

  @Before
  fun setUp() {
    val loginStatusProvider = LoginStatusProvider()
    ApplicationManager.getApplication()
      .replaceService(
        LoginStatusProvider::class.java,
        loginStatusProvider,
        disposableRule.disposable
      )

    oAuthServer = FakeOAuthServer()
  }

  @Test
  fun `initialization with no saved users`() = runTest {
    initGoogleLoginService()
    service<LoginStatusProvider>().loginStatus.first { it is LoginStatus.LoggedOut }
  }

  @Ignore("b/310972687") // we will add it back when we have persistence logic
  fun `initialization with saved user`() = runTest {
    initGoogleLoginService()
    service<LoginStatusProvider>().loginStatus.first { it == LoginStatus.LoggedIn("foo@bar.com") }
  }

  @Test
  fun `logIn updates status with new user`() = runTest {
    val loginService = initGoogleLoginService()
    loginService.logIn(null)

    service<LoginStatusProvider>().loginStatus.first {
      it == LoginStatus.LoggedIn("test_user@gmail.com")
    }
  }

  @Test
  fun `logOut updates status if user is logged in`() = runTest {
    val loginService = initGoogleLoginService()
    loginService.logIn(null)

    service<LoginStatusProvider>().loginStatus.first {
      it == LoginStatus.LoggedIn("test_user@gmail.com")
    }

    loginService.logOut(true)
    service<LoginStatusProvider>().loginStatus.first { it is LoginStatus.LoggedOut }
  }

  @Test
  fun `switch users result in LoggedIn update`() = runTest {
    val loginService = initGoogleLoginService()

    oAuthServer.apply { setUserInfoResponse(Userinfo().setEmail("user1@bar.com")) }
    loginService.logIn(null)
    service<LoginStatusProvider>().loginStatus.first { it == LoginStatus.LoggedIn("user1@bar.com") }

    oAuthServer.apply { setUserInfoResponse(Userinfo().setEmail("user2@bar.com")) }
    loginService.logIn(null)
    service<LoginStatusProvider>().loginStatus.first { it == LoginStatus.LoggedIn("user2@bar.com") }

    loginService.setActiveUser("user1@bar.com")
    service<LoginStatusProvider>().loginStatus.first { it == LoginStatus.LoggedIn("user1@bar.com") }
  }

  private fun initGoogleLoginService(): GoogleLoginService {
    return GoogleLoginServiceImpl(
        FakeGoogleAccountClient(),
        FakeUiFacade(),
        oAuthServer,
        sortedSetOf()
      )
      .apply { Disposer.register(disposableRule.disposable, this) }
  }
}
