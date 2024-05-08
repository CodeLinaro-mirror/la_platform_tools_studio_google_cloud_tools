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
package com.google.gct.login2.common

import com.google.api.client.auth.oauth2.Credential

/**
 * Presents a common API, implementable on a variety of platforms, for specific user interactions
 * that are part of the login and logout processes.
 */
interface UiFacade {
  /**
   * We prompt user to interact with the browser to fetch credentials and configure login features.
   * Returns true if all tasks finished successfully.
   *
   * @param scopes list of scopes for which we are requesting consent
   * @param preferredUser this username is prefilled when logging in
   * @param authorizationCodeCallback a callback to fetch credentials from authorization code
   */
  fun interactWithBrowser(
    scopes: Collection<String>,
    preferredUser: String?,
    featureHandlers: List<LoginCallbackHandler>,
    authorizationCodeCallback: (AuthorizationCodeHolder) -> Credential?,
  ): Boolean

  /**
   * Displays an error dialog with a specified title and message and blocks until the user dismisses
   * it.
   *
   * @param title the specified title
   * @param message the specified message
   */
  fun showErrorDialog(title: String, message: String)

  /**
   * Displays a question dialog with a specified title and yes/no question, blocks until the user
   * responds, and returns the user's response.
   *
   * @param title the specified title
   * @param message the specified yes/no question
   * @return `true` for a yes response, `false` for a no response
   */
  fun askYesOrNo(title: String, message: String): Boolean

  /** Stops the current login or logout process. */
  fun stop()
}
