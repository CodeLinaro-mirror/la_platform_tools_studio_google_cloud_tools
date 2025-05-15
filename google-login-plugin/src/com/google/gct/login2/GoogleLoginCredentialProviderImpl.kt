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

import com.android.tools.idea.flags.StudioFlags
import com.android.tools.idea.login.GoogleLoginCredentialProvider
import com.google.api.client.auth.oauth2.Credential
import com.google.api.client.auth.oauth2.TokenResponse
import java.io.StringWriter

class GoogleLoginCredentialProviderImpl : GoogleLoginCredentialProvider {
  override fun getGeminiAccessTokenAsJson(): String? {
    return getCredential()?.let { credential ->
      val sw = StringWriter()
      credential.jsonFactory.createJsonGenerator(sw).use { jsonGenerator ->
        jsonGenerator.serialize(
          TokenResponse().apply {
            accessToken = credential.accessToken
            expiresInSeconds = credential.expiresInSeconds
          }
        )
      }
      sw.toString()
    }
  }

  override fun isUserLoggedIntoGemini(): Boolean {
    val feature = getLoginFeature() ?: return false
    return feature.isLoggedIn()
  }

  private fun getCredential(): Credential? {
    val feature = getLoginFeature() ?: return null
    if (!feature.isLoggedIn()) {
      return null
    }

    return feature.credential()?.also { it.refreshToken() }
  }

  private fun getLoginFeature(): LoginFeature? {
    val loginFeatureId =
      if (StudioFlags.STUDIOBOT_SUPPORT_GIAS_ENTERPRISE.get()) {
        // Note: this is from com.android.studio.ml.GiasLoginFeature.
        "GiAS"
      } else {
        // Note: this is from com.android.studio.ml.StudioBotLoginFeature.
        "Gemini"
      }
    return LoginFeature.getExtensionByKey(loginFeatureId)
  }
}
