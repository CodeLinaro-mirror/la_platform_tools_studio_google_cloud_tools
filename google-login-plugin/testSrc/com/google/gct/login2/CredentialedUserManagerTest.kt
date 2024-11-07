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

import com.android.tools.idea.concurrency.executeOnPooledThread
import com.google.api.client.auth.oauth2.Credential
import com.google.api.services.oauth2.model.Userinfo
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import com.intellij.testFramework.ApplicationRule
import java.util.concurrent.Semaphore
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

private const val USER1 = "user1"
private const val USER2 = "user2"
private const val USER3 = "user3"

class CredentialedUserManagerTest {
  @get:Rule val applicationRule = ApplicationRule()

  private lateinit var manager: CredentialedUsersManager
  private val transport = FakeTokenServerTransport()
  private val accountClient = FakeGoogleAccountClient(transport)

  @Before
  fun setUp() {
    manager = CredentialedUsersManager(GoogleLoginApplicationSettings(), accountClient)
  }

  private fun getUser(userString: String): CredentialedUser {
    return manager.getAllUsersFlow().value[userString]!!
  }

  private fun getUsers(): Map<String, CredentialedUser> {
    return manager.getAllUsersFlow().value
  }

  private fun getActiveUser() = manager.getActiveUserFlow().value

  private fun createPlaceHolderUser(
    userString: String,
    vararg features: LoginFeature = arrayOf(),
  ): GoogleLoginState {
    val state = mock<GoogleLoginState>()
    whenever(state.email).thenReturn(userString)
    whenever(state.getAllowedFeatures()).thenReturn(features.toSet())
    whenever(state.getCredential()).thenReturn(mock())
    return state
  }

  @Test
  fun testAddUser(): Unit = runBlocking {
    manager.addOrUpdateUser(createPlaceHolderUser(USER1))
    manager.addOrUpdateUser(createPlaceHolderUser(USER2))

    val allUsers: Map<String, CredentialedUser> = getUsers()
    assertThat(allUsers.keys).containsExactly(USER1, USER2)
  }

  @Test
  fun testAddUserDoesntBlock() {
    // Lock required to call getUserInfo, which happens when a new user is added.
    // Starts at 2, so we can add the initial two users.
    val userInfoLock = Semaphore(2)

    // Lock indicating that the third user has been added, and the final check can happen.
    val completedLock = Semaphore(0)

    // Lock for when all three getUserInfo calls have started, so we can try the simultaneous
    // remove.
    val startedLock = Semaphore(-2)

    val accountClient =
      object : GoogleAccountClient {
        override fun getUserPicture(userInfo: Userinfo) = null

        override fun getUserInfo(credential: Credential): Userinfo? {
          startedLock.release()
          userInfoLock.acquire()
          return null
        }
      }
    val manager = CredentialedUsersManager(GoogleLoginApplicationSettings(), accountClient)
    // Add the initial data
    manager.addOrUpdateUser(createPlaceHolderUser(USER1))
    manager.addOrUpdateUser(createPlaceHolderUser(USER2))

    // Async add another user, which will block until userInfoLock is released
    executeOnPooledThread {
      manager.addOrUpdateUser(createPlaceHolderUser(USER3))
      completedLock.release()
    }
    startedLock.acquire()
    // remove a user at the same time the add above is blocked
    manager.removeUser(USER2)
    // Allow the add to continue. Note two permits are required: the get will run twice,
    // since the first one won't be used due to the user list getting changed in the middle
    // but the remove above.
    userInfoLock.release(2)
    completedLock.acquire()

    val allUsers: Map<String, CredentialedUser> = manager.getAllUsersFlow().value
    assertThat(allUsers.keys).containsExactly(USER1, USER3)
  }

  @Test
  fun testUpdateUser(): Unit = runBlocking {
    val feature1 = mock<LoginFeature>()
    val feature2 = mock<LoginFeature>()

    val loginState1 = createPlaceHolderUser(USER1, feature1)
    val loginState2 = createPlaceHolderUser(USER1, feature2)

    transport.email = USER1
    manager.addOrUpdateUser(createPlaceHolderUser(USER1))
    manager.addOrUpdateUser(loginState1)
    with(getUser(USER1)) {
      checkNotNull(this)
      assertThat(email).isEqualTo(USER1)
      assertThat(feature2LoginStateMap).containsExactly(feature1, loginState1)
    }

    transport.email = USER2
    manager.addOrUpdateUser(loginState2)
    with(getUser(USER1)) {
      checkNotNull(this)
      assertThat(email).isEqualTo(USER1)
      assertThat(feature2LoginStateMap)
        .containsExactly(feature1, loginState1, feature2, loginState2)
    }
  }

  @Test
  fun testGetAllUsers(): Unit = runBlocking {
    assertThat(getUsers()).isEmpty()
    manager.addOrUpdateUser(createPlaceHolderUser(USER1))
    assertThat(getUsers().entries.size).isEqualTo(1)
    manager.addOrUpdateUser(createPlaceHolderUser(USER2))
    manager.addOrUpdateUser(createPlaceHolderUser(USER3))
    assertThat(getUsers().entries.size).isEqualTo(3)

    manager.removeUser(USER1)
    assertThat(getUsers().entries.size).isEqualTo(2)
  }

  @Test
  fun testRemoveUser(): Unit = runBlocking {
    manager.removeUser(USER1)

    manager.addOrUpdateUser(createPlaceHolderUser(USER1))
    manager.addOrUpdateUser(createPlaceHolderUser(USER2))

    manager.removeUser(USER2)
    assertThat(getUsers().keys).containsExactly(USER1)
  }

  @Test
  fun testSetActiveUser(): Unit = runBlocking {
    transport.email = USER1
    manager.addOrUpdateUser(createPlaceHolderUser(USER1))
    manager.setActiveUser(USER1)
    assertThat(getActiveUser()?.email).isEqualTo(USER1)

    var exceptionThrown = false
    try {
      manager.setActiveUser("noUser")
    } catch (ex: IllegalStateException) {
      exceptionThrown = true
    }
    assertThat(exceptionThrown).isTrue()
    assertThat(getActiveUser()?.email).isEqualTo(USER1)
  }

  @Test
  fun testRemoveAllUsers(): Unit = runBlocking {
    manager.addOrUpdateUser(createPlaceHolderUser(USER1))
    manager.removeAllUsers()
    assertThat(getUsers()).isEmpty()
    assertThat(getActiveUser()).isNull()

    manager.addOrUpdateUser(createPlaceHolderUser(USER1))
    manager.addOrUpdateUser(createPlaceHolderUser(USER2))
    manager.addOrUpdateUser(createPlaceHolderUser(USER3))
    manager.removeAllUsers()
    assertThat(getUsers()).isEmpty()
    assertThat(getActiveUser()).isNull()
  }

  @Test
  fun testRefreshUsers(): Unit = runBlocking {
    val feature1 = mock<LoginFeature>()
    val feature2 = mock<LoginFeature>()

    val loginState1 = createPlaceHolderUser(USER1, feature1)
    whenever(loginState1.isLoggedIn()).thenReturn(false)

    val loginState2 = createPlaceHolderUser(USER1, feature2)
    whenever(loginState2.isLoggedIn()).thenReturn(true)

    manager.addOrUpdateUser(loginState1)
    manager.addOrUpdateUser(loginState2)

    assertThat(getUser(USER1).feature2LoginStateMap)
      .containsExactly(feature1, loginState1, feature2, loginState2)

    manager.removeInvalidatedLogins(USER1)
    assertThat(getUser(USER1).feature2LoginStateMap).containsExactly(feature2, loginState2)
  }
}
