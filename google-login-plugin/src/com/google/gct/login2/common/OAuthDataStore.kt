/*
 * Copyright (C) 2023 The Android Open Source Project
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

import com.google.gct.login2.LoginFeature

/**
 * Authentication data used when saving to or loading from persistence.
 *
 * @param userEmail userInfo.email is what we use to represent a user.
 * @param refreshToken a string that studio can use to get a new access token without the user's
 *   interaction.
 * @param allowedFeatures features (underlying scopes) allowed for studio's access to a user's
 *   account.
 */
data class OAuthDataStore(
  val userEmail: String,
  val refreshToken: String?,
  val allowedFeatures: Set<LoginFeature> = emptySet(),
)
