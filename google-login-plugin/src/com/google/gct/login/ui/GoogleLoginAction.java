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
package com.google.gct.login.ui;

import com.google.gct.login.CredentialedUser;
import com.google.gct.login.GoogleLogin;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.Presentation;
import com.intellij.openapi.actionSystem.RightAlignedToolbarAction;
import com.intellij.openapi.ui.popup.ComponentPopupBuilder;
import com.intellij.openapi.ui.popup.JBPopup;
import com.intellij.openapi.ui.popup.JBPopupFactory;
import com.intellij.ui.ExperimentalUI;
import com.intellij.ui.RoundedIcon;
import com.intellij.ui.scale.JBUIScale;
import com.intellij.util.ui.ImageUtil;
import com.intellij.util.ui.JBImageIcon;
import icons.GoogleLoginIcons;
import java.awt.Image;
import java.util.Objects;
import javax.swing.Icon;
import javax.swing.JComponent;

/**
 * Action to open the Google Login panel.
 */
public class GoogleLoginAction extends AnAction implements RightAlignedToolbarAction {

  private static final String SIGN_IN_MESSAGE = "Sign in to Google...";

  @Override
  public void actionPerformed(AnActionEvent e) {
    showPopup(e);
  }

  @Override
  public void update(AnActionEvent e) {
    Presentation presentation = e.getPresentation();
    CredentialedUser activeUser = GoogleLogin.getInstance().getActiveUser();
    if (activeUser == null) {
      presentation.setText(SIGN_IN_MESSAGE);
      presentation.setIcon(GoogleLoginIcons.LOGGED_OUT_USER_AVATAR);
    }
    else {
      presentation.setText(activeUser.getEmail());

      // TODO: Checking for ExperimentalUI.isNewUI() should be removed when the new UI becomes stable.
      var isNewUi = ExperimentalUI.isNewUI();
      var iconSize = JBUIScale.scale(isNewUi ? 20 : 16);
      var icon = getPictureIcon(activeUser.getPicture(), iconSize, isNewUi);
      var safeIcon = Objects.requireNonNullElse(icon, GoogleLoginIcons.LOGGED_IN_FALLBACK_USER_AVATAR);
      presentation.setIcon(safeIcon);
    }
  }

  @SuppressWarnings("UnstableApiUsage")
  private static Icon getPictureIcon(Image image, int size, boolean isNewUi) {
    if (image == null) return null;

    var scaledSize = JBUIScale.scale(size);
    var scaledImage = ImageUtil.scaleImage(image, scaledSize, scaledSize);
    var icon = new JBImageIcon(scaledImage);
    return isNewUi ? new RoundedIcon(icon, 1.0) : icon;
  }

  /**
   * Opens up the Google Login panel as a popup.
   */
  private static void showPopup(AnActionEvent event) {
    GoogleLoginUsersPanel usersPanel = new GoogleLoginUsersPanel();
    ComponentPopupBuilder popupBuilder
      = JBPopupFactory.getInstance().createComponentPopupBuilder(usersPanel, usersPanel.getList());
    JBPopup popup = popupBuilder.setCancelOnWindowDeactivation(true).createPopup();
    JComponent source = (JComponent)event.getInputEvent().getSource();
    popup.showUnderneathOf(source);
  }
}
