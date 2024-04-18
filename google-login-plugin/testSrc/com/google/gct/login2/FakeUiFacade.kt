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

import com.google.api.client.auth.oauth2.Credential
import com.google.gct.login2.common.AuthorizationCodeHolder
import com.google.gct.login2.common.LoginCallbackHandler
import com.google.gct.login2.common.UiFacade
import com.intellij.openapi.diagnostic.thisLogger
import java.io.IOException

class FakeUiFacade : UiFacade {
  override fun interactWithBrowser(
    scopes: Collection<String>,
    preferredUser: String?,
    featureHandlers: List<LoginCallbackHandler>,
    authorizationCodeCallback: (AuthorizationCodeHolder) -> Credential?,
  ): Boolean {
    try {
      authorizationCodeCallback(AuthorizationCodeHolder("code", "url", "code_verifier"))
    } catch (e: IOException) {
      showErrorDialog(
        "Error while signing in",
        "An error occurred while trying to sign in: " + e.message,
      )
      thisLogger().warn("Could not sign in", e)
      return false
    }
    return true
  }

  override fun showErrorDialog(title: String, message: String) = Unit

  override fun askYesOrNo(title: String, message: String) = true

  override fun stop() = Unit
}
