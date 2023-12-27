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

import com.android.tools.adtui.stdui.ActionData
import com.android.tools.adtui.stdui.EmptyStatePanel
import com.android.tools.adtui.stdui.LabelData
import com.android.tools.adtui.stdui.NewLineChunk
import com.android.tools.adtui.stdui.TextChunk
import com.android.tools.idea.concurrency.AndroidCoroutineScope
import com.android.tools.idea.concurrency.AndroidDispatchers
import com.google.gct.login2.CredentialedUser
import com.google.gct.login2.GoogleLoginService
import com.google.gct.login2.LoginFeature
import com.google.gct.login2.PreferredUser
import com.intellij.icons.AllIcons
import com.intellij.ide.DataManager
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionPlaces
import com.intellij.openapi.actionSystem.ActionToolbar
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DataKey
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.components.service
import com.intellij.openapi.options.ConfigurableUi
import com.intellij.openapi.ui.VerticalFlowLayout
import com.intellij.ui.JBColor
import com.intellij.ui.RelativeFont
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.TitledSeparator
import com.intellij.ui.ToolbarDecorator
import com.intellij.ui.components.AnActionLink
import com.intellij.ui.components.BrowserLink
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import com.intellij.util.IconUtil
import com.intellij.util.ui.JBUI
import com.jetbrains.rd.util.concurrentMapOf
import icons.GoogleLoginIcons
import java.awt.AlphaComposite
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Dimension
import java.awt.Font
import java.awt.Image
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.image.BufferedImage
import java.awt.image.BufferedImage.TYPE_INT_ARGB
import javax.swing.Box
import javax.swing.DefaultListModel
import javax.swing.Icon
import javax.swing.ImageIcon
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.ListSelectionModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.jetbrains.annotations.VisibleForTesting

internal val SELECTED_USER_KEY = DataKey.create<CredentialedUser>("login.settings.selected.user")

internal class GoogleLoginApplicationSettingsConfigurableUi : ConfigurableUi<Unit>, Disposable {

  private val avatars = concurrentMapOf<Image, Icon>()
  private val scope = AndroidCoroutineScope(this, AndroidDispatchers.uiThread(ModalityState.any()))
  private val service = service<GoogleLoginService>()
  private val selectedUserFlow: MutableStateFlow<CredentialedUser?> = MutableStateFlow(null)

  override fun reset(settings: Unit) {}

  override fun isModified(settings: Unit): Boolean {
    return false
  }

  override fun apply(settings: Unit) {}

  override fun getComponent(): JComponent {
    val cardLayout = CardLayout()
    val component = JPanel(cardLayout)
    val mainComponent =
      JPanel(BorderLayout()).apply {
        add(createUserListPanel(), BorderLayout.WEST)
        add(createFeatureListPanel(), BorderLayout.CENTER)
      }

    val emptyComponent =
      EmptyStatePanel(
        LabelData(
          TextChunk("No Google accounts added"),
          NewLineChunk,
          TextChunk(
            "Add a Google account to start using features like Studio Bot, Firebase Direct"
          ),
          NewLineChunk,
          TextChunk("Access, and App Quality Insights with Crashlytics."),
        ),
        actionData =
          ActionData("Add an account...") {
            service<GoogleLoginService>().logInAsync(preferredUser = PreferredUser.None)
          },
      )
    component.add(mainComponent, "main")
    component.add(emptyComponent, "empty")
    scope.launch {
      service<GoogleLoginService>().allUsersFlow.collect { users ->
        cardLayout.show(component, if (users.isEmpty()) "empty" else "main")
      }
    }

    return component
  }

  override fun dispose() {}

