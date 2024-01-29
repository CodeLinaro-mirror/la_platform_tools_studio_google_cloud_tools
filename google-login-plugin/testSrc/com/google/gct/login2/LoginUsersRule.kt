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

import com.android.testutils.MockitoKt.any
import com.android.testutils.MockitoKt.mock
import com.android.testutils.MockitoKt.whenever
import com.android.tools.idea.testing.NamedExternalResource
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.replaceService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.runner.Description
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.spy

class LoginUsersRule : NamedExternalResource() {

  lateinit var allUsersFlow: MutableStateFlow<Map<String, CredentialedUser>>
  lateinit var activeUserFlow: MutableStateFlow<CredentialedUser?>

  lateinit var loginService: GoogleLoginService
  private lateinit var disposable: Disposable

  private var latestUserIndex = 0

  override fun before(description: Description) {
    disposable = Disposer.newDisposable()

    loginService = spy(GoogleLoginServiceImpl().also { Disposer.register(disposable, it) })

    allUsersFlow = loginService.allUsersFlow as MutableStateFlow
    activeUserFlow = loginService.activeUserFlow as MutableStateFlow
    runBlocking {
      doAnswer { answer ->
          val user =
            if (answer.arguments[1] == PreferredUser.ActiveUser) {
              activeUserFlow.value as CredentialedUser
            } else {
              CredentialedUser(
                "User ${++latestUserIndex}",
                null,
                "newuser$latestUserIndex",
                (answer.arguments[0] as Set<LoginFeature>).associateWith { mock() },
              )
            }
          runBlocking {
            allUsersFlow.emit(allUsersFlow.value.plus(user.email to user))
            activeUserFlow.emit(user)
          }
        }
        .whenever(loginService)
        .logIn(any(), any(), any())
    }
    ApplicationManager.getApplication()
      .replaceService(GoogleLoginService::class.java, loginService, disposable)
  }

  fun setActiveUser(email: String, features: Collection<LoginFeature>) {
    val mock: GoogleLoginState = mock()
    whenever(mock.isLoggedIn(any())).thenAnswer { it.arguments[0] in features }
    val user = CredentialedUser(null, null, email, features.associateWith { mock })
    activeUserFlow.value = user
    allUsersFlow.value = allUsersFlow.value.plus("new_users@goo.com" to user)
  }

  // logged in with all features
  fun setActiveUser(email: String) = setActiveUser(email, LoginFeature.EP_NAME.extensionList)

  override fun after(description: Description) {
    Disposer.dispose(disposable)
  }
}
