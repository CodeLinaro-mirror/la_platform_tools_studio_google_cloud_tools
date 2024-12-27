/*
 * Copyright (C) 2017 The Android Open Source Project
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

package com.google.gct.studio.deploy;

import com.google.api.client.auth.oauth2.Credential;
import com.google.api.services.appengine.v1.model.Location;
import com.google.gct.idea.appengine.admin.AppEngineAdminService;
import com.google.gct.idea.appengine.admin.AppEngineLocationSelectorItem;
import com.google.gct.idea.appengine.admin.GoogleApiException;
import com.google.gct.idea.ui.BrowserOpeningHyperLinkListener;
import com.google.gct.studio.util.GctStudioBundle;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.ProjectManager;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.ui.JBColor;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.awt.event.ItemEvent;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextPane;
import javax.swing.plaf.FontUIResource;
import javax.swing.text.StyleContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Dialog that allows creation of an App Engine Application. Instances of this class are scoped to a
 * single Application.
 */
public class AppEngineApplicationCreateDialog extends DialogWrapper {

  private final static String LOCATIONS_DOCUMENTATION_URL
    = "https://cloud.google.com/docs/geography-and-regions";
  private final static String FLEX_DOCUMENTATION_URL
    = "https://cloud.google.com/appengine/docs/flexible";
  private final static String STANDARD_DOCUMENTATION_URL
    = "https://cloud.google.com/appengine/docs/about-the-standard-environment";
  private static final String HTML_OPEN_TAG = "<html><font face='sans' size='-1'>";
  private static final String HTML_CLOSE_TAG = "</font></html>";

  private JPanel panel;
  private JTextPane instructionsTextPane;
  private JComboBox<AppEngineLocationSelectorItem> regionComboBox;
  private JTextPane statusPane;
  private JTextPane regionDetailPane;

  private final Credential userCredential;
  private final String gcpProjectId;

