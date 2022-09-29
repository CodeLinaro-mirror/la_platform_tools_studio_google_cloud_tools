/*
 * Copyright (C) 2022 The Android Open Source Project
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

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Exposes a flow of Google login state for ease of use. */
object LoginState {
  // this member is lazy on purpose, to avoid initializing GoogleLogin upon LoginState class load.
  private val isLoggedIn: MutableStateFlow<Boolean> by lazy(LazyThreadSafetyMode.PUBLICATION) {
    MutableStateFlow(GoogleLogin.instance.isLoggedIn)
  }

  /**
   */
  val loggedIn: Flow<Boolean>
    get() = isLoggedIn

  class Listener : GoogleLoginListener {
    override fun statusChanged() {
      isLoggedIn.value = GoogleLogin.instance.isLoggedIn
    }
  }
}