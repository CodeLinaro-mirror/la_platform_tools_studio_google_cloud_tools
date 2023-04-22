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
package com.google.gct.login

import com.google.api.client.http.HttpRequestInitializer
import com.google.api.client.http.HttpTransport
import com.google.api.client.json.JsonFactory
import com.google.api.services.oauth2.Oauth2
import com.intellij.openapi.application.ApplicationNamesInfo
import com.intellij.openapi.diagnostic.thisLogger

interface UserInfoRetriever {
  fun retrieveEmail(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    credential: HttpRequestInitializer
  ): String?

  companion object {
    fun create(): UserInfoRetriever = UserInfoRetrieverImpl()
  }
}

class UserInfoRetrieverImpl : UserInfoRetriever {
  val appName = ApplicationNamesInfo.getInstance().fullProductName
  val logger = thisLogger()

  override fun retrieveEmail(
    transport: HttpTransport,
    jsonFactory: JsonFactory,
    credential: HttpRequestInitializer
  ): String? {
    val oauth2 =
      Oauth2.Builder(transport, jsonFactory, credential).setApplicationName(appName).build()
    val userInfoPlus = oauth2.userinfo().get().execute()
    return userInfoPlus.email
  }
}
