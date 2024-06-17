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

import com.google.common.truth.Truth.assertThat
import com.google.wireless.android.sdk.stats.AndroidStudioEvent
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent

internal fun AndroidStudioEvent.checkStudioEvent(
  event: GoogleLoginPluginEvent.EventKind,
  features: GoogleLoginPluginEvent.LoginFeatures =
    GoogleLoginPluginEvent.LoginFeatures.getDefaultInstance(),
  type: GoogleLoginPluginEvent.LoginType = GoogleLoginPluginEvent.LoginType.UNKNOWN_TYPE,
) {
  assertThat(kind).isEqualTo(AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT)
  assertThat(googleLoginEvent.event).isEqualTo(event)
  assertThat(googleLoginEvent.features).isEqualTo(features)
  assertThat(googleLoginEvent.loginType).isEqualTo(type)
}

internal fun buildLoginFeatures(
  vararg feature: LoginFeature
): GoogleLoginPluginEvent.LoginFeatures {
  return GoogleLoginPluginEvent.LoginFeatures.newBuilder()
    .apply { addAllFeatures(feature.map { it.name }) }
    .build()
}
