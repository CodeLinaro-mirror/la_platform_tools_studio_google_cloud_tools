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
package com.google.gct.login2.settings

import com.google.common.truth.Truth
import com.intellij.testFramework.ApplicationRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test

private const val KEY1 = "test_key_1"
private const val KEY2 = "test_key_2"
private const val SECRET1 = "test_secret_1"
private const val SECRET2 = "test_secret_2"
private const val SECRET3 = "test_secret_3"

class GoogleLoginSecretStoreTest {
  @get:Rule val applicationRule = ApplicationRule()
  private lateinit var secretStore: GoogleLoginSecretStore

  @Before
  fun setUp() {
    secretStore = GoogleLoginSecretStore()
  }

  @Test
  fun `save secret`() {
    secretStore.save(KEY1, SECRET1)
    secretStore.save(KEY2, SECRET2)

    Truth.assertThat(secretStore.retrieve(KEY1)).isEqualTo(SECRET1)
    Truth.assertThat(secretStore.retrieve(KEY2)).isEqualTo(SECRET2)

    secretStore.save(KEY2, SECRET3)
    Truth.assertThat(secretStore.retrieve(KEY1)).isEqualTo(SECRET1)
    Truth.assertThat(secretStore.retrieve(KEY2)).isEqualTo(SECRET3)
  }

  @Test
  fun `clear secret`() {
    secretStore.save(KEY1, SECRET1)
    secretStore.save(KEY2, SECRET2)

    Truth.assertThat(secretStore.retrieve(KEY1)).isEqualTo(SECRET1)
    Truth.assertThat(secretStore.retrieve(KEY2)).isEqualTo(SECRET2)

    secretStore.clear(KEY2)
    Truth.assertThat(secretStore.retrieve(KEY2)).isNull()

    secretStore.clear(KEY1)
    Truth.assertThat(secretStore.retrieve(KEY1)).isNull()
  }
}
