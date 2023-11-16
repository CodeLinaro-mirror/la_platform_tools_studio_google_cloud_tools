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

import java.util.SortedSet

/**
 * Authentication data, consisting of an access token, a refresh token, an access-token expiration
 * time, and a user email address.
 */
data class OAuthData(
  val accessToken: String?,
  val refreshToken: String?,
  val storedEmail: String?,
  val storedScopes: SortedSet<String>,
  val accessTokenExpiryTime: Long
)

val nullOAuthData = OAuthData(null, null, null, sortedSetOf(), 0)
