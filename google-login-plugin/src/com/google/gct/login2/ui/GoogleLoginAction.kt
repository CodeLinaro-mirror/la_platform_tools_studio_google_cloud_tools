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

import com.android.tools.idea.flags.StudioFlags
import com.google.gct.login2.GoogleLoginService
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.RightAlignedToolbarAction
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.wm.IdeFrame
import com.intellij.ui.NewUI
import com.intellij.ui.RoundedIcon
import com.intellij.ui.awt.RelativePoint
import com.intellij.ui.scale.JBUIScale.scale
import com.intellij.util.ui.ImageUtil
import com.intellij.util.ui.JBImageIcon
import icons.GoogleLoginIcons
import java.awt.Image
import javax.swing.Icon
import javax.swing.JComponent

private const val SIGN_IN_MESSAGE = "Sign in to Google..."

/** Action to open the Google Login panel. */
class GoogleLoginAction : DumbAwareAction(), RightAlignedToolbarAction {
  override fun actionPerformed(event: AnActionEvent) {
    lateinit var popup: JBPopup
    val closePopup = { popup.closeOk(null) }
    val usersPanel = GoogleLoginUsersPanel(event.project, closePopup)
    val popupBuilder = JBPopupFactory.getInstance().createComponentPopupBuilder(usersPanel, null)
    popup = popupBuilder.setCancelOnWindowDeactivation(true).createPopup()
    val inputEvent = event.inputEvent
    if (inputEvent != null) {
      val source = inputEvent.source as JComponent
      popup.showUnderneathOf(source)
    } else {
      val frame = event.dataContext.getData(IdeFrame.KEY)
      if (frame != null) {
        popup.show(RelativePoint.getCenterOf(frame.component))
      } else {
        // shouldn't happen, since we'll be disabled if the IdeFrame is null.
        Logger.getInstance(GoogleLoginAction::class.java).warn("Failed to get login popup location")
      }
    }
  }

  override fun getActionUpdateThread() = ActionUpdateThread.BGT

  override fun update(e: AnActionEvent) {
    if (!StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI.get()) {
      val presentation = e.presentation
      presentation.isEnabledAndVisible = false
      return
    }

    val presentation = e.presentation
    val service = GoogleLoginService.instance
    // Disable the action if the frame is null, since we don't have a good place to put the popup
    // then. Also, the service can take some time to initialize; until it is, stay disabled.
    presentation.isEnabled = e.dataContext.getData(IdeFrame.KEY) != null && service.isInitialized

    val activeUser = service.activeUserFlow.value
    if (activeUser == null) {
      presentation.text = if (service.isInitialized) SIGN_IN_MESSAGE else "Initializing..."
      presentation.icon = GoogleLoginIcons.LOGGED_OUT_USER_AVATAR
    } else {
      presentation.text = activeUser.email

      // TODO: Checking for NewUI.isEnabled() should be removed when the new UI becomes stable.
      val isNewUi = NewUI.isEnabled() || ApplicationManager.getApplication()?.isUnitTestMode == true
      val iconSize = scale(if (isNewUi) 20 else 16)
      presentation.icon =
        getPictureIcon(activeUser.picture, iconSize, isNewUi)
          ?: GoogleLoginIcons.LOGGED_IN_FALLBACK_USER_AVATAR
    }
  }

  private fun getPictureIcon(image: Image?, size: Int, isNewUi: Boolean): Icon? {
    if (image == null) return null

    val scaledSize = scale(size)
    val scaledImage = ImageUtil.scaleImage(image, scaledSize, scaledSize)
    val icon = JBImageIcon(scaledImage)
    @Suppress("UnstableApiUsage") return if (isNewUi) RoundedIcon(icon, 1.0) else icon
  }
}
