/*
 * Copyright (C) 2025 The Android Open Source Project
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

/**
 * OAuth scopes request by various features of Android Studio.
 *
 * @param scope - OAuth scope as found in apiscopes/
 * @param info - Description for [scope] as found in messages.xmb
 */
enum class OAuthScope(val scope: String, private val info: String, val is1P: Boolean = false) {
  Aida(
    "https://www.googleapis.com/auth/aida",
    "Submit data to Google for AI-based developer assistance.",
  ),
  CloudPlatform(
    "https://www.googleapis.com/auth/cloud-platform",
    "See, edit, configure, and delete your Google Cloud data and see the email address for your Google Account.",
  ),
  DriveAppData(
    "https://www.googleapis.com/auth/drive.appdata",
    "See, create, and delete its own configuration data in your Google Drive.",
  ),
  Email(
    "https://www.googleapis.com/auth/userinfo.email",
    "See your primary Google Account email address.",
  ),
  Firebase(
    "https://www.googleapis.com/auth/firebase",
    "View and administer all your Firebase data and settings.",
  ),
  Notifications("https://www.googleapis.com/auth/notifications", "", true),
  PlayDeveloperReporting(
    "https://www.googleapis.com/auth/playdeveloperreporting",
    "See metrics and data about the apps in your Google Play Developer account.",
  ),
  Profile(
    "https://www.googleapis.com/auth/userinfo.profile",
    "See your personal info, including any personal info you've made publicly available.",
  );

  val description: String
    get() {
      if (is1P) throw IllegalStateException("Cannot request description for 1P scope")
      return info
    }
}

fun Collection<OAuthScope>.toText(): String {
  val filteredSize = filter { !it.is1P }.size
  return if (filteredSize == 1) {
    "1 scope"
  } else {
    "$filteredSize scopes"
  }
}
