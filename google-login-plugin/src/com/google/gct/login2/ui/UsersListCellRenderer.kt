package com.google.gct.login2.ui

import com.google.gct.login2.CredentialedUser
import com.google.gct.login2.GoogleLoginService
import com.intellij.openapi.components.service
import com.intellij.openapi.ui.VerticalFlowLayout
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Image
import javax.swing.Icon
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.ListCellRenderer
import org.jetbrains.annotations.VisibleForTesting

internal class UsersListCellRenderer : ListCellRenderer<CredentialedUser> {
  private val avatars = mutableMapOf<Image?, Icon>()

  private val avatarLabel = JBLabel()
  private val nameComponent = SimpleColoredComponent().apply { isOpaque = false }

  private val emailComponent = SimpleColoredComponent().apply { isOpaque = false }

  private val activeLabel =
    JPanel(BorderLayout()).apply {
      border = JBUI.Borders.empty(3)
      isOpaque = false
      add(
        RoundRectPanel().apply {
          border = JBUI.Borders.empty()
          add(
            SimpleColoredComponent().apply {
              append("Currently active")
              isOpaque = false
              border = JBUI.Borders.empty(0, 2)
            }
          )
        },
        BorderLayout.WEST,
      )
    }

  private val renderer =
    JPanel(BorderLayout()).apply {
      add(avatarLabel, BorderLayout.WEST)
      add(
        JPanel(VerticalFlowLayout(VerticalFlowLayout.MIDDLE, 5, 0, true, false)).apply {
          add(nameComponent)
          add(emailComponent)
          add(activeLabel)
          isOpaque = false
        },
        BorderLayout.CENTER,
      )
      border = JBUI.Borders.empty(2, 3, 2, 0)
    }

  override fun getListCellRendererComponent(
    list: JList<out CredentialedUser>,
    value: CredentialedUser,
    index: Int,
    isSelected: Boolean,
    cellHasFocus: Boolean,
  ): Component {
    nameComponent.clear()
    nameComponent.append(value.name ?: value.email, SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES)
    emailComponent.clear()
    emailComponent.append(value.email, SimpleTextAttributes.GRAY_ATTRIBUTES)
    avatarLabel.icon = getOrCreateAvatar(value.picture, index == 0)
    activeLabel.isVisible = service<GoogleLoginService>().activeUserFlow.value == value
    if (isSelected) {
      renderer.setBackground(list.selectionBackground)
      renderer.setForeground(list.selectionForeground)
    } else {
      renderer.setBackground(list.background)
      renderer.setForeground(list.foreground)
    }

    return renderer
  }

  @VisibleForTesting
  fun getOrCreateAvatar(picture: Image?, isLoggedIn: Boolean): Icon {
    return if (picture == null) createAvatar(null, 0.5f, isLoggedIn)
    else avatars.computeIfAbsent(picture) { createAvatar(picture, 0.5f, isLoggedIn) }
  }
}
