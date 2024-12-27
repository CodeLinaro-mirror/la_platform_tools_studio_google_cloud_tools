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

package com.google.gct.idea.git;

import com.google.common.base.Strings;
import com.google.gct.idea.resources.ProjectSelector;
import com.google.gct.idea.resources.RepositorySelector;
import com.google.gct.idea.util.GctBundle;
import com.google.gct.login.CredentialedUser;
import com.intellij.dvcs.ui.DvcsBundle;
import com.intellij.ide.impl.ProjectUtil;
import com.intellij.openapi.fileChooser.FileChooserDescriptor;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComponentWithBrowseButton;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.TextComponentAccessor;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.DocumentAdapter;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.lang.reflect.Method;
import java.util.ResourceBundle;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.io.File;

/**
 * The dialog that prompts the user to download (git clone) from a GCP project.
 */
public class CloneCloudRepositoryDialog extends DialogWrapper {

  private static final String INVALID_FILENAME_CHARS = "[/\\\\?%*:|\"<>]";

  private JPanel rootPanel;
  private ProjectSelector projectSelector;
  private TextFieldWithBrowseButton parentDirectory;
  private JTextField directoryName;
  private JLabel parentDirectoryLabel;
  private RepositorySelector repositorySelector;
  private JLabel directoryNameLabel;

  @NotNull
  private String defaultDirectoryName = "";
  @NotNull
  private final Project project;

