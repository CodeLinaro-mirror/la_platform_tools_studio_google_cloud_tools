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

import com.intellij.credentialStore.ACCESS_TO_KEY_CHAIN_DENIED
import com.intellij.credentialStore.CANNOT_UNLOCK_KEYCHAIN
import com.intellij.credentialStore.CredentialAttributes
import com.intellij.credentialStore.Credentials
import com.intellij.credentialStore.generateServiceName
import com.intellij.ide.passwordSafe.PasswordSafe
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger

class GoogleLoginSecretStore {
  private val passwordSafe = PasswordSafe.instance

  fun save(key: String, secret: String) {
    val attributes = createCredentialAttributes(key)
    passwordSafe.set(attributes, Credentials(key, secret))
  }

  fun clear(key: String) {
    val attributes = createCredentialAttributes(key)
    passwordSafe.set(attributes, null)
  }

  fun retrieve(key: String): String? {
    val attributes = createCredentialAttributes(key)
    val credential = passwordSafe.get(attributes) ?: return null
    return if (credential == ACCESS_TO_KEY_CHAIN_DENIED || credential == CANNOT_UNLOCK_KEYCHAIN) {
      val errorMsg = "Unable to access the system keyring. Your login state will not be restored."
      service<NotificationGroupManager>()
        .getNotificationGroup("Google Login")
        .createNotification(errorMsg, NotificationType.WARNING)
        .notify(null)
      thisLogger().warn(errorMsg)
      null
    } else credential.getPasswordAsString()
  }

  private fun createCredentialAttributes(key: String): CredentialAttributes {
    return CredentialAttributes(generateServiceName("Google Login Credential Storage", key))
  }
}