  public AppEngineApplicationCreateDialog(@NotNull Component parent, @NotNull String gcpProjectId,
                                          @NotNull Credential userCredential) {
    super(parent, false);
    try {
      setupUI();
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
    this.gcpProjectId = gcpProjectId;
    this.userCredential = userCredential;
    init();
  }

  @Override
  protected void init() {
    super.init();

    setTitle(GctStudioBundle.message("appengine.application.region.select"));
    refreshLocationsSelector();

    regionComboBox.addItemListener((event) -> {
      if (event.getStateChange() == ItemEvent.SELECTED) {
        updateLocationDetailMessage();
      }
    });

    regionDetailPane.addHyperlinkListener(new BrowserOpeningHyperLinkListener());
    instructionsTextPane.addHyperlinkListener(new BrowserOpeningHyperLinkListener());
    instructionsTextPane.setText(HTML_OPEN_TAG
                                 + GctStudioBundle.message("appengine.application.create.instructions") + "<p>"
                                 + GctStudioBundle.message("appengine.application.create.documentation",
                                                           "<a href=\"" + LOCATIONS_DOCUMENTATION_URL + "\">", "</a>")
                                 + "</p>" + HTML_CLOSE_TAG);
  }

  @Override
  protected void doOKAction() {
    final Location selectedLocation
      = ((AppEngineLocationSelectorItem)regionComboBox.getSelectedItem()).getLocation();

    // show loading state
    disable();

    try {
      // attempt to create the application, and close the dialog if successful
      ProgressManager.getInstance().runProcessWithProgressSynchronously(() ->
                                                                          AppEngineAdminService.getInstance().createApplication(
                                                                            selectedLocation.getLocationId(), gcpProjectId, userCredential),
                                                                        GctStudioBundle.message("appengine.application.create.loading",
                                                                                                selectedLocation.getLocationId()),
                                                                        true /* cancellable */,
                                                                        ProjectManager.getInstance().getDefaultProject());

      close(OK_EXIT_CODE);

    } catch (IOException e) {
      setStatusMessage(GctStudioBundle.message("appengine.application.create.error.transient"), true);

    } catch (GoogleApiException e) {
      setStatusMessage(e.getMessage(), true);

    } catch (Exception e) {
      throw new RuntimeException(e);

    } finally {
      enable();
    }
  }

  private void setStatusMessageAsync(final String message, final boolean isError) {
    ApplicationManager.getApplication().invokeLater(() -> setStatusMessage(message, isError),
                                                    ModalityState.stateForComponent(AppEngineApplicationCreateDialog.this.getContentPane()));
  }

  private void setStatusMessage(String message, boolean isError) {
    statusPane.setText(message);
    statusPane.setForeground(isError ? JBColor.red : JBColor.black);
    statusPane.setVisible(true);
  }

  /**
   * Refreshes the locations combo box. This method should be called from the event dispatch thread.
   */
  private void refreshLocationsSelector() {
    // show loading state
    disable();
    regionComboBox.removeAllItems();

    ApplicationManager.getApplication().executeOnPooledThread(() -> {
      final List<Location> appEngineRegions;
      try {
        appEngineRegions = AppEngineAdminService.getInstance()
          .getAllAppEngineLocations(userCredential);
      } catch (IOException | GoogleApiException e) {
        setStatusMessageAsync(GctStudioBundle.message("appengine.application.region.list.fetch.error"),
                              true);
        enable();
        return;
      }

      // perform the actual UI updates on the event dispatch thread
      ApplicationManager.getApplication().invokeLater(() -> {
        for (Location location : appEngineRegions) {
          regionComboBox.addItem(new AppEngineLocationSelectorItem(location));
        }
        enable();
      }, ModalityState.stateForComponent(AppEngineApplicationCreateDialog.this.getContentPane()));
    });
  }

  private void disable() {
    regionComboBox.setEnabled(false);
    setOKActionEnabled(false);
  }

  private void enable() {
    regionComboBox.setEnabled(true);
    setOKActionEnabled(true);
  }

  private void updateLocationDetailMessage() {
    AppEngineLocationSelectorItem item
      = (AppEngineLocationSelectorItem)regionComboBox.getSelectedItem();

    String displayText = HTML_OPEN_TAG +
                         GctStudioBundle.message("appengine.application.region.supported.environments",
                                                 "<strong>" + item.getLocation().getLocationId() + "</strong>") + "<ul>";

    if (item.isStandardSupported()) {
      displayText += "<li>" + GctStudioBundle.message("appengine.application.region.supports.standard",
                                                      "<a href=\"" + STANDARD_DOCUMENTATION_URL + "\">", "</a>")
                     + "</li>";
    }
    if (item.isFlexSupported()) {
      displayText += "<li>" + GctStudioBundle.message("appengine.application.region.supports.flex",
                                                      "<a href=\"" + FLEX_DOCUMENTATION_URL + "\">", "</a>")
                     + "</li>";
    }

    displayText += "</ul>" + HTML_CLOSE_TAG;
    regionDetailPane.setText(displayText);
  }

  @Nullable
  @Override
  protected JComponent createCenterPanel() {
    return panel;
  }

  private void setupUI() {
    panel = new JPanel();
    panel.setLayout(new GridLayoutManager(4, 1, new Insets(0, 0, 0, 0), -1, -1));
    panel.setPreferredSize(new Dimension(500, 150));
    panel.setRequestFocusEnabled(true);
    instructionsTextPane = new JTextPane();
    instructionsTextPane.setContentType("text/html");
    instructionsTextPane.setEditable(false);
    instructionsTextPane.setEnabled(true);
    instructionsTextPane.setFocusable(false);
    instructionsTextPane.setMargin(new Insets(3, 3, 10, 3));
    instructionsTextPane.setOpaque(false);
    instructionsTextPane.setText("<html>\n  <head>\n    \n  </head>\n  <body>\n  </body>\n</html>\n");
    panel.add(instructionsTextPane, new GridConstraints(0, 0, 1, 1, GridConstraints.ANCHOR_CENTER, GridConstraints.FILL_BOTH, 1,
                                                        GridConstraints.SIZEPOLICY_WANT_GROW, null, null, null, 0, false));
    regionComboBox = new JComboBox();
    regionComboBox.setEnabled(true);
    Font regionComboBoxFont = getFont(null, -1, -1, regionComboBox.getFont());
    if (regionComboBoxFont != null) regionComboBox.setFont(regionComboBoxFont);
    final DefaultComboBoxModel defaultComboBoxModel1 = new DefaultComboBoxModel();
    regionComboBox.setModel(defaultComboBoxModel1);
    panel.add(regionComboBox, new GridConstraints(2, 0, 1, 1, GridConstraints.ANCHOR_CENTER, GridConstraints.FILL_HORIZONTAL, 1,
                                                  GridConstraints.SIZEPOLICY_FIXED, new Dimension(200, -1), null, null, 0, false));
    statusPane = new JTextPane();
    statusPane.setEditable(false);
    statusPane.setFocusable(false);
    statusPane.setOpaque(false);
    statusPane.setText("");
    statusPane.setVisible(false);
    panel.add(statusPane, new GridConstraints(1, 0, 1, 1, GridConstraints.ANCHOR_CENTER, GridConstraints.FILL_BOTH, 1,
                                              GridConstraints.SIZEPOLICY_WANT_GROW, null, null, null, 0, false));
    regionDetailPane = new JTextPane();
    regionDetailPane.setContentType("text/html");
    regionDetailPane.setEditable(false);
    regionDetailPane.setFocusable(false);
    regionDetailPane.setMargin(new Insets(10, 3, 3, 3));
    regionDetailPane.setOpaque(false);
    panel.add(regionDetailPane, new GridConstraints(3, 0, 1, 1, GridConstraints.ANCHOR_CENTER, GridConstraints.FILL_BOTH,
                                                    GridConstraints.SIZEPOLICY_CAN_SHRINK | GridConstraints.SIZEPOLICY_CAN_GROW,
                                                    GridConstraints.SIZEPOLICY_WANT_GROW, new Dimension(300, -1), null, null, 2, false));
  }

  private Font getFont(String fontName, int style, int size, Font currentFont) {
    if (currentFont == null) return null;
    String resultName;
    if (fontName == null) {
      resultName = currentFont.getName();
    }
    else {
      Font testFont = new Font(fontName, Font.PLAIN, 10);
      if (testFont.canDisplay('a') && testFont.canDisplay('1')) {
        resultName = fontName;
      }
      else {
        resultName = currentFont.getName();
      }
    }
    Font font = new Font(resultName, style >= 0 ? style : currentFont.getStyle(), size >= 0 ? size : currentFont.getSize());
    boolean isMac = System.getProperty("os.name", "").toLowerCase(Locale.ENGLISH).startsWith("mac");
    Font fontWithFallback = isMac
                            ? new Font(font.getFamily(), font.getStyle(), font.getSize())
                            : new StyleContext().getFont(font.getFamily(), font.getStyle(), font.getSize());
    return fontWithFallback instanceof FontUIResource ? fontWithFallback : new FontUIResource(fontWithFallback);
  }

  public JComponent getRootComponent() { return panel; }
}
