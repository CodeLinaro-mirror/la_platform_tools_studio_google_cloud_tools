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

import com.android.tools.idea.concurrency.AndroidCoroutineScope
import com.google.gct.login.CredentialedUser
import com.google.gct.login.GoogleLogin
import com.google.gct.login.LoginFeature
import com.google.gct.login.LoginState
import com.intellij.ide.DataManager
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.application.invokeLater
import com.intellij.openapi.components.service
import com.intellij.openapi.options.ConfigurableUi
import com.intellij.openapi.ui.VerticalFlowLayout
import com.intellij.openapi.util.Disposer
import com.intellij.ui.JBColor
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import com.intellij.util.IconUtil
import com.intellij.util.ui.JBUI
import icons.GoogleLoginIcons
import java.awt.AlphaComposite
import java.awt.BorderLayout
import java.awt.Image
import java.awt.image.BufferedImage
import java.awt.image.BufferedImage.TYPE_INT_ARGB
import javax.swing.DefaultListModel
import javax.swing.Icon
import javax.swing.ImageIcon
import javax.swing.JComponent
import javax.swing.JPanel
import kotlinx.coroutines.launch
import org.jetbrains.annotations.VisibleForTesting

internal class GoogleLoginApplicationSettingsConfigurableUi : ConfigurableUi<Unit>, Disposable {

  private val avatars = mutableMapOf<Image?, Icon>()

  override fun reset(settings: Unit) {}

  override fun isModified(settings: Unit): Boolean {
    return false
  }

  override fun apply(settings: Unit) {}

  override fun getComponent(): JComponent {
    val component =
      JPanel(BorderLayout()).apply {
        add(createUserListPanel(), BorderLayout.WEST)
        add(createFeatureListPanel(), BorderLayout.CENTER)
      }
    invokeLater {
      val parent =
        PlatformDataKeys.UI_DISPOSABLE.getData(DataManager.getInstance().getDataContext(component))
      if (parent != null) {
        Disposer.register(parent, this)
      }
    }
    return component
  }

  override fun dispose() {}

  @VisibleForTesting
  fun createUserListPanel(): JComponent {
    val list = JBList<CredentialedUser>(DefaultListModel())
    list.apply {
      installCellRenderer { createCellRenderer(it, list) }
      background = JBColor.WHITE
    }

    AndroidCoroutineScope(this).launch {
      service<LoginState>().loginStatus.collect { refreshUserListModel(list) }
    }

    refreshUserListModel(list)
    return list
  }

  private fun createCellRenderer(user: CredentialedUser, list: JComponent): JComponent {
    return JPanel(BorderLayout()).apply {
      add(JBLabel(getOrCreateAvatar(user.picture, list)), BorderLayout.WEST)
      add(
        JPanel(VerticalFlowLayout(VerticalFlowLayout.MIDDLE, 5, 0, true, false)).apply {
          add(
            SimpleColoredComponent().apply {
              append(user.name ?: user.email, SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES)
              isOpaque = false
            }
          )
          add(
            SimpleColoredComponent().apply {
              append(user.email, SimpleTextAttributes.GRAY_ATTRIBUTES)
              isOpaque = false
            }
          )
          if (GoogleLogin.instance.activeUser == user) {
            add(
              JPanel(BorderLayout()).apply {
                add(
                  SimpleColoredComponent().apply {
                    append("Currently active")
                    isOpaque = true
                  },
                  BorderLayout.WEST
                )
                border = JBUI.Borders.empty(3)
                isOpaque = false
              }
            )
          }
          isOpaque = false
        },
        BorderLayout.CENTER
      )
      border = JBUI.Borders.empty(2, 3, 2, 0)
    }
  }

  @VisibleForTesting
  fun getOrCreateAvatar(picture: Image?, list: JComponent): Icon {
    return avatars.computeIfAbsent(picture) {
      picture?.let { src ->
        val width = src.getWidth(null)
        val height = src.getHeight(null)
        val dest = BufferedImage(width, height, TYPE_INT_ARGB)
        dest.createGraphics().apply {
          fillOval(0, 0, width, height)
          composite = AlphaComposite.getInstance(AlphaComposite.SRC_IN)
          drawImage(src, 0, 0, width, height, null)
        }
        IconUtil.scale(ImageIcon(dest), list, 0.5f)
      } ?: GoogleLoginIcons.LOGGED_OUT_USER_AVATAR
    }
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
}
