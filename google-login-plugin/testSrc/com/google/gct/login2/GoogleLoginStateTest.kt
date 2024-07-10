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

import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets
import com.google.common.collect.Range
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import com.intellij.testFramework.ProjectRule
import com.jetbrains.rd.generator.nova.fail
import org.junit.Rule
import org.junit.Test

class GoogleLoginStateTest {

  @get:Rule val projectRule = ProjectRule()

  @Test
  fun refreshTokenCalledWhenExpiryTimeLessThanBuffer() {
    val fakeSecrets =
      GoogleClientSecrets()
        .setInstalled(GoogleClientSecrets.Details().setClientSecret("secret").setClientId("foo"))

    val googleLoginState =
      GoogleLoginState(
        FakeTokenServerTransport(FakeTokenServerTransport.Mode.EXPIRE),
        fakeSecrets,
        FakeUiFacade(),
        FakeOAuthServer(),
        GoogleLoginApplicationSettings(),
        FakeGoogleAccountClient(),
      )

    googleLoginState.logIn(emptySet(), "")
    val credential = googleLoginState.getCredential() ?: fail("Credential not found")
    assertThat(credential.accessToken).isEqualTo("access_token")
    // Check if expiresInSeconds is in (0, 30]
    assertThat(credential.expiresInSeconds).isIn(Range.openClosed(0, 30))
    assertThat(googleLoginState.isLoggedIn()).isTrue()

    assertThat(googleLoginState.fetchAccessToken()).isEqualTo("refreshed_access_token")
  }
}
