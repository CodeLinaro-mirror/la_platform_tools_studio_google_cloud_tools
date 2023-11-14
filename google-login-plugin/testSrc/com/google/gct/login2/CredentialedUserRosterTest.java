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
package com.google.gct.login2;

import static com.google.common.truth.Truth.assertThat;

import com.google.gct.login.CredentialedUser;
import com.google.gct.login.CredentialedUserRoster;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 *  Tests for {@link CredentialedUserRoster}
 */
public class CredentialedUserRosterTest {
  private CredentialedUserRoster users;
  CredentialedUser user1;
  CredentialedUser user2;
  CredentialedUser user3;

  @Before
  public void setUp() {
    users = new CredentialedUserRoster();
    user1 = new CredentialedUser("user1");
    user2 = new CredentialedUser("user2");
    user3 = new CredentialedUser("user3");
  }

  @After
  public void tearDown() {
    users = null;
    user1 = null;
    user2 = null;
    user3 = null;
  }

  /**
   * Tests that {@link CredentialedUserRoster#addUser(CredentialedUser)}
   * stores the proper users and currently manages the active user.
   */
  @Test
  public void testAddUser() {
    users.addUser(user1);
    assertThat(user1.email).isEqualTo(users.getActiveUser().email);

    users.addUser(user2);
    assertThat(user2.email).isEqualTo(users.getActiveUser().email);
    assertThat(user2.isActive).isTrue();
    assertThat(user1.isActive).isFalse();

    Map<String, CredentialedUser> allUsers = users.getAllUsers();
    assertThat(allUsers.size()).isEqualTo(2);
    assertThat(allUsers.get(user1.email)).isNotNull();
    assertThat(allUsers.get(user2.email)).isNotNull();
  }

  /**
   * Tests that {@link CredentialedUserRoster#getActiveUser()}
   * properly manages the active user so that the active user is either the last
   * added user or the user that has explicitly requested to be active.
   */
  @Test
  public void testGetActiveUser() {
    assertThat(users.getActiveUser()).isNull();

    users.addUser(user1);
    assertThat(users.getActiveUser()).isNotNull();
    assertThat(user1.email).isEqualTo(users.getActiveUser().email);

    users.addUser(user2);
    assertThat(user2.email).isEqualTo(users.getActiveUser().email);

    users.addUser(user3);
    assertThat(user3.email).isEqualTo(users.getActiveUser().email);

    users.removeUser(user2.email);
    assertThat(users.getActiveUser().email).isEqualTo("user3");

    users.removeUser(users.getActiveUser().email);
    assertThat(users.getActiveUser()).isNull();

    boolean exceptionThrown = false;
    try{
      users.setActiveUser(user2.email);
    }
    catch (IllegalArgumentException ex) {
      exceptionThrown = true;
    }
    assertThat(exceptionThrown).isTrue();

    users.setActiveUser(user1.email);
    assertThat(user1.isActive).isTrue();
  }

  /**
   * Tests that {@link CredentialedUserRoster#getAllUsers()}.
   */
  @Test
  public void testGetAllUsers() {
    assertThat(users.getAllUsers()).isEmpty();

    users.addUser(user1);
    assertThat(users.getAllUsers().size()).isEqualTo(1);

    users.addUser(user2);
    users.addUser(user3);
    assertThat(users.getAllUsers().size()).isEqualTo(3);

    users.addUser(user3);

    assertThat(users.removeUser(user1.email)).isTrue();
    assertThat(users.getAllUsers().size()).isEqualTo(2);
  }

  /**
   * Tests {@link CredentialedUserRoster#removeActiveUser()}
   */
  @Test
  public void testRemoveActiveUser() {
    assertThat(users.getActiveUser()).isNull();

    users.addUser(user1);
    assertThat(users.getActiveUser().email).isEqualTo(user1.email);

    users.removeActiveUser();
    assertThat(users.getActiveUser()).isNull();
    assertThat(user1.isActive).isFalse();

    users.addUser(user2);
    users.addUser(user3);
    assertThat(users.getActiveUser().email).isEqualTo(user3.email);

    users.removeActiveUser();
    assertThat(users.getActiveUser()).isNull();
    assertThat(user3.isActive).isFalse();
  }

  /**
   * Tests {@link CredentialedUserRoster#removeUser(String)}
   */
  @Test
  public void testRemoveUser() {
    assertThat(users.removeUser(user1.email)).isFalse();

    users.addUser(user1);
    users.addUser(user2);
    assertThat(users.getActiveUser().email).isEqualTo(user2.email);

    assertThat(users.removeUser(user2.email)).isTrue();
    assertThat(users.getAllUsers().size()).isEqualTo(1);
    assertThat(users.getActiveUser()).isNull();
  }

  /**
   * Tests {@link CredentialedUserRoster#setActiveUser(String)}
   */
  @Test
  public void testSetActiveUser() {
    users.addUser(user1);
    users.addUser(user2);
    users.addUser(user3);

    assertThat(users.getActiveUser().email).isEqualTo(user3.email);
    users.setActiveUser(user1.email);
    assertThat(users.getActiveUser().email).isEqualTo(user1.email);

    boolean exceptionThrown = false;
    try{
      users.setActiveUser("noUser");
    } catch (IllegalArgumentException ex) {
      exceptionThrown = true;
    }
    assertThat(exceptionThrown).isTrue();
    assertThat(user1.isActive).isTrue();
  }

  /**
   * Tests {@link CredentialedUserRoster#removeAllUsers()}
   */
  @Test
  public void testRemoveAllUsers() {
    users.addUser(user1);
    users.removeAllUsers();
    assertThat(users.getAllUsers()).isEmpty();
    assertThat(users.getActiveUser()).isNull();

    users.addUser(user1);
    users.addUser(user2);
    users.addUser(user3);
    users.removeAllUsers();
    assertThat(users.getAllUsers()).isEmpty();
    assertThat(users.getActiveUser()).isNull();
  }
}
