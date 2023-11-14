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
package com.google.gct.login2

import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets

// Client info from https://pantheon.corp.google.com/apis/credentials?project=oval-bot-582
private const val CLIENT_ID =
  "73723532827-bbn1q3u70e1711t3a6ngm0pkgt9ictjq.apps.googleusercontent.com"
private const val CLIENT_SECRET = "ejfLik02xkOoWwOOt13UN4oC"

val studioClientInfo: GoogleClientSecrets =
  GoogleClientSecrets()
    .setInstalled(
      GoogleClientSecrets.Details().setClientId(CLIENT_ID).setClientSecret(CLIENT_SECRET)
    )
