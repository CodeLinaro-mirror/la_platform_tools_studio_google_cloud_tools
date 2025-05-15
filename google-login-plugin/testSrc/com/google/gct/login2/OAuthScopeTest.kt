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

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class OAuthScopeTest {

  @Test
  fun testToText() {
    var scopes = listOf(OAuthScope.Email)
    assertThat(scopes.toText()).isEqualTo("1 scope")

    scopes = listOf(OAuthScope.Email, OAuthScope.Profile)
    assertThat(scopes.toText()).isEqualTo("2 scopes")
  }

  @Test
  fun test1pScopeFilteredFromToText() {
    val scopes = listOf(OAuthScope.Email, OAuthScope.Notifications)

    assertThat(scopes.toText()).isEqualTo("1 scope")
  }

  @Test(expected = IllegalStateException::class)
  fun testGetDescriptionFor1PScopeThrows() {
    OAuthScope.Notifications.description
  }
}
