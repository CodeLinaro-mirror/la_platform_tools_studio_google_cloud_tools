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

import com.google.api.client.json.webtoken.JsonWebSignature
import com.google.api.client.json.webtoken.JsonWebToken
import com.google.common.truth.Truth.assertThat
import com.google.gson.Gson
import com.google.wireless.android.sdk.stats.AndroidStudioEvent
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal fun AndroidStudioEvent.checkStudioEvent(
  event: GoogleLoginPluginEvent.EventKind,
  features: GoogleLoginPluginEvent.LoginFeatures =
    GoogleLoginPluginEvent.LoginFeatures.getDefaultInstance(),
  type: GoogleLoginPluginEvent.LoginType = GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
  userCount: Int? = null, // null -> don't check
) {
  assertThat(kind).isEqualTo(AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT)
  assertThat(googleLoginEvent.event).isEqualTo(event)
  assertThat(googleLoginEvent.features).isEqualTo(features)
  assertThat(googleLoginEvent.loginType).isEqualTo(type)
  userCount?.let { assertThat(googleLoginEvent.totalUserCount).isEqualTo(it) }
}

internal fun buildLoginFeatures(
  vararg feature: LoginFeature
): GoogleLoginPluginEvent.LoginFeatures {
  return GoogleLoginPluginEvent.LoginFeatures.newBuilder()
    .apply { addAllFeatures(feature.map { it.key }) }
    .build()
}

/**
 * Creates a simple JWT ID token to be used in a credential response. Currently very limited: expand
 * as needed.
 */
@OptIn(ExperimentalEncodingApi::class)
internal fun createJwtIdToken(email: String): String {
  val jwtHeader =
    Base64.Default.UrlSafe.encode(
      Gson().toJson(JsonWebSignature.Header().setAlgorithm("null")).encodeToByteArray()
    )
  val jwtPayload =
    Base64.Default.UrlSafe.encode(
      Gson().toJson(JsonWebToken.Payload().set("email", email)).encodeToByteArray()
    )
  return "$jwtHeader.$jwtPayload."
}
