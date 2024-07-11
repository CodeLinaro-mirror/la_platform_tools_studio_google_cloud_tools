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

import com.google.api.client.auth.oauth2.Credential
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.oauth2.Oauth2
import com.google.api.services.oauth2.model.Userinfo
import com.intellij.openapi.diagnostic.Logger
import java.awt.Image
import java.io.IOException
import javax.imageio.ImageIO

/** Provides RPCs for getting user account specific information. */
interface GoogleAccountClient {
  /** Gets the profile picture that corresponds to the [userInfo]. */
  fun getUserPicture(userInfo: Userinfo): Image?

  /** Gets the Userinfo from google server. */
  fun getUserInfo(credential: Credential): Userinfo?
}

private val testServerRootUrl = System.getProperty("oauth.use.local.server.for.test")

class GoogleAccountClientImpl : GoogleAccountClient {
  private val LOG
    get() = Logger.getInstance(GoogleLoginUtils::class.java)

  override fun getUserPicture(userInfo: Userinfo): Image? =
    try {
      ImageIO.read(GoogleLoginUtils.appendSizeParameter(userInfo.picture))
    } catch (e: Exception) {
      LOG.warn("Failed to fetch user picture", e)
      null
    }

  override fun getUserInfo(credential: Credential): Userinfo? {
    val userInfoService =
      Oauth2.Builder(NetHttpTransport(), GsonFactory(), credential)
        .setApplicationName("Android Studio")
        .apply { rootUrl = testServerRootUrl ?: rootUrl }
        .build()

    return try {
      userInfoService.userinfo().get().execute()
    } catch (e: IOException) {
      // The core IDE functionality still works, so this does
      // not affect anything right now. The user will receive
      // error messages when they attempt to do something that
      // requires a logged in state.
      LOG.warn("Error retrieving user information.", e)
      null
    }
  }
}
