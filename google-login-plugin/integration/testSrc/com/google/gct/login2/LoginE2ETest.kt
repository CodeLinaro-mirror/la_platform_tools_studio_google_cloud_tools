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

import com.android.tools.asdriver.tests.AndroidSystem
import com.android.tools.asdriver.tests.ComponentMatchersBuilder
import com.google.api.client.http.GenericUrl
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.common.truth.Truth.assertThat
import com.intellij.execution.util.ExecUtil
import com.intellij.openapi.util.SystemInfo
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URLDecoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class LoginE2ETest {
  @get:Rule val system = AndroidSystem.standard()

  private val install
    get() = system.installation

  private val ignoredProcessList = mutableListOf<Process>()

  @Before
  fun setUp() {
    if (SystemInfo.isWindows) {
      ignoredProcessList.addAll(listProcesses())
    }
  }

  @After
  fun tearDown() {
    if (SystemInfo.isWindows) {
      // We eventually fall back to opening the specified URL in the default web browser -- a new
      // process is started to run "cmd.exe /c start url"
      // (see BrowserLauncherAppless#openWithDefaultBrowserCommand) and unfortunately there's some
      // unknown error under testing environment and this process is left not terminated properly.
      //
      // So we explicitly kill the process to make sure that the test will pass in the end.

      val targetList =
        listProcesses()
          .filterNot { ignoredProcessList.contains(it) }
          .filter { it.cmd == ExecUtil.windowsShellName }

      targetList.forEach { it.kill() }
    }
  }

  @Test
  fun `log in`() {
    TestOAuthServer().use { oAuthServer ->
      install.addVmOption("-Doauth.use.local.server.for.test=${oAuthServer.getOrigin()}")

      install.addVmOption("-Dgoogle.login.enabled=true")
      install.addVmOption("-Dgoogle.login.combined.login.enabled=true")
      install.addVmOption("-Dfirebasetestlab.direct.access.create.project=false")

      system.runStudioWithoutProject().use { studio ->
        studio.waitForComponentByClass("FlatWelcomeFrame")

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
        val scope = waitForScopeInfo()
        assertThat(scope.split(" "))
          .containsExactly(
            "https://www.googleapis.com/auth/firebase",
            "https://www.googleapis.com/auth/cloud-platform",
            "https://www.googleapis.com/auth/aida",
            "https://www.googleapis.com/auth/userinfo.email",
          )

        val port = waitForPortInfo()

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

        install.ideaLog.waitForMatchingLine(".*Login succeeded.$", 3, TimeUnit.MINUTES)
      }
    }
  }

  private fun waitForPortInfo(): Int {
    val matchedResult =
      install.ideaLog.waitForMatchingLine(
        ".*Listening on port (\\d+): wait until all handlers are processed or error occurs.$",
        1,
        TimeUnit.MINUTES,
      )

    return matchedResult.group(1).toInt()
  }

  private fun waitForScopeInfo(): String {
    val matchedResult =
      install.ideaLog.waitForMatchingLine(".*Opened url is https://(.*).$", 1, TimeUnit.MINUTES)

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

data class Process(val pid: String, val cmd: String) {
  fun kill(): Boolean {
    return try {
      val killProcess = ProcessBuilder("taskkill", "/F", "/PID", pid).start()
      killProcess.waitFor()
      println("Killed the process $this.")

      true
    } catch (e: Exception) {
      println("Error killing the process $this: ${e.message}")
      false
    }
  }
}

private fun listProcesses(): List<Process> {
  val processes = mutableListOf<Process>()
  try {
    // Get the list of running processes (same as your killProcessByCmd function)
    val tasklistProcess = ProcessBuilder("tasklist").start()
    val reader = BufferedReader(InputStreamReader(tasklistProcess.inputStream))

    var line: String?
    while (reader.readLine().also { line = it } != null) {
      // Skip header lines (they don't contain process info)
      if (line!!.startsWith("Image Name") || line!!.startsWith("=")) continue

      // Extract PID and command name
      val parts = line!!.split("\\s+".toRegex())
      if (parts.size >= 2) {
        val pid = parts[1]
        val cmd = parts[0]
        processes.add(Process(pid, cmd))
      }
    }
  } catch (e: Exception) {
    println("Error listing processes: ${e.message}")
  }
  return processes
}
