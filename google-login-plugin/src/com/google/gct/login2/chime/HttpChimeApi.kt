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
package com.google.gct.login2.chime

import com.android.annotations.concurrency.WorkerThread
import com.android.tools.idea.flags.StudioFlags
import com.google.api.client.auth.oauth2.Credential
import com.google.api.client.http.GenericUrl
import com.google.api.client.http.HttpContent
import com.google.api.client.http.HttpRequest
import com.google.api.client.http.HttpRequestFactory
import com.google.api.client.http.HttpTransport
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.http.json.JsonHttpContent
import com.google.api.client.json.gson.GsonFactory
import com.google.gson.Gson
import com.intellij.openapi.diagnostic.thisLogger
import java.io.IOException

private const val FETCH_USER_PREFERENCE_PATH = "v1/fetchuserpreferences"
private const val SET_USER_PREFERENCE_PATH = "v1/setuserpreference"
private const val CHIME_API_KEY = "AIzaSyBJdaGbCVxt_ttQAssUDxorP97Gj_s0rVw"
private val FULL_PREFERENCE_KEY = mapOf(PREFERENCE_KEY to ANDROID_STUDIO_PREF_KEY)

// Request keys
private const val CLIENT_ID = "client_id"
private const val PREFERENCE = "preference"
private const val PREFERENCE_KEY = "preference_key"
private const val PREFERENCE_ENTRY = "preference_entry"

// Request values
private const val ANDROID_STUDIO_CLIENT_ID = "android_studio"
private const val ANDROID_STUDIO_PREF_KEY = "ANDROID_STUDIO_PROMOTIONAL"

// Response values
private const val PREFERENCE_NOTIFY = "NOTIFY"
private const val PREFERENCE_DROP = "DROP"
private const val PREFERENCE_SOURCE_DEFAULT = "BEHAVIOR_DEFAULT"

class HttpChimeApi(
  private val transport: HttpTransport = NetHttpTransport(),
  private val credentialFactory: () -> Credential?,
) : ChimeApi {

  private val factory: HttpRequestFactory
    get() = transport.createRequestFactory { credentialFactory()?.initialize(it) }

  @WorkerThread
  override fun getOptInStatus(): Boolean {
    val content =
      mapOf(CLIENT_ID to ANDROID_STUDIO_CLIENT_ID, PREFERENCE_KEY to FULL_PREFERENCE_KEY)

    val request = buildPostRequest(FETCH_USER_PREFERENCE_PATH, content.toJsonContent())
    val response =
      try {
        request.execute().parseAsString()
      } catch (e: IOException) {
        thisLogger().warn("Error while fetching user preference: ${e.message}")
        return true
      }
    val parser =
      try {
        Gson().fromJson(response, ChimeResponse::class.java)
      } catch (e: Exception) {
        thisLogger().warn("Error while parsing response: ${e.message}")
        return true
      }

    val entry = parser.preferenceResult?.firstOrNull() ?: return true
    return when (entry.preference) {
      PREFERENCE_NOTIFY -> true
      PREFERENCE_DROP -> {
        entry.source == PREFERENCE_SOURCE_DEFAULT
      }
      else -> false
    }
  }

  @WorkerThread
  override fun setOptInStatus(status: Boolean) {
    val preference =
      if (status) {
        PREFERENCE_NOTIFY
      } else {
        PREFERENCE_DROP
      }
    val content =
      mapOf(
        CLIENT_ID to ANDROID_STUDIO_CLIENT_ID,
        PREFERENCE_ENTRY to
          listOf(mapOf(PREFERENCE_KEY to FULL_PREFERENCE_KEY, PREFERENCE to preference)),
      )
    val request = buildPostRequest(SET_USER_PREFERENCE_PATH, content.toJsonContent())
    try {
      // Set preference request has no response
      request.execute()
    } catch (e: IOException) {
      thisLogger().warn("Error while setting user preference: ${e.message}")
    }
  }

  private fun buildPostRequest(path: String, content: HttpContent): HttpRequest {
    return factory.buildPostRequest(getUrl(path), content)
  }

  private fun getUrl(path: String) =
    GenericUrl("https://${StudioFlags.CHIME_ENDPOINT.get()}/$path").apply {
      put("key", CHIME_API_KEY)
    }

  private fun Map<String, Any>.toJsonContent() =
    JsonHttpContent(GsonFactory.getDefaultInstance(), this)

  private data class ChimeResponse(val preferenceResult: List<PreferenceEntry>?)

  private data class PreferenceEntry(
    val preferenceKey: Map<String, String>?,
    val preference: String?,
    val source: String?,
    val preferenceVersionTimestampUsec: String?,
    val consentState: String?,
  )
}
