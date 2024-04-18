/*
 * Copyright (C) 2024 The Android Open Source Project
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

import com.android.testutils.MockitoKt.mock
import com.google.api.client.auth.oauth2.Credential
import com.google.api.client.http.GenericUrl
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.common.LoginCallbackHandler
import com.intellij.ide.browsers.BrowserLauncher
import com.intellij.ide.browsers.WebBrowser
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.replaceService
import java.io.File
import java.nio.file.Path
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse
import kotlin.io.path.absolutePathString
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class CancellableRedirectServerTest {

  @get:Rule val applicationRule = ApplicationRule()
  @get:Rule val disposableRule = DisposableRule()

  class FakeBrowser : BrowserLauncher() {
    companion object {
      var latestUrl: String? = null
    }

    override fun open(url: String) {
      latestUrl = url
    }

    override fun browse(file: File) {
      latestUrl = file.absolutePath
    }

    override fun browse(file: Path) {
      latestUrl = file.absolutePathString()
    }

    override fun browse(url: String, browser: WebBrowser?, project: Project?) {
      latestUrl = url
    }
  }

  private lateinit var fakeBrowser: FakeBrowser
  private lateinit var server: CancellableRedirectServer

  @Before
  fun setUp() {
    fakeBrowser = FakeBrowser()
    ApplicationManager.getApplication()
      .replaceService(BrowserLauncher::class.java, fakeBrowser, disposableRule.disposable)
  }

  @Test
  fun credentialPassedToFeatureHandlers() {
    val expectedAuthorizationCode = "TestAuthorizationCode"
    val expectedAuthUser = 4

    val mockCredential = mock<Credential>()
    val handler =
      object : LoginCallbackHandler {
        override fun getUrl(host: String, port: Int, authUser: Int, credential: Credential?) =
          "http://$host:$port/CALLBACK_AUTH"

        override fun canHandle(callbackPath: String): Boolean {
          return callbackPath == "/CALLBACK_AUTH"
        }

        override fun handle(request: HttpServletRequest, response: HttpServletResponse): Boolean {
          if (request.getParameter("code") == expectedAuthorizationCode) {
            server.credential = mockCredential
            return true
          }
          return false
        }
      }

    val featureHandler =
      object : LoginCallbackHandler {
        override fun getUrl(
          host: String,
          port: Int,
          authUser: Int,
          credential: Credential?,
        ): String {
          // Credentials and auth user are passed to feature handler.
          assertThat(credential).isEqualTo(mockCredential)
          assertThat(authUser).isEqualTo(expectedAuthUser)
          return "http://$host:$port/CALLBACK_FEATURE"
        }

        override fun canHandle(callbackPath: String) = callbackPath == "/CALLBACK_FEATURE"

        override fun handle(request: HttpServletRequest, response: HttpServletResponse): Boolean {
          return true
        }
      }

    server = CancellableRedirectServer(-1, listOf(handler, featureHandler), null, null)
    server.start()
    // Browser opened the initial redirectUrl after server started.
    assertThat(FakeBrowser.latestUrl).isEqualTo(handler.getUrl("localhost", server.port, 0, null))

    // Start a login request with code and auth user.
    val httpTransport = NetHttpTransport()
    val credentialUrl = FakeBrowser.latestUrl
    httpTransport
      .createRequestFactory()
      .buildGetRequest(
        GenericUrl(credentialUrl).apply {
          put("code", expectedAuthorizationCode)
          put("authuser", expectedAuthUser)
        }
      )
      .execute()

    server.await()
  }
}