  @VisibleForTesting
  fun createUserListPanel(): JComponent {
    val list =
      JBList<CredentialedUser>(DefaultListModel()).apply {
        selectionMode = ListSelectionModel.SINGLE_SELECTION
        addListSelectionListener { event ->
          if (!event.valueIsAdjusting) {
            selectedUserFlow.value = this@apply.selectedValue
          }
        }
      }

    DataManager.registerDataProvider(list) { key ->
      if (SELECTED_USER_KEY.`is`(key)) list.selectedValue else null
    }
    list.apply {
      installCellRenderer { createCellRenderer(it, list) }
      background = JBColor.WHITE
    }

    refreshUserListModel(list)

    val result =
      ToolbarDecorator.createDecorator(list)
        .apply {
          disableUpAction()
          disableDownAction()
          disableRemoveAction()
          setAddAction {
            service.logInAsync(
              features = emptySet(),
              preferredUser = PreferredUser.None,
              loginCompletedCallback = null,
              list,
            )
          }
          addExtraActions(SwitchUserAction, LogoutAction)
        }
        .createPanel()
        .apply {
          preferredSize = Dimension(list.preferredSize.width + 4, 0)
          background = JBColor.white
          (this.getClientProperty(ActionToolbar.ACTION_TOOLBAR_PROPERTY_KEY) as JComponent)
            .background = JBColor.white
        }
    scope.launch {
      service.allUsersFlow
        .combine(service.activeUserFlow) { _, _ -> }
        .collect {
          refreshUserListModel(list)
          result.preferredSize = Dimension(list.preferredSize.width + 4, 0)
          result.revalidate()
        }
    }
    return result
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
          if (service.activeUserFlow.value == user) {
            add(
              JPanel(BorderLayout()).apply {
                add(
                  SimpleColoredComponent().apply {
                    append("Currently active")
                    isOpaque = true
                  },
                  BorderLayout.WEST,
                )
                border = JBUI.Borders.empty(3)
                isOpaque = false
              }
            )
          }
          isOpaque = false
        },
        BorderLayout.CENTER,
      )
      border = JBUI.Borders.empty(2, 3, 2, 0)
    }
  }

  @VisibleForTesting
  fun getOrCreateAvatar(picture: Image?, list: JComponent): Icon {
    picture ?: return GoogleLoginIcons.LOGGED_OUT_USER_AVATAR

    return avatars.computeIfAbsent(picture) {
      picture.let { src ->
        val width = src.getWidth(null)
        val height = src.getHeight(null)
        val dest = BufferedImage(width, height, TYPE_INT_ARGB)
        dest.createGraphics().apply {
          fillOval(0, 0, width, height)
          composite = AlphaComposite.getInstance(AlphaComposite.SRC_IN)
          drawImage(src, 0, 0, width, height, null)
        }
        IconUtil.scale(ImageIcon(dest), list, 0.5f)
      }
    }
  }

  private fun refreshUserListModel(list: JBList<CredentialedUser>) {
    val newModel = DefaultListModel<CredentialedUser>()

    val (active, inactive) =
      service.allUsersFlow.value.values.partition { it == service.activeUserFlow.value }
    newModel.addAll(active)
    newModel.addAll(inactive)

    // Synchronized in case we happen to get two refreshes at once and the selection gets messed up
    // (it turns out this happens in tests).
    synchronized(list) {
      if ((list.model as DefaultListModel).elements().toList() != newModel.elements().toList()) {
        val selected = list.selectedValue?.email
        list.model = newModel
        list.setSelectedValue(newModel.elements().toList().find { it.email == selected }, true)
      }
    }
  }

  @VisibleForTesting
  fun createFeatureListPanel(): JComponent {
    val list =
      JPanel(VerticalFlowLayout()).apply {
        border = JBUI.Borders.customLine(JBColor.border(), 1, 0, 1, 1)
        add(
          JBLabel("Available integrations").apply {
            font = RelativeFont.LARGE.derive(font.deriveFont(Font.BOLD))
            border = JBUI.Borders.empty(6, 9)
          }
        )
      }
    val features = LoginFeature.EP_NAME.extensionList.filterNot { it.isInternal }
    var first = true
    features.forEach {
      if (!first) {
        list.add(TitledSeparator())
      } else {
        first = false
      }
      list.add(makeFeaturePanel(it))
    }
    return list
  }

  private fun makeFeaturePanel(feature: LoginFeature): JComponent {
    val description = JBLabel().apply { border = JBUI.Borders.empty(5, 1) }
    val title =
      SimpleColoredComponent().apply {
        isOpaque = false
        ipad = JBUI.emptyInsets()
        myBorder = JBUI.Borders.empty(0, 1)
        append(feature.name, SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES)
      }
    val allowButton =
      JButton().apply {
        addActionListener {
          feature.logInAsync(
            selectedUserFlow.value?.email?.let { PreferredUser.User(it) } ?: PreferredUser.None,
            parentComponent = this@apply,
          )
        }
      }
    updateAllowButton(feature, allowButton)
    scope.launch { selectedUserFlow.collect { updateAllowButton(feature, allowButton) } }
    val renderer =
      JPanel(BorderLayout()).apply {
        border = JBUI.Borders.empty(0, 8)
        add(
          JPanel(BorderLayout()).apply {
            add(title, BorderLayout.NORTH)
            add(description, BorderLayout.CENTER)
          },
          BorderLayout.CENTER,
        )
        add(
          JPanel(BorderLayout()).apply {
            add(allowButton, BorderLayout.NORTH)
            add(Box.createVerticalGlue(), BorderLayout.CENTER)
          },
          BorderLayout.EAST,
        )
        feature.infoUrl?.let { url ->
          add(BrowserLink(feature.infoUrlDisplayText ?: url, url), BorderLayout.SOUTH)
        }
        feature.settingsAction?.let { action ->
          add(AnActionLink(action, ActionPlaces.UNKNOWN), BorderLayout.SOUTH)
        }
      }
    // for testing
    renderer.name = "${feature.name} panel"
    description.addComponentListener(
      object : ComponentAdapter() {
        override fun componentResized(e: ComponentEvent?) {
          val color = String.format("%06X", JBColor.GRAY.rgb and 0xFFFFFF)
          val width =
            (renderer.width / 1.3 - JBUI.scale(80))
              .coerceAtLeast(JBUI.scale(250).toDouble())
              .toInt()
          description.text =
            "<html><body><div style='color:#$color;width:${width}px'>${feature.description}</div></body></html>"
        }
      }
    )
    return renderer
  }

  private fun updateAllowButton(feature: LoginFeature, button: JButton) {
    if (selectedUserFlow.value?.isLoggedIn(feature) == true) {
      button.text = "Allowed"
      button.isEnabled = false
    } else {
      button.isEnabled = selectedUserFlow.value != null
      button.text = "Allow"
    }
  }
}

internal object SwitchUserAction :
  AnAction(null, "Switch active user", AllIcons.Diff.ArrowLeftRight) {
  override fun getActionUpdateThread() = ActionUpdateThread.BGT

  override fun update(e: AnActionEvent) {
    val selected = e.getData(SELECTED_USER_KEY)
    e.presentation.isEnabled =
      selected?.email != service<GoogleLoginService>().activeUserFlow.value?.email
  }

  override fun actionPerformed(e: AnActionEvent) {
    val selected = e.getData(SELECTED_USER_KEY)
    selected?.email?.let { service<GoogleLoginService>().setActiveUser(it) }
  }
}

internal object LogoutAction : AnAction(AllIcons.Actions.Exit) {
  override fun getActionUpdateThread() = ActionUpdateThread.BGT

  override fun update(e: AnActionEvent) {
    e.presentation.isEnabled = service<GoogleLoginService>().allUsersFlow.value.isNotEmpty()
  }

  override fun actionPerformed(e: AnActionEvent) {
    val selected = e.getData(SELECTED_USER_KEY) ?: return
    service<GoogleLoginService>().logOutSingleUserAsync(selected)
  }
}
