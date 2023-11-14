/*
 * Copyright (C) 2021 The Android Open Source Project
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
package com.google.gct.login2.settings

import com.android.tools.idea.flags.StudioFlags
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.options.ConfigurableProvider
import com.intellij.openapi.options.SimpleConfigurable

internal class GoogleLoginApplicationSettingsConfigurableProvider : ConfigurableProvider() {
  class GoogleLoginConfigurable(toWrap: Configurable) : Configurable by toWrap

  override fun canCreateConfigurable() = StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI.get()

  override fun createConfigurable(): Configurable {
    return GoogleLoginConfigurable(
      SimpleConfigurable.create(
        "GoogleLogin",
        "Google Accounts",
        null,
        GoogleLoginApplicationSettingsConfigurableUi::class.java
      ) {}
    )
  }
}
