/*
 * Copyright (C) 2023 The Android Open Source Project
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

package com.google.gct.idea.resources;

import com.intellij.openapi.util.text.StringUtil;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import git4idea.repo.GitRepository;
import java.awt.Dimension;
import java.awt.Insets;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;

/**
 * UI panel for selecting a remote name for a GCP repository.
 */
public class RepositoryRemotePanel {

  private JPanel remotePanel;
  private JTextField remoteNameField;

  private GitRepository gitRepository;

  private static final String CLOUD_SOURCE_REPO_REMOTE_PREFIX = "cloud-platform-";

  public RepositoryRemotePanel(@Nullable GitRepository gitRepository) {
    try {
      setupUI();
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
    this.gitRepository = gitRepository;

    disableRemoteNameField();
  }

  public void update(String cloudRepository) {
    if (!StringUtil.isEmpty(cloudRepository)) {
      remoteNameField.setEnabled(true);
      remoteNameField.setText(getRemoteNameSuggestion(cloudRepository));
    } else {
      disableRemoteNameField();
    }
  }

  public JTextField getRemoteNameField() {
    return remoteNameField;
  }

  public String getText() {
    return remoteNameField.getText();
  }

  private void disableRemoteNameField() {
    remoteNameField.setEnabled(false);
    remoteNameField.setText("origin");
  }

  /**
   * Auto-populates the remote name field with a suggested remote name.
   *
   * If there is no remote named "origin", then this is the default suggestion.
   * Otherwise, it follows the strategy of prefixing the cloud repository name with a GCP namespace.
   */
  private String getRemoteNameSuggestion(String cloudRepository) {
    if (gitRepository != null && hasOriginRemote()) {
      return CLOUD_SOURCE_REPO_REMOTE_PREFIX + cloudRepository;
    } else {
      return "origin";
    }
  }

  private boolean hasOriginRemote() {
    return gitRepository.getRemotes()
      .stream()
      .anyMatch(remote ->
                  "origin".equals(remote.getName()));
  }

  private void setupUI() {
    remotePanel = new JPanel();
    remotePanel.setLayout(new GridLayoutManager(1, 1, new Insets(0, 0, 0, 0), -1, -1));
    remoteNameField = new JTextField();
    remotePanel.add(remoteNameField, new GridConstraints(0, 0, 1, 1, GridConstraints.ANCHOR_WEST, GridConstraints.FILL_HORIZONTAL,
                                                         GridConstraints.SIZEPOLICY_WANT_GROW, GridConstraints.SIZEPOLICY_FIXED, null,
                                                         new Dimension(150, -1), null, 0, false));
  }

  public JComponent getRootComponent() { return remotePanel; }
}
