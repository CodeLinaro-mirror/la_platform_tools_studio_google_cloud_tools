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

import com.google.gct.login.GoogleLoginPrefs
import com.google.gct.login.common.OAuthData
import com.google.gct.login2.common.OAuthDataStore

/**
 * Returns previously saved OAuth data from the legacy login flow.
 *
 * This ensures a smooth migration experience from the legacy login to our new login.
 */
fun restoreOAuthDataFromV1(
  loginPrefs: GoogleLoginPrefs
): Map<String, Map<LoginFeature, OAuthDataStore>> {
  val restored = loginPrefs.extractOAuthData()

  // We simply delete the old credentials at this point to prevent future incorrect data migrations.
  loginPrefs.removeAllUsers()
  return restored
}

private fun GoogleLoginPrefs.extractOAuthData(): Map<String, Map<LoginFeature, OAuthDataStore>> {
  val allUsers = getStoredUsers()

  return allUsers
    .mapNotNull { user ->
      val oAuthDataStore = loadOAuthData(user).toOAuthDataStore() ?: return@mapNotNull null
      val map =
        oAuthDataStore.allowedFeatures.associateWith {
          oAuthDataStore.copy(allowedFeatures = setOf(it))
        }

      user to map
    }
    .toMap()
}

private fun OAuthData.toOAuthDataStore(): OAuthDataStore? {
  storedEmail ?: return null

  return OAuthDataStore(
    userEmail = storedEmail,
    refreshToken = refreshToken,
    allowedFeatures = extractFeatures(storedScopes),
  )
}

private fun extractFeatures(scopeSet: Set<String>): Set<LoginFeature> {
  return LoginFeature.EP_NAME.extensionList
    .filter { loginFeature -> scopeSet.containsAll(loginFeature.oAuthScopes.map { it.scope }) }
    .toSet()
}
