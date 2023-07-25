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

import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.serviceContainer.NonInjectable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Maintains whether the current user is logged in or not. */
sealed interface LoginStatus {
  /**
   * A new account has been logged into, or the user switched to a different account.
   *
   * In rare instances, Studio could have no active account but still be logged into one or more
   * accounts, in which case the [email] is set to null.
   */
  data class LoggedIn(val email: String?) : LoginStatus
  /** The user is not logged into any accounts. */
  object LoggedOut : LoginStatus
}

/** Exposes a flow of Google login state for ease of use. */
@Service(Service.Level.APP)
class LoginState @NonInjectable constructor(private val isLoggedIn: MutableStateFlow<LoginStatus>) {
  constructor() : this(MutableStateFlow(LoginStatus.LoggedOut))
  val loginStatus: Flow<LoginStatus>
    get() = isLoggedIn

  internal fun updateStatus(status: LoginStatus) = isLoggedIn.tryEmit(status)

  companion object {
    @JvmStatic fun getInstance() = service<LoginState>()
  }
}
