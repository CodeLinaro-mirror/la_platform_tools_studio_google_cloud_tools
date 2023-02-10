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
import icons.GoogleLoginIcons;

import javax.swing.*;
import java.awt.*;
import jdk.jfr.Experimental;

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
    } else {
      presentation.setText(activeUser.getEmail());
      Image image = activeUser.getPicture();
      if (image == null) {
        presentation.setIcon(GoogleLoginIcons.LOGGED_IN_FALLBACK_USER_AVATAR);
      } else {
        // TODO: Checking for ExperimentalUI.isNewUI() should be removed when the new UI becomes stable.
        int size = ExperimentalUI.isNewUI() ? 20 : 16;
        Image scaledImage = image.getScaledInstance(size, size, Image.SCALE_SMOOTH);
        presentation.setIcon(new ImageIcon(scaledImage));
      }
    }
  }

  /**
   * Opens up the Google Login panel as a popup.
   */
  private static void showPopup(AnActionEvent event) {
    GoogleLoginUsersPanel usersPanel = new GoogleLoginUsersPanel();
    ComponentPopupBuilder popupBuilder
      = JBPopupFactory.getInstance().createComponentPopupBuilder(usersPanel, usersPanel.getList());
    JBPopup popup = popupBuilder.setCancelOnWindowDeactivation(true).createPopup();
    JComponent source = (JComponent) event.getInputEvent().getSource();
    popup.showUnderneathOf(source);
  }
}
