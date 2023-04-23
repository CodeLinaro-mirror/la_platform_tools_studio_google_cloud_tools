/*
 * Copyright (C) 2014 The Android Open Source Project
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
package com.google.gct.login

import com.google.common.base.Joiner
import com.google.common.base.Splitter
import com.google.common.collect.Streams
import com.google.gct.login.common.OAuthData
import com.intellij.openapi.diagnostic.Logger
import java.util.SortedSet
import java.util.TreeSet
import java.util.prefs.BackingStoreException
import java.util.prefs.Preferences

/**
 * The class responsible for storing the active user's [OAuthData] object persistently, retrieving
 * it, and clearing it. Only the active user's data is managed at any given time.
 */
// TODO: see if PersistentStateComponent is a better way to store settings
class GoogleLoginPrefs {
  companion object {
    // Delimiter for the list of scopes.
    private const val DELIMITER = " "

    private const val OAUTH_DATA_EMAIL_KEY = "credentials_email"
    private const val OAUTH_DATA_REFRESH_TOKEN_KEY = "credentials_refresh_token"
    private const val OAUTH_SCOPES_KEY = "oauth_scopes"
    private const val USERS = "all_users"
    private const val ACTIVE_USER = "active_user"
    private val LOG = Logger.getInstance(GoogleLoginPrefs::class.java)
    private val emptyOAuthData = OAuthData(null, null, null, TreeSet(), 0)

    /**
     * Stores the specified [OAuthData] object for the active user persistently.
     *
     * @param credentials the specified `Credentials object`
     */
    fun saveOAuthData(credentials: OAuthData) {
      val userEmail = credentials.storedEmail ?: return
      userPrefs.put(
        getCustomUserKey(OAUTH_DATA_REFRESH_TOKEN_KEY, userEmail),
        credentials.refreshToken
      )

      // we save the scopes so that if the user updates the plugin and the
      // scopes change, we can force the plugin to log out.
      userPrefs.put(
        getCustomUserKey(OAUTH_SCOPES_KEY, userEmail),
        Joiner.on(DELIMITER).join(credentials.storedScopes)
      )

      userPrefs.put(getCustomUserKey(OAUTH_DATA_EMAIL_KEY, userEmail), userEmail)
      addUser(credentials.storedEmail)
      flushPrefs(userPrefs)
    }

    /**
     * Retrieves the persistently stored [OAuthData] object for the active user, if any.
     *
     * @return the persistently stored `OAuthData` object for the active user if it exists or an
     *   `OAuthData` object all of whose getters return `null` .
     */
    fun loadOAuthData(activeUser: CredentialedUser?): OAuthData {
      if (activeUser == null) {
        return emptyOAuthData
      }
      val refreshToken = userPrefs[getCustomUserKey(OAUTH_DATA_REFRESH_TOKEN_KEY, activeUser), null]
      val storedEmail = userPrefs[getCustomUserKey(OAUTH_DATA_EMAIL_KEY, activeUser), null]
      val storedScopesString = userPrefs[getCustomUserKey(OAUTH_SCOPES_KEY, activeUser), ""]

      val storedScopes: SortedSet<String> =
        storedScopesString.split(DELIMITER).asSequence().filter { it.isNotBlank() }.toSortedSet()
      return OAuthData(null, refreshToken, storedEmail, storedScopes, 0)
    }

    /** Clears the persistently stored [OAuthData] object for the active user, if any. */
    fun clearStoredOAuthData(activeUser: CredentialedUser?) {
      if (activeUser == null) {
        return
      }

      userPrefs.remove(getCustomUserKey(OAUTH_DATA_REFRESH_TOKEN_KEY, activeUser))
      userPrefs.remove(getCustomUserKey(OAUTH_DATA_EMAIL_KEY, activeUser))
      userPrefs.remove(getCustomUserKey(OAUTH_SCOPES_KEY, activeUser))
      removeUser(activeUser.email)
      flushPrefs(userPrefs)
    }

    /**
     * Retrieves the persistently stored list of users.
     *
     * @return the stored list of users.
     */
    fun getStoredUsers(): List<String> {
      return userPrefs[USERS, ""].split(DELIMITER).filter { it.isNotBlank() }.toList()
    }

    /**
     * Stores `user` as the active user.
     *
     * @param user The user to be stored as active.
     */
    @JvmStatic
    fun saveActiveUser(user: String) {
      userPrefs.put(ACTIVE_USER, user)
      flushPrefs(userPrefs)
    }

    /** Clears the persistently stored active user. */
    @JvmStatic
    fun removeActiveUser() {
      userPrefs.remove(ACTIVE_USER)
      flushPrefs(userPrefs)
    }

    /** Clears all persistently stored users. There is no active user after this. */
    @JvmStatic
    fun removeAllUsers() {
      userPrefs.remove(USERS)
      userPrefs.remove(ACTIVE_USER)
      flushPrefs(userPrefs)
    }

    /**
     * Retrieves the persistently stored active user.
     *
     * @return the stored active user.
     */
    fun getActiveUser(): String? {
      val activeUser = userPrefs[ACTIVE_USER, null]
      return if (activeUser == null || activeUser.isEmpty()) {
        null
      } else activeUser
    }

    private fun flushPrefs(prefs: Preferences) {
      try {
        prefs.flush()
      } catch (e: BackingStoreException) {
        LOG.error("Could not flush preferences while saving login credentials", e)
      }
    }

    private val userPrefs = Preferences.userRoot().node("/com/google/gct/login")

    private fun getCustomUserKey(key: String, activeUser: CredentialedUser) =
      key + "_" + activeUser.email

    private fun getCustomUserKey(key: String, userEmail: String?): String {
      return if (userEmail == null) {
        key
      } else key + "_" + userEmail
    }

    private fun addUser(user: String?) {
      val currentUsers = userPrefs[USERS, null]
      if (currentUsers == null) {
        userPrefs.put(USERS, user)
        return
      }

      val users = Splitter.on(DELIMITER).omitEmptyStrings().split(currentUsers)
      if (Streams.stream(users).anyMatch { anObject: String? -> user.equals(anObject) }) {
        return
      }

      userPrefs.put(USERS, Joiner.on(DELIMITER).join(currentUsers, user))
      flushPrefs(userPrefs)
    }

    private fun removeUser(user: String) {
      val currentUsers =
        userPrefs[USERS, ""].split(DELIMITER).filter { it.isNotBlank() }.toMutableList()
      currentUsers.remove(user)
      userPrefs.put(USERS, Joiner.on(DELIMITER).join(currentUsers))
    }
  }
}
