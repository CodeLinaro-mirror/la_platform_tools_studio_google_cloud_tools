package com.google.gct.login2.ui

import com.google.gct.login2.CredentialedUser
import com.google.gct.login2.GoogleLoginService
import com.google.gct.login2.ui.GoogleLoginUI.hideHoverEffect
import com.google.gct.login2.ui.GoogleLoginUI.showHoverEffect
import com.intellij.openapi.components.service
import com.intellij.openapi.ui.VerticalFlowLayout
import com.intellij.ui.RelativeFont
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBEmptyBorder
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Cursor
import java.awt.Image
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.Icon
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.ListCellRenderer
import org.jetbrains.annotations.VisibleForTesting

internal class UsersListCellRenderer(list: JList<CredentialedUser>?) :
  ListCellRenderer<CredentialedUser> {
  private val avatars = mutableMapOf<Image?, Icon>()

  private val avatarLabel = JBLabel().apply { border = JBEmptyBorder(4, 8, 4, 4) }
  private val nameComponent = SimpleColoredComponent().apply { isOpaque = false }
  private val emailComponent =
    SimpleColoredComponent().apply {
      isOpaque = false
      font = RelativeFont.SMALL.derive(font)
    }

  private val activeLabel =
    RoundRectPanel().apply {
      border = JBUI.Borders.empty()
      isOpaque = true
      add(
        SimpleColoredComponent().apply {
          append("Currently active")
          isOpaque = false
          border = JBUI.Borders.empty(0, 2)
        }
      )
    }

  private val renderer =
    JPanel(BorderLayout()).apply {
      add(avatarLabel, BorderLayout.WEST)
      add(
        JPanel(VerticalFlowLayout(VerticalFlowLayout.MIDDLE, 5, 0, true, false)).apply {
          add(nameComponent)
          add(emailComponent)
          add(
            JPanel(BorderLayout()).apply {
              border = JBUI.Borders.empty(3)
              isOpaque = false
              add(activeLabel, BorderLayout.WEST)
            }
          )
          isOpaque = false
        },
        BorderLayout.CENTER,
      )
      border = JBEmptyBorder(4)
      list?.let { background = list.background }
    }

  private var hoverIdx = -1

  init {
    list?.let {
      val mouseAdapter =
        object : MouseAdapter() {
          override fun mouseMoved(e: MouseEvent) {
            var idx = list.locationToIndex(e.point)
            // Set idx to -1 if cursor is not over any cell
            if (idx < 0 || !list.getCellBounds(idx, idx).contains(e.point)) {
              idx = -1
            }
            hoverIdx = idx
            list.repaint()
          }

          override fun mouseExited(e: MouseEvent?) {
            hoverIdx = -1
            list.repaint()
          }
        }

      list.addMouseListener(mouseAdapter)
      list.addMouseMotionListener(mouseAdapter)
    }
  }

  override fun getListCellRendererComponent(
    list: JList<out CredentialedUser>,
    value: CredentialedUser,
    index: Int,
    isSelected: Boolean,
    cellHasFocus: Boolean,
  ): Component {
    nameComponent.clear()
    nameComponent.append(value.fullName ?: value.email)
    emailComponent.clear()
    emailComponent.append(value.email).apply {
      foreground = GoogleLoginUI.Colors.secondaryForeground
    }
    avatarLabel.icon = getOrCreateAvatar(value.picture, index == 0)
    activeLabel.isVisible = service<GoogleLoginService>().activeUserFlow.value == value
    if (hoverIdx != -1) {
      list.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    } else {
      list.cursor = Cursor.getDefaultCursor()
    }
    when {
      isSelected -> {
        renderer.background = list.selectionBackground
        renderer.foreground = list.selectionForeground
        nameComponent.foreground = list.selectionForeground
        emailComponent.foreground = list.selectionForeground
        activeLabel.background = GoogleLoginUI.Colors.SettingsPanel.selectedActiveChip
        activeLabel.foreground = GoogleLoginUI.Colors.foreground
      }
      index == hoverIdx -> {
        renderer.showHoverEffect()
        nameComponent.foreground = list.selectionForeground
        emailComponent.foreground = list.selectionForeground
      }
      else -> {
        renderer.hideHoverEffect(list.background)
        renderer.setForeground(list.foreground)
        nameComponent.foreground = list.foreground
        emailComponent.foreground = GoogleLoginUI.Colors.secondaryForeground
        activeLabel.background = GoogleLoginUI.Colors.SettingsPanel.defaultActiveChip
        activeLabel.foreground = GoogleLoginUI.Colors.foreground
      }
    }

    return renderer
  }

  @VisibleForTesting
  fun getOrCreateAvatar(picture: Image?, isLoggedIn: Boolean): Icon {
    return if (picture == null) createAvatar(null, 0.5f, isLoggedIn)
    else avatars.computeIfAbsent(picture) { createAvatar(picture, 0.5f, isLoggedIn) }
  }
}
