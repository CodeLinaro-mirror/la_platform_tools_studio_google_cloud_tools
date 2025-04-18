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

import com.android.testutils.waitForCondition
import com.android.tools.idea.testing.NamedExternalResource
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.invokeAndWaitIfNeeded
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.replaceService
import java.awt.Image
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.runner.Description

class LoginUsersRule : NamedExternalResource() {

  lateinit var loginService: GoogleLoginService
  private lateinit var disposable: Disposable

  private val httpTransport = FakeTokenServerTransport()
  private val oAuthServer = FakeOAuthServer(httpTransport)
  private val client = FakeGoogleAccountClient(httpTransport)
  private val uiFacade = FakeUiFacade()

  override fun before(description: Description) {
    disposable = Disposer.newDisposable()

    loginService =
      GoogleLoginServiceImpl(
          client,
          httpTransport,
          uiFacade,
          oAuthServer,
          GoogleLoginApplicationSettings(),
        )
        .also { Disposer.register(disposable, it) }
    waitForCondition(2.seconds) { loginService.isInitialized }
    ApplicationManager.getApplication()
      .replaceService(GoogleLoginService::class.java, loginService, disposable)
  }

  fun setActiveUser(
    email: String,
    name: String? = null,
    picture: Image? = null,
    features: Collection<LoginFeature> = LoginFeature.EP_NAME.extensionList,
  ) {
    httpTransport.email = email
    client.picture = picture
    client.name = name

    invokeAndWaitIfNeeded {
      loginService.logInBlocking(
        features.toSet(),
        GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
        PreferredUser.User(email),
      )
    }

    loginService.setActiveUser(email)
  }

  fun logOut(email: String) {
    runBlocking { loginService.logOutSingleUser(loginService.allUsersFlow.value[email]!!) }
  }

  fun getUser(email: String): CredentialedUser? = loginService.allUsersFlow.value[email]

  fun isLoggedIn(email: String, feature: LoginFeature): Boolean =
    loginService.allUsersFlow.value.filterKeys { it == email }.any { it.value.isLoggedIn(feature) }

  override fun after(description: Description) {
    Disposer.dispose(disposable)
  }
}
