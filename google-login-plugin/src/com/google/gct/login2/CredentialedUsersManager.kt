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
package com.google.gct.login2

import com.android.annotations.concurrency.Slow
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Manages credentialed users. */
internal class CredentialedUsersManager(
  private val settings: GoogleLoginApplicationSettings,
  private val accountClient: GoogleAccountClient,
) {
  private val lock = Any()

  private val allUsersFlow = MutableStateFlow<Map<String, CredentialedUser>>(emptyMap())
  private val activeUserFlow = MutableStateFlow<CredentialedUser?>(null)

  fun getAllUsersFlow(): StateFlow<Map<String, CredentialedUser>> =
    synchronized(lock) { allUsersFlow }

  fun getActiveUserFlow(): StateFlow<CredentialedUser?> = synchronized(lock) { activeUserFlow }

  /** Sets the active user by the given [userEmail]. */
  fun setActiveUser(userEmail: String) {
    synchronized(lock) {
      val user = allUsersFlow.value[userEmail]
      checkNotNull(user) { "$userEmail is not a logged in user." }
      activeUserFlow.value = user

      settings.saveActiveUser(userEmail)
    }
  }

  /** Adds a new user or updates the existing user. */
  @Slow
  fun addOrUpdateUser(loginState: GoogleLoginState) {
    while (true) {
      val allUsers = allUsersFlow.value
      val newAllUsers =
        allUsers.toMutableMap().apply {
          compute(loginState.email) { _, old ->
            old?.copy(
              feature2LoginStateMap =
                old.feature2LoginStateMap +
                  loginState.getAllowedFeatures().associateWith { loginState }
            ) ?: createUser(loginState)
          }
        }
      synchronized(lock) {
        if (allUsersFlow.value == allUsers) {
          allUsersFlow.value = newAllUsers
          return
        }
      }
    }
  }

  @Slow
  private fun createUser(loginState: GoogleLoginState): CredentialedUser {
    val userInfo = loginState.getCredential()?.let { accountClient.getUserInfo(it) }
    val image = userInfo?.let { accountClient.getUserPicture(it) }
    val email = loginState.email
    return CredentialedUser(
      fullName = userInfo?.name ?: loginState.email,
      givenName = userInfo?.givenName?.takeIf { it.isNotBlank() },
      picture = image,
      email = email,
      feature2LoginStateMap = loginState.getAllowedFeatures().associateWith { loginState },
    )
  }

  /**
   * Refreshes the user or no change if the given [userEmail] is not a logged-in user.
   *
   * Under the hood we clear up those invalidated "feature to logged-in state" mappings.
   */
  fun removeInvalidatedLogins(userEmail: String) {
    synchronized(lock) {
      allUsersFlow.value[userEmail] ?: return@synchronized

      allUsersFlow.update {
        it.toMutableMap().apply {
          computeIfPresent(userEmail) { _, user ->
            user.copy(
              feature2LoginStateMap =
                user.feature2LoginStateMap.filter { (_, state) -> state.isLoggedIn() }
            )
          }
        }
      }

      val newOAuthData =
        allUsersFlow.value[userEmail]?.getLoginStates()?.mapNotNull { it.makeOAuthDataStore() }
          ?: emptyList()

      settings.saveAllOAuthDataByUser(userEmail, newOAuthData)
      setActiveUser(userEmail)
    }
  }

  /**
   * Removes `userEmail` from the list of logged-in users.
   *
   * Note if the user is the active user, it's caller's responsibility to take more actions, e.g.
   * switch to another user.
   */
  fun removeUser(userEmail: String) {
    synchronized(lock) {
      allUsersFlow.update { it.toMutableMap().apply { remove(userEmail) } }
      activeUserFlow.update { if (it?.email == userEmail) null else it }

      settings.clearStoredOAuthData(userEmail)
      settings.clearActiveUserIfApplicable(userEmail)
    }
  }

  /** Removes all logged-in users. There is no active user after this. */
  fun removeAllUsers() {
    synchronized(lock) {
      allUsersFlow.value = emptyMap()
      activeUserFlow.value = null

      settings.clearAllStoredOAuthData()
      settings.clearActiveUser()
    }
  }
}
