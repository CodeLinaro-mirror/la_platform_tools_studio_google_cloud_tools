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

import com.android.tools.idea.flags.StudioFlags
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets

// Client info from https://pantheon.corp.google.com/apis/credentials?project=oval-bot-582
// This client does not have 1p login flow.
private const val CLIENT_ID =
  "73723532827-bbn1q3u70e1711t3a6ngm0pkgt9ictjq.apps.googleusercontent.com"
private const val CLIENT_SECRET = "ejfLik02xkOoWwOOt13UN4oC"

// Client info from https://pantheon.corp.google.com/apis/credentials?project=oval-bot-582
// This client is for the 1p login flow.
private const val CLIENT_ID_1P_FLOW =
  "73723532827-g0v3nvqoft5f8pd06je9iqh5mbej1hqq.apps.googleusercontent.com"
private const val CLIENT_SECRET_1P_FLOW = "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"

val studioClientInfo: GoogleClientSecrets =
  GoogleClientSecrets()
    .setInstalled(
      GoogleClientSecrets.Details().apply {
        if (StudioFlags.USE_1P_LOGIN_UI.get()) {
          clientId = CLIENT_ID_1P_FLOW
          clientSecret = CLIENT_SECRET_1P_FLOW
        } else {
          clientId = CLIENT_ID
          clientSecret = CLIENT_SECRET
        }
      }
    )
