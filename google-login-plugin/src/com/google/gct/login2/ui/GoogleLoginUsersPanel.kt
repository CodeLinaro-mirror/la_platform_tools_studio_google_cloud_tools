/*
 * Copyright (C) 2014 The Android Open Source Project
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
package com.google.gct.login2.ui

import com.android.tools.adtui.common.AdtUiUtils.DEFAULT_FONT
import com.android.tools.adtui.common.ColoredIconGenerator
import com.android.tools.adtui.compose.IntUiPaletteDefaults
import com.google.gct.login2.CredentialedUser
import com.google.gct.login2.GoogleLoginService
import com.google.gct.login2.settings.GOOGLE_LOGIN_CONFIGURABLE_NAME
import com.google.gct.login2.ui.GoogleLoginUI.hideHoverEffect
import com.google.gct.login2.ui.GoogleLoginUI.showHoverEffect
import com.google.gct.login2.ui.onboarding.compose.showGoogleSignInWizard
import com.intellij.ide.ui.laf.darcula.ui.DarculaButtonUI.DEFAULT_STYLE_KEY
import com.intellij.openapi.components.service
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.VerticalFlowLayout
import com.intellij.ui.JBColor
import com.intellij.ui.NewUI
import com.intellij.ui.RelativeFont
import com.intellij.ui.TitledSeparator
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.BrowserLink
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.components.panels.HorizontalLayout
import com.intellij.util.IconUtil
import com.intellij.util.ui.JBEmptyBorder
import com.intellij.util.ui.JBUI
import icons.GoogleLoginIcons
import icons.StudioIcons
import java.awt.AlphaComposite
import java.awt.BorderLayout
import java.awt.Cursor
import java.awt.FlowLayout
import java.awt.Image
import java.awt.LayoutManager
import java.awt.RenderingHints
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import javax.swing.DefaultListModel
import javax.swing.ImageIcon
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.ListSelectionModel
import javax.swing.SwingConstants

/**
 * The Google Login Panel that displays the currently logged-in users and buttons to add a new user
 * and sign out a logged-in user.
 */
