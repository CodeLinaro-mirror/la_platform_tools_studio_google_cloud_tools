/*
 * Copyright (C) 2025 The Android Open Source Project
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

import com.android.tools.asdriver.tests.AndroidStudio
import com.android.tools.asdriver.tests.AndroidStudioInstallation
import com.android.tools.asdriver.tests.ComponentMatchersBuilder
import com.android.tools.asdriver.tests.LogFile
import com.google.api.client.http.GenericUrl
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.common.truth.Truth.assertThat
import java.net.URLDecoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

object LoginE2EUtil {

  @JvmStatic
  fun setRequiredVmOptions(installation: AndroidStudioInstallation, oAuthServerOrigin: String) {
    installation.addVmOption("-Doauth.use.local.server.for.test=${oAuthServerOrigin}")
    installation.addVmOption(
      "-Dgoogle.login.combined.login.use.compose.flow=false"
    ) // TODO (b/402223412)
    installation.addVmOption("-Dfirebasetestlab.direct.access.create.project=false")
    installation.addVmOption("-Dsettingssync.enable=true")
  }

  @JvmStatic
  fun logIn(studio: AndroidStudio, installation: AndroidStudioInstallation) {
    // Login via the combined sign-in ui
    studio.executeAction("GoogleLoginV2.LoginService")
    studio.waitForComponent(
      ComponentMatchersBuilder().apply {
        addSwingClassRegexMatch(".*login2\\.ui\\.GoogleLoginUsersPanel")
      }
    )

    studio.invokeComponent("Sign In")
    studio.waitForComponent(
      ComponentMatchersBuilder().apply {
        addSwingClassRegexMatch(".*DialogWrapperPeerImpl\\\$MyDialog")
      }
    )

    // Note we preselect all features by default. Here we deselect Android Vitals feature.
    studio.invokeComponent(
      "<html><b>Google Play:</b> Enable viewing Android Vitals crash reports</html>"
    )

    studio.invokeComponent("Finish")

    // Check if the scope info is aligned with what we select in the wizard step.
    val scope = waitForScopeInfo(installation.ideaLog)
    // cloud-platform may appear more than once due to Studio Bot, so we are using
    // `distinct` here.
    assertThat(scope.split(" ").distinct())
      .containsExactly(
        "https://www.googleapis.com/auth/firebase",
        "https://www.googleapis.com/auth/cloud-platform",
        "https://www.googleapis.com/auth/aida",
        "https://www.googleapis.com/auth/userinfo.email",
        "https://www.googleapis.com/auth/userinfo.profile",
        "https://www.googleapis.com/auth/drive.appdata",
      )

    val port = waitForPortInfo(installation.ideaLog)

    // Send a request that's expected by [CancellableRedirectServer].
    try {
      NetHttpTransport()
        .createRequestFactory()
        .buildGetRequest(
          GenericUrl("http://localhost:$port/CALLBACK_AUTH").apply {
            put("code", "TestAuthorizationCode")
            put("authuser", 0)
          }
        )
        .setReadTimeout(100_000)
        .setThrowExceptionOnExecuteError(true)
        .execute()
    } catch (e: UnknownHostException) {
      // We catch the error if it's from resolving the landing page.
      if (e.message != "developer.android.com") throw e
    }

    installation.ideaLog.waitForMatchingLine(".*Login succeeded.$", 3, TimeUnit.MINUTES)
  }

  private fun waitForPortInfo(ideaLog: LogFile): Int {
    val matchedResult =
      ideaLog.waitForMatchingLine(
        ".*Listening on port (\\d+): wait until all handlers are processed or error occurs.$",
        1,
        TimeUnit.MINUTES,
      )

    return matchedResult.group(1).toInt()
  }

  private fun waitForScopeInfo(ideaLog: LogFile): String {
    val matchedResult =
      ideaLog.waitForMatchingLine(".*Opened url is https://(.*).$", 1, TimeUnit.MINUTES)

    fun String.extractScope(): String {
      val parameters = mutableMapOf<String, String>()
      for (parameter in split("&").dropLastWhile { it.isEmpty() }) {
        val keyValue = parameter.split("=").dropLastWhile { it.isEmpty() }
        if (keyValue.size == 2) {
          parameters[keyValue[0]] = URLDecoder.decode(keyValue[1], "UTF-8")
        }
      }

      return parameters["scope"] ?: error("No scope found.")
    }

    return matchedResult.group(1).extractScope()
  }
}
