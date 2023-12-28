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

import com.google.api.services.oauth2.model.Userinfo
import com.google.gct.login2.common.AuthorizationCodeHolder
import com.google.gct.login2.common.UiFacade

class FakeUiFacade(
  private val oAuthServer: FakeOAuthServer? = null,
  private val client: FakeGoogleAccountClient? = null,
) : UiFacade {
  private val authorizationCodeHolder = AuthorizationCodeHolder("code", "url", "code_verifier")

  override fun obtainAuthorizationCode(
    scopes: MutableCollection<String>,
    preferredUser: String?,
  ): AuthorizationCodeHolder {
    if (preferredUser != null) {
      oAuthServer?.userInfoResponse =
        (oAuthServer?.userInfoResponse ?: Userinfo()).setEmail(preferredUser)
      client?.userInfo = (client?.userInfo ?: Userinfo()).setEmail(preferredUser)
    }
    return authorizationCodeHolder
  }

  override fun showErrorDialog(title: String?, message: String?) = Unit

  override fun stop() = Unit
}
