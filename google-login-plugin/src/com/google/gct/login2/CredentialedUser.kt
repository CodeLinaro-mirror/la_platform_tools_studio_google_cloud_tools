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

import com.google.api.client.auth.oauth2.Credential
import java.awt.Image

/** Class that represents a single logged in user. */
class CredentialedUser {
  var name: String? = null
    private set

  var picture: Image? = null
    private set

  /** Email address of this user. */
  @JvmField val email: String

  /** Credentials for this user. */
  @JvmField val credential: Credential?

  /** Indicates whether this user is the current "active" user for the IDE. */
  @JvmField var isActive = false

  @JvmField val googleLoginState: GoogleLoginState?

  /**
   * Constructor. Should only be used as temporary place holder for user.
   *
   * @param email Email address of user
   */
  constructor(email: String) {
    this.email = email
    name = ""
    credential = null
    picture = null
    googleLoginState = null
  }

  constructor(state: GoogleLoginState, credential: Credential, name: String?, picture: Image?) {
    email = state.email
    googleLoginState = state
    this.credential = credential
    this.name = name
    this.picture = picture
  }
}
