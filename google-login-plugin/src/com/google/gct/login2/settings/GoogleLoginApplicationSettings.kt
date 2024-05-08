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
import com.google.gson.Gson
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
   * Saves all oAuth data for the given [userEmail]. Tokens are stored as secrets under the hood.
   *
   * Note the existing associated oAuth data will be cleared up first.
   */
  fun saveAllOAuthDataByUser(
    userEmail: String,
    oAuthDataList: List<OAuthDataStore>,
    isStaleKey: Boolean = false,
  ) {
    clearStoredOAuthData(userEmail)

    if (oAuthDataList.isEmpty()) return

    val features = oAuthDataList.flatMap { it.allowedFeatures }.map { it.name }.toSet()

    val feature2RefreshToken: Map<String, String> =
      oAuthDataList
        .filterNot { it.refreshToken.isNullOrBlank() }
        .flatMap { oAuthDataStore ->
          oAuthDataStore.allowedFeatures.map { it.name to oAuthDataStore.refreshToken!! }
        }
        .toMap()

    // Save secrets (refresh tokens)
    secretStore.save(
      getRefreshTokenKey(userEmail, features, isStaleKey),
      Feature2Token(feature2RefreshToken).serialize(),
    )
    userEmail2FeaturesStore[userEmail] = features
  }

  /**
   * Saves incremental oAuth data. Tokens are stored as secrets under the hood.
   *
   * Consider using [saveAllOAuthDataByUser] is possible.
   */
  fun saveIncrementalOAuthData(oAuthData: OAuthDataStore) {
    val emailKey = oAuthData.userEmail

    val previouslySavedOAuthData = loadOAuthData()[oAuthData.userEmail] ?: emptyMap()
    val newOAuthData = previouslySavedOAuthData + oAuthData.allowedFeatures.map { it to oAuthData }

    saveAllOAuthDataByUser(emailKey, newOAuthData.values.toList())
  }

  /**
   * Returns feature to oAuth data mapping. Note even the stored token is the same, we still return
   * different objects. It's caller's responsibility to consolidate.
   */
  fun loadOAuthData(): Map<String, Map<LoginFeature, OAuthDataStore>> {
    return userEmail2FeaturesStore.mapValues { (user, features) ->
      val feature2Token: Feature2Token =
        Feature2Token.deserialize(
          secretStore.retrieve(getRefreshTokenKey(user))
            ?:
            // it's unfortunate we will need to load from the deprecated key pattern to avoid
            // logging out users.
            secretStore.retrieve(getRefreshTokenKey(user, features, isStaleKey = true))?.also {
              secretStore.save(getRefreshTokenKey(user), it)
              secretStore.clear(getRefreshTokenKey(user, features, isStaleKey = true))
            }
            ?: ""
        )

      features
        .mapNotNull {
          // It can be null if the associated plugin is turned off.
          LoginFeature.getExtensionByName(it)
        }
        .associateWith { loginFeature ->
          val refreshToken =
            feature2Token.value[loginFeature.name]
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
    secretStore.clear(getRefreshTokenKey(user))
    userEmail2FeaturesStore.remove(user)
  }

  /**
   * Clears oAuth data for all users.
   *
   * We also make sure the underlying secrets are cleared.
   */
  fun clearAllStoredOAuthData() {
    userEmail2FeaturesStore.onEach { (user, features) ->
      secretStore.clear(getRefreshTokenKey(user))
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
    fun getRefreshTokenKey(
      user: String,
      features: Set<String> = emptySet(),
      isStaleKey: Boolean = false,
    ): String {
      if (!isStaleKey) return "${user}_studio_google_login_refresh_token_key"

      // Remove isStaleKey related logic after next release.
      val feature = features.toSortedSet().joinToString(separator = "&")
      return "${user}_${feature}_refresh_token_key"
    }
  }

  class Feature2Token(val value: Map<String, String>) {
    fun serialize(): String {
      return Gson().toJson(value)
    }

    companion object {
      fun deserialize(string: String): Feature2Token {
        if (string.isEmpty()) return Feature2Token(emptyMap())

        val deserialized =
          try {
            Gson().fromJson(string, HashMap<String, String>()::class.java)
          } catch (e: RuntimeException) {
            thisLogger().warn("Error parsing $string: $e")
            emptyMap()
          }

        return Feature2Token(deserialized)
      }
    }
  }
}