class GoogleLoginUsersPanel(private val project: Project?, private val closePopup: () -> Unit) :
  JPanel() {
  private fun panel(layout: LayoutManager) =
    JPanel(layout).apply {
      isOpaque = true
      background = GoogleLoginUI.Colors.PopupMenu.background
    }

  init {
    background = GoogleLoginUI.Colors.PopupMenu.background
    add(
      if (service<GoogleLoginService>().allUsersFlow.value.isEmpty()) createLoggedOutPanel()
      else createMainPanel()
    )
  }

  private fun createMainPanel(): JPanel {
    val service = service<GoogleLoginService>()

    val listModel: DefaultListModel<CredentialedUser> = DefaultListModel()
    val list = JBList(listModel).apply { background = GoogleLoginUI.Colors.PopupMenu.background }

    // TODO: maybe it would be easier if this were just regular components rather than a list.
    list.selectionMode = ListSelectionModel.SINGLE_SELECTION
    list.setCellRenderer(UsersListCellRenderer(list))

    list.addMouseListener(
      object : MouseAdapter() {
        override fun mouseClicked(mouseEvent: MouseEvent) {
          val index = list.locationToIndex(mouseEvent.point)
          val user = listModel.get(index) ?: return
          service.setActiveUser(user.email)
          // This isn't ideal, but it's much easier to get it to work this way.
          closePopup()
        }
      }
    )
    listModel.addAll(service.allUsersFlow.value.values - service.activeUserFlow.value)

    // if there's no user we're going to be showing the empty panel anyway
    val activeUser = service.activeUserFlow.value ?: throw IllegalStateException()

    val avatar = JLabel(createAvatar(activeUser.picture, isLoggedIn = true))
    val activeUserName =
      JLabel(activeUser.fullName ?: activeUser.email).apply {
        font = RelativeFont.LARGE.derive(font)
      }
    val activeUserEmail =
      JLabel(activeUser.email).apply { foreground = GoogleLoginUI.Colors.secondaryForeground }

    val activeUserPanel =
      panel(BorderLayout()).apply {
        border = JBUI.Borders.empty(5)
        add(avatar, BorderLayout.WEST)
        add(
          panel(VerticalFlowLayout(VerticalFlowLayout.MIDDLE)).apply {
            border = JBUI.Borders.empty(0, 8)
            add(activeUserName)
            add(activeUserEmail)
          },
          BorderLayout.CENTER,
        )
        name = "ActiveUserPanel"
      }

    val signOutPanel =
      panel(FlowLayout(FlowLayout.LEFT, 0, 0)).also { p ->
        p.border = JBEmptyBorder(4)
        p.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)

        val text =
          if (service<GoogleLoginService>().allUsersFlow.value.keys.size > 1) "Sign Out All"
          else "Sign Out"
        val label = JBLabel(text, StudioIcons.Common.LOGOUT, SwingConstants.LEFT)
        p.add(label)
        p.addMouseListener(
          object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
              closePopup()
              service.logOutAllUsersAsync()
            }

            override fun mouseEntered(e: MouseEvent?) {
              if (!NewUI.isEnabled()) {
                label.icon = ColoredIconGenerator.generateWhiteIcon(StudioIcons.Common.LOGOUT)
                label.foreground = GoogleLoginUI.Colors.PopupMenu.hoveredForeground
              }
              p.showHoverEffect()
            }

            override fun mouseExited(e: MouseEvent?) {
              label.icon = StudioIcons.Common.LOGOUT
              label.foreground = GoogleLoginUI.Colors.foreground
              p.hideHoverEffect(GoogleLoginUI.Colors.PopupMenu.background)
            }
          }
        )
      }
    val managePanel =
      panel(HorizontalLayout(0)).also { p ->
        p.border = JBEmptyBorder(4)
        p.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        val label = JBLabel("Manage Accounts...", StudioIcons.Common.SETTINGS, SwingConstants.LEFT)
        p.add(label)
        p.addMouseListener(
          object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
              closePopup()
              ShowSettingsUtil.getInstance()
                .showSettingsDialog(project, GOOGLE_LOGIN_CONFIGURABLE_NAME)
            }

            override fun mouseEntered(e: MouseEvent?) {
              if (!NewUI.isEnabled()) {
                label.icon = ColoredIconGenerator.generateWhiteIcon(StudioIcons.Common.SETTINGS)
                label.foreground = GoogleLoginUI.Colors.PopupMenu.hoveredForeground
              }
              p.showHoverEffect()
            }

            override fun mouseExited(e: MouseEvent?) {
              label.icon = StudioIcons.Common.SETTINGS
              label.foreground = GoogleLoginUI.Colors.foreground
              p.hideHoverEffect(GoogleLoginUI.Colors.PopupMenu.background)
            }
          }
        )
      }

    val mainPanel =
      panel(VerticalFlowLayout()).apply {
        add(activeUserPanel)
        val features =
          activeUser.getAllowedFeatures().filterNot { !it.isAvailable || it.isInternal }
        if (features.isNotEmpty()) {
          val scopesPanel =
            panel(FlowLayout(FlowLayout.LEFT, 0, 5)).apply {
              name = "ScopesPanel"
              border = JBUI.Borders.empty()
            }
          val scopesLabel =
            JLabel("Integrations").apply { foreground = GoogleLoginUI.Colors.secondaryForeground }
          features.forEach {
            scopesPanel.add(
              RoundRectPanel().apply {
                add(JBLabel(it.title).apply { border = JBUI.Borders.empty(3, 5) })
                border = JBUI.Borders.emptyRight(5)
                background =
                  JBColor(IntUiPaletteDefaults.Light.Gray13, IntUiPaletteDefaults.Dark.Gray4)
              }
            )
          }
          add(scopesLabel)
          add(scopesPanel)
        } else {
          add(
            ActionLink("Enable integrations...") {
                closePopup()
                ShowSettingsUtil.getInstance()
                  .showSettingsDialog(project, GOOGLE_LOGIN_CONFIGURABLE_NAME)
              }
              .apply { border = JBUI.Borders.emptyLeft(19) }
          )
        }

        if (!listModel.isEmpty) {
          add(TitledSeparator().apply { border = JBUI.Borders.emptyBottom(5) })
          add(
            JLabel("Other accounts").apply { foreground = GoogleLoginUI.Colors.secondaryForeground }
          )
          add(list)
        }

        add(TitledSeparator().apply { border = JBUI.Borders.emptyBottom(5) })

        add(signOutPanel)
        add(managePanel)
      }
    return mainPanel
  }

  private fun createLoggedOutPanel() =
    panel(VerticalFlowLayout()).apply {
      border = JBUI.Borders.empty(0, 3, 5, 5)
      add(
        panel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
          border = JBUI.Borders.emptyLeft(2)
          add(JBLabel(GoogleLoginIcons.GOOGLE_LOGO))
        }
      )
      add(
        JBTextArea(
            "Sign in to access Google services that\naccelerate your daily developer workflow."
          )
          .apply {
            border = JBUI.Borders.emptyLeft(2)
            font = DEFAULT_FONT.deriveFont(font.size.toFloat())
            isOpaque = false
          }
      )
      add(
        BrowserLink("Learn more", "https://d.android.com/r/studio-ui/sign-in/help").apply {
          border = JBUI.Borders.emptyLeft(2)
        }
      )
      add(
        panel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
          add(
            JButton("Sign In").apply {
              isOpaque = false
              putClientProperty(DEFAULT_STYLE_KEY, true)
              addActionListener {
                closePopup()
                showGoogleSignInWizard()
              }
            }
          )
        }
      )
    }
}

internal fun createAvatar(picture: Image?, scale: Float = 1f, isLoggedIn: Boolean) =
  picture?.let { src ->
    val width = 64
    val height = 64
    val dest = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val g2d = dest.createGraphics()
    g2d.setRenderingHint(
      RenderingHints.KEY_INTERPOLATION,
      RenderingHints.VALUE_INTERPOLATION_BILINEAR,
    )
    g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g2d.apply {
      fillOval(0, 0, width, height)
      composite = AlphaComposite.getInstance(AlphaComposite.SRC_IN)
      drawImage(src, 0, 0, width, height, null)
    }
    IconUtil.scale(ImageIcon(dest), null, scale)
  }
    ?: if (isLoggedIn) GoogleLoginIcons.LOGGED_IN_FALLBACK_USER_AVATAR
    else GoogleLoginIcons.LOGGED_OUT_USER_AVATAR
