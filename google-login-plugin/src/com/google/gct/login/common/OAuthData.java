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
package com.google.gct.login.common;

import com.google.common.collect.ImmutableSet;
import java.util.Set;
import javax.annotation.Nullable;
import javax.annotation.concurrent.Immutable;

/**
 * Authentication data, consisting of an access token, a refresh token, an access-token expiration
 * time, and a user email address, each of which may be null, and a set of authorized scopes that is
 * never null but may be empty.
 */
@Immutable
public class OAuthData {
  @Nullable private final String storedEmail;
  @Nullable private final String accessToken;
  @Nullable private final String refreshToken;
  @Nullable private final long accessTokenExpiryTime;
  private final Set<String> storedScopes;

  public OAuthData(
      @Nullable String accessToken, @Nullable String refreshToken, @Nullable String storedEmail,
      @Nullable Set<String> scopes, @Nullable long accessTokenExpiryTime) {
    this.accessToken = accessToken;
    this.refreshToken = refreshToken;
    this.storedEmail = storedEmail;
    this.storedScopes = (scopes == null ? ImmutableSet.<String>of() : scopes);
    this.accessTokenExpiryTime = accessTokenExpiryTime;
  }

  @Nullable
  public String getStoredEmail() {
    return storedEmail;
  }

  @Nullable
  public Set<String> getStoredScopes() {
    return storedScopes;
  }

  @Nullable
  public String getAccessToken() {
    return accessToken;
  }

  @Nullable
  public String getRefreshToken() {
    return refreshToken;
  }

  @Nullable
  public long getAccessTokenExpiryTime() {
    return accessTokenExpiryTime;
  }
}