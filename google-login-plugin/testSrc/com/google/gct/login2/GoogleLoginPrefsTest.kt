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

import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.common.OAuthData
import org.junit.Rule
import org.junit.Test

class GoogleLoginPrefsTest {

  @get:Rule val prefsRule = GoogleLoginPrefsRule()

  private val prefs: GoogleLoginPrefs
    get() = prefsRule.prefs

  @Test
  fun saveOAuthData_savesCredentials() {
    val data =
      OAuthData("test-access-token", "test-refresh-token", "foo@bar.com", sortedSetOf(), 100)
    prefs.saveOAuthData(data)

    val restored = prefs.loadOAuthData("foo@bar.com")

    // Current persistence doesn't save the access tokens, so we expect to have everything back
    // except for the access token & time
    val expected = data.copy(accessToken = null, accessTokenExpiryTime = 0)
    assertThat(restored).isEqualTo(expected)
  }

  @Test
  fun saveOAuthData_addsUser() {
    assertThat(prefs.getStoredUsers()).isEmpty()

    val data =
      OAuthData("test-access-token", "test-refresh-token", "foo@bar.com", sortedSetOf(), 100)
    prefs.saveOAuthData(data)

    assertThat(prefs.getStoredUsers()).containsExactly("foo@bar.com")
    prefs.saveOAuthData(data.copy(storedEmail = "user2@google.com"))

    assertThat(prefs.getStoredUsers()).containsExactly("foo@bar.com", "user2@google.com")
  }

  @Test
  fun saveActiveUser_canBeRestored() {
    assertThat(prefs.getActiveUser()).isNull()

    prefs.saveActiveUser("u1")
    assertThat(prefs.getActiveUser()).isEqualTo("u1")
  }

  @Test
  fun saveActiveUser_savesLastActiveUser() {
    assertThat(prefs.getActiveUser()).isNull()

    prefs.saveActiveUser("u1")
    prefs.saveActiveUser("u2")
    assertThat(prefs.getActiveUser()).isEqualTo("u2")
  }
}
