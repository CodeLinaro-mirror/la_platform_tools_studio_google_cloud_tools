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
package com.google.gct.login.settings

import com.google.gct.login.CredentialedUser
import com.google.gct.login.GoogleLogin
import com.google.gct.login.LoginFeature
import com.intellij.openapi.Disposable
import com.intellij.openapi.options.ConfigurableUi
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import java.awt.BorderLayout
import javax.swing.DefaultListModel
import javax.swing.JComponent
import javax.swing.JPanel
import org.jetbrains.annotations.VisibleForTesting

internal class GoogleLoginApplicationSettingsConfigurableUi : ConfigurableUi<Unit>, Disposable {

  override fun reset(settings: Unit) {}

  override fun isModified(settings: Unit): Boolean {
    return false
  }

  override fun apply(settings: Unit) {}

  override fun getComponent(): JComponent {
    return JPanel(BorderLayout()).apply {
      add(createUserListPanel(), BorderLayout.WEST)
      add(createFeatureListPanel(), BorderLayout.CENTER)
    }
  }

  @VisibleForTesting
  fun createUserListPanel(): JComponent {
    val list = JBList<CredentialedUser>(DefaultListModel())
    refreshUserListModel(list)
    return list
  }

  private fun refreshUserListModel(list: JBList<CredentialedUser>) {
    val model = list.model as DefaultListModel<CredentialedUser>
    synchronized(model) {
      model.clear()
      model.addAll(GoogleLogin.instance.allUsers.values)
    }
  }

  @VisibleForTesting
  fun createFeatureListPanel(): JComponent {
    val list = JBList<LoginFeature>()
    list.model =
      DefaultListModel<LoginFeature>().apply { addAll(LoginFeature.EP_NAME.extensionList) }
    list.installCellRenderer {
      JPanel(BorderLayout()).apply {
        add(JBLabel(it.name), BorderLayout.NORTH)
        add(JBLabel(it.description), BorderLayout.CENTER)
      }
    }
    return list
  }

  override fun dispose() {}
}