  public CloneCloudRepositoryDialog(@NotNull Project project) {
    super(project, true);
    this.project = project;
    try {
      setupUI();
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
    parentDirectoryLabel.setText(DvcsBundle.message("clone.parent.dir"));
    init();
    initComponents();
    setTitle(GctBundle.message("clonefromgcp.title"));
    setOKButtonText(GctBundle.message("clonefromgcp.button"));
  }

  @Nullable
  public String getSourceRepositoryUrl() {
    return getCurrentUrlText();
  }

  @Nullable
  public String getParentDirectory() {
    return parentDirectory.getText();
  }

  @Nullable
  public String getDirectoryName() {
    return directoryName.getText();
  }

  @Nullable
  public String getGcpUserName() {
    CredentialedUser selectedUser = projectSelector.getSelectedUser();
    return selectedUser != null ? selectedUser.email : null;
  }

  private void initComponents() {
    FileChooserDescriptor fcd = FileChooserDescriptorFactory.createSingleFolderDescriptor();
    fcd.setShowFileSystemRoots(true);
    fcd.setTitle(GctBundle.message("clonefromgcp.destination.directory.title"));
    fcd.setDescription(GctBundle.message("clonefromgcp.destination.directory.description"));
    fcd.setHideIgnored(false);
    parentDirectory.addActionListener(new ComponentWithBrowseButton
                                        .BrowseFolderActionListener<JTextField>(
                                        fcd.getTitle(), fcd.getDescription(), parentDirectory,
                                        project, fcd, TextComponentAccessor.TEXT_FIELD_WHOLE_TEXT) {
                                        @Override
                                        protected VirtualFile getInitialFile() {
                                          String text = getComponentText();
                                          if (text.isEmpty()) {
                                            VirtualFile file = project.getBaseDir();
                                            if (file != null) {
                                              return file;
                                            }
                                          }
                                          return super.getInitialFile();
                                        }
                                      }
    );

    final DocumentListener updateOkButtonListener = new DocumentAdapter() {
      @Override
      protected void textChanged(DocumentEvent event) {
        updateButtons();
      }
    };
    parentDirectory.getChildComponent().getDocument().addDocumentListener(updateOkButtonListener);
    parentDirectory.setText(ProjectUtil.getBaseDir());
    directoryName.getDocument().addDocumentListener(updateOkButtonListener);

    setOKActionEnabled(false);
  }

  @Override
  protected String getDimensionServiceKey() {
    return "GCPCloneDialog";
  }

  @Override
  protected String getHelpId() {
    return "reference.VersionControl.Git.CloneRepository";
  }

  /**
   * Check fields and display error in the wrapper if there is a problem.
   */
  private void updateButtons() {
    if (!StringUtil.isEmpty(projectSelector.getText())
        && projectSelector.getSelectedUser() == null) {
      setErrorText(GctBundle.message("cloud.repository.dialog.invalid.project"));
      setOKActionEnabled(false);
      return;
    }

    if (!StringUtil.isEmpty(repositorySelector.getText())
        && StringUtil.isEmpty(repositorySelector.getSelectedRepository())) {
      setErrorText(GctBundle.message("cloud.repository.dialog.invalid.repository"));
      setOKActionEnabled(false);
      return;
    }

    if (projectSelector.getSelectedUser() == null
        || StringUtil.isEmpty(repositorySelector.getSelectedRepository())) {
      setErrorText(null);
      setOKActionEnabled(false);
      return;
    }

    if (StringUtil.isEmpty(parentDirectory.getText())
        || StringUtil.isEmpty(directoryName.getText())) {
      setErrorText(null);
      setOKActionEnabled(false);
      return;
    }

    File file = new File(parentDirectory.getText(), directoryName.getText());
    if (file.exists()) {
      setErrorText(GctBundle.message("clonefromgcp.destination.exists.error"));
      setOKActionEnabled(false);
      paintDirectorySelectionError();
      return;
    }

    if (!file.getParentFile().exists()) {
      setErrorText(GctBundle.message("clonefromgcp.parent.missing.error"));
      setOKActionEnabled(false);
      paintParentDirectorySelectionError();
      return;
    }

    paintSelectionOk();
    setErrorText(null);
    setOKActionEnabled(true);
  }

  @Nullable
  private String getCurrentUrlText() {
    CredentialedUser selectedUser = projectSelector.getSelectedUser();

    if (selectedUser == null
        || StringUtil.isEmpty(projectSelector.getText())
        || StringUtil.isEmpty(repositorySelector.getText())) {
      return null;
    }
    String repositoryId = StringUtil.substringAfter(repositorySelector.getText(), "/repos/");

    return GcpHttpAuthDataProvider.getGcpUrl(projectSelector.getText(),
                                             repositoryId);
  }

  private void createUIComponents() {
    projectSelector = new ProjectSelector();
    projectSelector.setMinimumSize(new Dimension(300, 0));
    projectSelector.getDocument().addDocumentListener(new DocumentAdapter() {
      @Override
      protected void textChanged(DocumentEvent event) {
        if (defaultDirectoryName.equals(directoryName.getText())
            || directoryName.getText().isEmpty()) {
          // modify field if it was unmodified or blank
          String projectDescription = projectSelector.getProjectDescription();
          if (!Strings.isNullOrEmpty(projectDescription)) {
            defaultDirectoryName = projectDescription.replaceAll(INVALID_FILENAME_CHARS, "");
            defaultDirectoryName = defaultDirectoryName.replaceAll("\\s", "");
          } else {
            defaultDirectoryName = "";
          }

          directoryName.setText(defaultDirectoryName);
        }
        repositorySelector.setCloudProject(projectSelector.getText());
        repositorySelector.setUser(projectSelector.getSelectedUser());
        repositorySelector.setText("");
        repositorySelector.loadRepositories();
        updateButtons();
      }
    });
    repositorySelector = new RepositorySelector(projectSelector.getText(),
                                                projectSelector.getSelectedUser(), false /*canCreateRepository*/);

    repositorySelector.getDocument().addDocumentListener(new DocumentAdapter() {
      @Override
      protected void textChanged(DocumentEvent event) {
        updateButtons();
      }
    });
  }

  @Nullable
  @Override
  public JComponent getPreferredFocusedComponent() {
    return projectSelector;
  }

  @Override
  protected JComponent createCenterPanel() {
    return rootPanel;
  }

  /**
   * Default dialog state.
   */
  private void paintSelectionOk() {
    parentDirectoryLabel.setForeground(Color.BLACK);
    directoryNameLabel.setForeground(Color.BLACK);
  }

  /**
   * Activates when a user selection of parent directory is incorrect.
   * <p></p>
   * Paints the "Parent Directory" label and textbox background red.
   */
  private void paintParentDirectorySelectionError() {
    paintSelectionOk();
    parentDirectoryLabel.setForeground(Color.RED);
  }

  /**
   * Paints the directory selector red when in error.
   */
  private void paintDirectorySelectionError() {
    paintSelectionOk();
    directoryNameLabel.setForeground(Color.RED);
  }

  private void setupUI() {
    createUIComponents();
    rootPanel = new JPanel();
    rootPanel.setLayout(new GridLayoutManager(5, 4, new Insets(0, 0, 0, 0), -1, -1));
    final JLabel label1 = new JLabel();
    loadLabelText(label1, getMessageFromBundle("messages/CloudToolsBundle", "cloud.repository.dialog.project.label"));
    rootPanel.add(label1,
                  new GridConstraints(0, 0, 1, 1, GridConstraints.ANCHOR_WEST, GridConstraints.FILL_NONE, GridConstraints.SIZEPOLICY_FIXED,
                                      GridConstraints.SIZEPOLICY_FIXED, null, null, null, 0, false));
    final Spacer spacer1 = new Spacer();
    rootPanel.add(spacer1, new GridConstraints(4, 0, 1, 1, GridConstraints.ANCHOR_CENTER, GridConstraints.FILL_VERTICAL, 1,
                                               GridConstraints.SIZEPOLICY_WANT_GROW, null, null, null, 0, false));
    final Spacer spacer2 = new Spacer();
    rootPanel.add(spacer2, new GridConstraints(4, 1, 1, 3, GridConstraints.ANCHOR_CENTER, GridConstraints.FILL_HORIZONTAL,
                                               GridConstraints.SIZEPOLICY_WANT_GROW, 1, null, null, null, 0, false));
    parentDirectoryLabel = new JLabel();
    loadLabelText(parentDirectoryLabel,
                       getMessageFromBundle("messages/CloudToolsBundle", "cloud.repository.clone.parent.dir.name"));
    rootPanel.add(parentDirectoryLabel,
                  new GridConstraints(2, 0, 1, 1, GridConstraints.ANCHOR_WEST, GridConstraints.FILL_NONE, GridConstraints.SIZEPOLICY_FIXED,
                                      GridConstraints.SIZEPOLICY_FIXED, null, null, null, 0, false));
    parentDirectory = new TextFieldWithBrowseButton();
    rootPanel.add(parentDirectory, new GridConstraints(2, 1, 1, 3, GridConstraints.ANCHOR_CENTER, GridConstraints.FILL_HORIZONTAL,
                                                       GridConstraints.SIZEPOLICY_WANT_GROW, GridConstraints.SIZEPOLICY_FIXED, null, null,
                                                       null, 0, false));
    directoryNameLabel = new JLabel();
    loadLabelText(directoryNameLabel,
                  getMessageFromBundle("messages/CloudToolsBundle", "cloud.repository.clone.dir.name"));
    rootPanel.add(directoryNameLabel,
                  new GridConstraints(3, 0, 1, 1, GridConstraints.ANCHOR_WEST, GridConstraints.FILL_NONE, GridConstraints.SIZEPOLICY_FIXED,
                                      GridConstraints.SIZEPOLICY_FIXED, null, null, null, 0, false));
    directoryName = new JTextField();
    rootPanel.add(directoryName, new GridConstraints(3, 1, 1, 3, GridConstraints.ANCHOR_WEST, GridConstraints.FILL_HORIZONTAL,
                                                     GridConstraints.SIZEPOLICY_WANT_GROW, GridConstraints.SIZEPOLICY_FIXED, null,
                                                     new Dimension(150, -1), null, 0, false));
    rootPanel.add(projectSelector, new GridConstraints(0, 1, 1, 3, GridConstraints.ANCHOR_CENTER, GridConstraints.FILL_BOTH,
                                                       GridConstraints.SIZEPOLICY_CAN_GROW, GridConstraints.SIZEPOLICY_CAN_GROW,
                                                       new Dimension(200, -1), null, null, 0, false));
    final JLabel label2 = new JLabel();
    loadLabelText(label2,
                  getMessageFromBundle("messages/CloudToolsBundle", "cloud.repository.dialog.repository.label"));
    rootPanel.add(label2,
                  new GridConstraints(1, 0, 1, 1, GridConstraints.ANCHOR_WEST, GridConstraints.FILL_NONE, GridConstraints.SIZEPOLICY_FIXED,
                                      GridConstraints.SIZEPOLICY_FIXED, null, null, null, 0, false));
    rootPanel.add(repositorySelector, new GridConstraints(1, 1, 1, 1, GridConstraints.ANCHOR_CENTER, GridConstraints.FILL_HORIZONTAL,
                                                          GridConstraints.SIZEPOLICY_CAN_SHRINK | GridConstraints.SIZEPOLICY_CAN_GROW,
                                                          GridConstraints.SIZEPOLICY_CAN_SHRINK | GridConstraints.SIZEPOLICY_CAN_GROW, null,
                                                          null, null, 0, false));
    directoryNameLabel.setLabelFor(directoryName);
    label2.setLabelFor(directoryName);
  }

  private static Method cachedGetBundleMethod = null;

  private String getMessageFromBundle(String path, String key) {
    ResourceBundle bundle;
    try {
      Class<?> thisClass = this.getClass();
      if (cachedGetBundleMethod == null) {
        Class<?> dynamicBundleClass = thisClass.getClassLoader().loadClass("com.intellij.DynamicBundle");
        cachedGetBundleMethod = dynamicBundleClass.getMethod("getBundle", String.class, Class.class);
      }
      bundle = (ResourceBundle)cachedGetBundleMethod.invoke(null, path, thisClass);
    }
    catch (Exception e) {
      bundle = ResourceBundle.getBundle(path);
    }
    return bundle.getString(key);
  }

  private void loadLabelText(JLabel component, String text) {
    StringBuffer result = new StringBuffer();
    boolean haveMnemonic = false;
    char mnemonic = '\0';
    int mnemonicIndex = -1;
    for (int i = 0; i < text.length(); i++) {
      if (text.charAt(i) == '&') {
        i++;
        if (i == text.length()) break;
        if (!haveMnemonic && text.charAt(i) != '&') {
          haveMnemonic = true;
          mnemonic = text.charAt(i);
          mnemonicIndex = result.length();
        }
      }
      result.append(text.charAt(i));
    }
    component.setText(result.toString());
    if (haveMnemonic) {
      component.setDisplayedMnemonic(mnemonic);
      component.setDisplayedMnemonicIndex(mnemonicIndex);
    }
  }

  public JComponent getRootComponent() { return rootPanel; }
}