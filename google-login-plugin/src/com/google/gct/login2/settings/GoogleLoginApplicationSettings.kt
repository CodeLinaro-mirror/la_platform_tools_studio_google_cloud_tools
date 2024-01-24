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
package com.google.gct.login2.settings

import com.google.gct.login2.LoginFeature
import com.google.gct.login2.common.OAuthDataStore
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.util.xmlb.XmlSerializerUtil

@Service(Service.Level.APP)
@State(
  name = "GoogleLoginApplicationSettings",
  storages = [Storage("googleLoginApplicationSettings.xml")],
)
class GoogleLoginApplicationSettings(
  private val secretStore: GoogleLoginSecretStore = GoogleLoginSecretStore()
) : PersistentStateComponent<GoogleLoginApplicationSettings> {
  var userEmail2FeaturesStore = mutableMapOf<String, Set<String>>()
  var activeUser: String? = null

  override fun getState(): GoogleLoginApplicationSettings = this

  override fun loadState(state: GoogleLoginApplicationSettings) {
    XmlSerializerUtil.copyBean(state, this)
  }

  /**
   * Saves oAuth data. Note it's always adding up or replacing the existing data.
   *
   * We also make sure tokens are stored as secrets.
   */
  fun saveOAuthData(oAuthData: OAuthDataStore) {
    val emailKey = oAuthData.userEmail
    val existingFeatures = userEmail2FeaturesStore[emailKey] ?: emptySet()

    // Save secrets (refresh tokens)
    oAuthData.allowedFeatures.forEach { feature ->
      val secret = oAuthData.refreshToken ?: return@forEach
      secretStore.save(getRefreshTokenKey(emailKey, feature.name), secret)
    }

    userEmail2FeaturesStore[emailKey] = existingFeatures + oAuthData.allowedFeatures.map { it.name }
  }

  /**
   * Returns feature to oAuth data mapping. Note even the stored token is the same, we still return
   * different objects. It's caller's responsibility to consolidate.
   */
  fun loadOAuthData(): Map<String, Map<LoginFeature, OAuthDataStore>> {
    return userEmail2FeaturesStore.mapValues { (user, features) ->
      features
        .mapNotNull {
          // It can be null if the associated plugin is turned off.
          LoginFeature.getExtensionByName(it)
        }
        .associateWith { loginFeature ->
          val refreshToken =
            secretStore.retrieve(getRefreshTokenKey(user, loginFeature.name))
              ?: run {
                thisLogger()
                  .warn(
                    "No refresh token found for $user and specific feature: ${loginFeature.name}."
                  )
                null
              }

          val oAuthDataStore =
            OAuthDataStore(
              userEmail = user,
              refreshToken = refreshToken,
              allowedFeatures = setOf(loginFeature),
            )

          oAuthDataStore
        }
    }
  }

  /**
   * Clears oAuth data for [user].
   *
   * We also make sure the underlying secrets are cleared.
   */
  fun clearStoredOAuthData(user: String) {
    userEmail2FeaturesStore[user]?.onEach { feature ->
      secretStore.clear(getRefreshTokenKey(user, feature))
    }

    userEmail2FeaturesStore.remove(user)
  }

  /**
   * Clears oAuth data for all users.
   *
   * We also make sure the underlying secrets are cleared.
   */
  fun clearAllStoredOAuthData() {
    userEmail2FeaturesStore.onEach { (user, features) ->
      features.onEach { feature -> secretStore.clear(getRefreshTokenKey(user, feature)) }
    }

    userEmail2FeaturesStore.clear()
  }

  fun saveActiveUser(user: String) {
    activeUser = user
  }

  fun loadActiveUser(): String? {
    return activeUser
  }

  fun clearActiveUserIfApplicable(email: String?) {
    if (email == activeUser) activeUser = null
  }

  fun clearActiveUser() {
    activeUser = null
  }

  companion object {
    fun getRefreshTokenKey(user: String, feature: String): String {
      return "${user}_${feature}_refresh_token_key"
    }
  }
}
