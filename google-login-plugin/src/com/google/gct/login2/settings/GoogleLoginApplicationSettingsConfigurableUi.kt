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
import com.android.tools.adtui.ui.DynamicRendererList
import com.android.tools.idea.concurrency.AndroidCoroutineScope
import com.android.tools.idea.flags.StudioFlags
import com.google.gct.login2.CredentialedUser
import com.google.gct.login2.GoogleLoginService
import com.google.gct.login2.LoginFeature
import com.google.gct.login2.PreferredUser
import com.google.gct.login2.createHelpTooltip
import com.google.gct.login2.toText
import com.google.gct.login2.ui.GoogleLoginUI
import com.google.gct.login2.ui.UsersListCellRenderer
import com.google.gct.login2.ui.onboarding.compose.showGoogleSignInWizard
import com.intellij.icons.AllIcons
import com.intellij.ide.DataManager
import com.intellij.ide.HelpTooltip
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionPlaces
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DataKey
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.asContextElement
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
import com.intellij.ui.components.panels.HorizontalLayout
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.NamedColorUtil
import icons.StudioIcons
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Dimension
import java.awt.Font
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.ListSelectionModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.jetbrains.annotations.VisibleForTesting

internal val SELECTED_USER_KEY = DataKey.create<CredentialedUser>("login.settings.selected.user")

internal class GoogleLoginApplicationSettingsConfigurableUi : ConfigurableUi<Unit>, Disposable {

  private val scope =
    AndroidCoroutineScope(this, Dispatchers.EDT + ModalityState.any().asContextElement())
  private val service: GoogleLoginService
    get() = GoogleLoginService.instance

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
          TextChunk("Add a Google account to start using features like Gemini, Device"),
          NewLineChunk,
          TextChunk("Streaming, and App Quality Insights with Crashlytics."),
        ),
        actionData = ActionData("Add an account...") { showGoogleSignInWizard() },
      )
    component.add(mainComponent, "main")
    component.add(emptyComponent, "empty")
    fun updateCard(users: Map<String, CredentialedUser>) {
      cardLayout.show(component, if (users.isEmpty()) "empty" else "main")
    }
    updateCard(service.allUsersFlow.value)
    scope.launch { service.allUsersFlow.collect(::updateCard) }

    return component
  }

  override fun dispose() {}

  @VisibleForTesting
  fun createUserListPanel(): JComponent {
    val list =
      DynamicRendererList.createDynamicRendererList(DefaultListModel<CredentialedUser>()).apply {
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
      cellRenderer = UsersListCellRenderer(null)
      // Match the background of panel to avoid difference in color
      background = GoogleLoginUI.Colors.SettingsPanel.listBackground
    }

    refreshUserListModel(list)
    val result =
      ToolbarDecorator.createDecorator(list)
        .apply {
          disableUpAction()
          disableDownAction()
          disableRemoveAction()
          setAddActionName("Add new account")
          setAddAction { showGoogleSignInWizard() }
          addExtraActions(SwitchUserAction, LogoutAction)
        }
        .createPanel()
        .apply { preferredSize = Dimension(list.preferredSize.width + 4, 0) }
    scope.launch {
      service.allUsersFlow
        .combine(service.activeUserFlow) { _, _ -> }
        .collect {
          refreshUserListModel(list)
          result.preferredSize = Dimension(list.preferredSize.width + 4, 0)
          result.revalidate()
          list.repaint()
        }
    }
    return result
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
      val oldList = (list.model as DefaultListModel).elements().toList()
      if (!newModel.isEmpty && oldList != newModel.elements().toList()) {
        val toSelect =
          if (active.firstOrNull()?.email != oldList.firstOrNull()?.email) {
            // If the active user is changed, select it (the new first user)
            newModel.elements().nextElement()
          } else {
            // Otherwise, select the same user as was selected previously
            newModel.elements().toList().firstOrNull { it.email == list.selectedValue?.email }
          }
        list.model = newModel
        list.setSelectedValue(toSelect, true)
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
    val features = LoginFeature.EP_NAME.extensionList.filter { it.showInIntegrations }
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
        append(feature.title, SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES)
      }
    val allowButton =
      JButton().apply {
        addActionListener {
          feature.logInBlocking(
            preferredUser =
              selectedUserFlow.value?.email?.let { PreferredUser.User(it) } ?: PreferredUser.None,
            loginCompletedCallback = feature.onLoginCompleted,
            parentComponent = this@apply,
          )
        }
      }
    val scopePanel =
      JPanel(HorizontalLayout(gap = 5)).apply {
        add(
          JBLabel().apply {
            text = feature.oAuthScopes.toText()
            foreground = NamedColorUtil.getInactiveTextColor()
            // Add a border to compensate for "s" in more than 1 scope scenario
            border =
              JBUI.Borders.emptyLeft(
                if (feature.oAuthScopes.size == 1) {
                  JBUI.scale(getFontMetrics(font).charWidth('s') + 2)
                } else {
                  0
                }
              )
          }
        )
        add(
          JBLabel(AllIcons.General.ContextHelp).apply {
            scope.launch {
              selectedUserFlow.collect {
                HelpTooltip.dispose(this@apply)
                feature.createHelpTooltip().installOn(this@apply)
              }
            }
          }
        )
        border = JBUI.Borders.empty(2, 4)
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
            border = JBUI.Borders.emptyRight(4)
          },
          BorderLayout.CENTER,
        )
        add(
          JPanel(VerticalFlowLayout(true, false)).apply {
            border = JBUI.Borders.empty()
            add(allowButton)
            if (StudioFlags.USE_1P_LOGIN_UI.get()) {
              add(scopePanel)
            }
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
    renderer.name = "${feature.title} panel"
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
  AnAction("Set selected account as active", null, AllIcons.Diff.ArrowLeftRight) {
  override fun getActionUpdateThread() = ActionUpdateThread.BGT

  override fun update(e: AnActionEvent) {
    val selected = e.getData(SELECTED_USER_KEY)
    e.presentation.isEnabled =
      selected != null &&
        selected.email != service<GoogleLoginService>().activeUserFlow.value?.email
  }

  override fun actionPerformed(e: AnActionEvent) {
    val selected = e.getData(SELECTED_USER_KEY)
    selected?.email?.let { service<GoogleLoginService>().setActiveUser(it) }
  }
}

internal object LogoutAction :
  AnAction("Sign out of selected account", null, StudioIcons.Common.LOGOUT) {
  override fun getActionUpdateThread() = ActionUpdateThread.BGT

  override fun update(e: AnActionEvent) {
    e.presentation.isEnabled = e.getData(SELECTED_USER_KEY) != null
  }

  override fun actionPerformed(e: AnActionEvent) {
    val selected = e.getData(SELECTED_USER_KEY) ?: return
    service<GoogleLoginService>().logOutSingleUserAsync(selected)
  }
}
