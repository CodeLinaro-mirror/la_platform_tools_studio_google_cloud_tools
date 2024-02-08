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
package com.google.gct.login2.common;

import java.util.Collection;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Presents a common API, implementable on a variety of platforms, for specific user interactions
 * that are part of the login and logout processes.
 */
public interface UiFacade {

  /**
   * We prompt user for consent and obtain the authorization code for the following access & refresh token exchange.
   *
   * @param scopes list of scopes for which we are requesting consent
   * @param preferredUser this username is prefilled when logging in
   */
  @Nullable
  AuthorizationCodeHolder obtainAuthorizationCode(@Nonnull Collection<String> scopes, @Nullable String preferredUser);

  /**
   * Displays an error dialog with a specified title and message and blocks until the user dismisses
   * it.
   *
   * @param title the specified title
   * @param message the specified message
   */
  void showErrorDialog(String title, String message);

  /**
   * Displays a question dialog with a specified title and yes/no question, blocks until the user
   * responds, and returns the user's response.
   *
   * @param title the specified title
   * @param message the specified yes/no question
   * @return {@code true} for a yes response, {@code false} for a no response
   */
  boolean askYesOrNo(String title, String message);

  /**
   * Stops the current login or logout process.
   */
  void stop();
}