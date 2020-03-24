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

import com.google.common.annotations.VisibleForTesting;
import com.google.gct.login.CredentialedUser;
import com.google.gct.login.GoogleLogin;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.Presentation;
import com.intellij.openapi.actionSystem.RightAlignedToolbarAction;
import com.intellij.openapi.ui.popup.ComponentPopupBuilder;
import com.intellij.openapi.ui.popup.JBPopup;
import com.intellij.openapi.ui.popup.JBPopupFactory;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.util.Function;
import icons.GoogleLoginIcons;

import javax.swing.*;
import java.awt.*;

/**
 * Action to open the Google Login panel.
 */
public class GoogleLoginAction extends AnAction implements RightAlignedToolbarAction {

  @VisibleForTesting
  Function<Void, Boolean> incompatibilityOverride = null;

  @VisibleForTesting
  boolean isIncompatibleOS() {
    if (incompatibilityOverride == null) {
      return SystemInfo.isChromeOS;
    }
    else {
      return incompatibilityOverride.fun(null);
    }
  }

  private static final String SIGN_IN_MESSAGE = "Sign in to Google...";

  @Override
  public void actionPerformed(AnActionEvent e) {
    showPopup(e);
  }

  @Override
  public void update(AnActionEvent e) {
    Presentation presentation = e.getPresentation();

    if (isIncompatibleOS()) {
      presentation.setEnabledAndVisible(false);
      return;
    }

    CredentialedUser activeUser = GoogleLogin.getInstance().getActiveUser();
    if (activeUser == null) {
      presentation.setText(SIGN_IN_MESSAGE);
      presentation.setIcon(GoogleLoginIcons.DEFAULT_USER_AVATAR);
    }
    else {
      presentation.setText(activeUser.getEmail());
      Image image = activeUser.getPicture();
      if (image == null) {
        presentation.setIcon(GoogleLoginIcons.DEFAULT_USER_AVATAR);
      }
      else {
        Image scaledImage = image.getScaledInstance(16, 16, Image.SCALE_SMOOTH);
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

