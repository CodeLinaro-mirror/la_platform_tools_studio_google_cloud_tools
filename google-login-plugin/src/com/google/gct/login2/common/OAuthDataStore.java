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

import com.google.gct.login2.common.OAuthData;

/**
 * Presents a common API, implementable on a variety of platforms, for storing a particular user's
 * {@link OAuthData} object persistently, retrieving it, and clearing it.
 */
public interface OAuthDataStore {
  
  /**
   * Stores a specified {@link OAuthData} object persistently.
   * 
   * @param credentials the specified {@code Credentials object}
   */
  void saveOAuthData(OAuthData credentials);
  
  /**
   * Retrieves the persistently stored {@link OAuthData} object, if any.
   * 
   * @return
   *     if there is a persistently stored {@code OAuthData} object, that object; otherwise an
   *     {@code OAuthData} object all of whose getters return {@code null}
   */
  OAuthData loadOAuthData();
  
  /**
   * Clears the persistently stored {@link OAuthData} object, if any.
   */
  void clearStoredOAuthData();
}