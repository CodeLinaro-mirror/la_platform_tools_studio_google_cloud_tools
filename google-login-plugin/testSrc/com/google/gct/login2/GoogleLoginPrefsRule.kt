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

import com.android.tools.idea.testing.NamedExternalResource
import java.util.prefs.AbstractPreferences
import org.junit.runner.Description

class GoogleLoginPrefsRule : NamedExternalResource() {
  private val store = InMemoryPreferenceStore()
  val prefs = GoogleLoginPrefs(store)

  override fun before(description: Description) {}

  override fun after(description: Description) {
    prefs.removeAllUsers()
  }
}

private class InMemoryPreferenceStore : AbstractPreferences(null, "") {
  private val store = mutableMapOf<String, String>()

  override fun putSpi(key: String, value: String) {
    store[key] = value
  }

  override fun getSpi(key: String): String? {
    return store[key]
  }

  override fun removeSpi(key: String) {
    store.remove(key)
  }

  override fun flushSpi() {}

  override fun removeNodeSpi() {
    TODO("Not yet implemented")
  }

  override fun keysSpi(): Array<String> {
    TODO("Not yet implemented")
  }

  override fun childrenNamesSpi(): Array<String> {
    TODO("Not yet implemented")
  }

  override fun childSpi(name: String): AbstractPreferences {
    TODO("Not yet implemented")
  }

  override fun syncSpi() {
    TODO("Not yet implemented")
  }
}
