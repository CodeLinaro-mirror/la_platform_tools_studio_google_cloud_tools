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
package com.google.gct.studio.appengine.wizard;


import com.android.tools.idea.templates.Parameter;
import com.android.tools.idea.templates.TemplateMetadata;
import com.android.tools.idea.ui.ApiComboBoxItem;
import com.android.tools.idea.ui.properties.BindingsManager;
import com.android.tools.idea.ui.properties.ListenerManager;
import com.android.tools.idea.ui.properties.core.ObservableBool;
import com.android.tools.idea.ui.properties.expressions.Expression;
import com.android.tools.idea.ui.properties.swing.SelectedItemProperty;
import com.android.tools.idea.ui.properties.swing.TextProperty;
import com.android.tools.idea.ui.validation.Validator;
import com.android.tools.idea.ui.validation.ValidatorPanel;
import com.android.tools.idea.ui.validation.validators.PathValidator;
import com.android.tools.idea.ui.wizard.StudioWizardStepPanel;
import com.android.tools.idea.ui.wizard.WizardUtils;
import com.android.tools.idea.wizard.model.ModelWizard;
import com.android.tools.idea.wizard.model.ModelWizardStep;
import com.android.tools.idea.wizard.model.SkippableWizardStep;
import com.android.tools.swing.util.FormScalingUtil;
import com.google.common.base.Strings;
import com.google.common.collect.Lists;
import com.google.gct.studio.util.GctStudioBundle;
import com.intellij.ide.BrowserUtil;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.roots.ModuleRootManager;
import icons.GoogleCloudToolsIcons;
import org.jetbrains.android.facet.AndroidFacet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import javax.swing.event.HyperlinkEvent;
import java.io.File;
import java.util.Collection;
import java.util.List;

/**
 * Represents a step in the "create a new AppEngine module" wizard process.
 */
public class CloudModuleStep extends SkippableWizardStep<CloudModuleModel> {
  private JPanel myPanel;
  private JTextField myPackageNameField;
  private JTextField myModuleNameField;
  private JComboBox myClientModuleCombo;
  private JEditorPane myModuleDescriptionText;
  private JComboBox myModuleTypesCombo;
  private JLabel myModuleTypeIcon;

  @NotNull private final List<CloudTemplateUtils.TemplateInfo> CLOUD_TEMPLATES = CloudTemplateUtils.getTemplates();
  @NotNull private final StudioWizardStepPanel myRootPanel;
  @NotNull private final ValidatorPanel myValidatorPanel;

  @NotNull private final BindingsManager myBindings = new BindingsManager();
  @NotNull private final ListenerManager myListeners = new ListenerManager();

  public CloudModuleStep(@NotNull CloudModuleModel model) {
    super(model, GctStudioBundle.message("appengine.wizard.step_title"));

    myBindings.bindTwoWay(new TextProperty(myModuleNameField), model.moduleName());
    myBindings.bindTwoWay(new TextProperty(myPackageNameField), model.packageName());
    myBindings.bindTwoWay(model.clientModule(), new SelectedItemProperty<>(myClientModuleCombo));
    myBindings.bindTwoWay(model.moduleType(), new SelectedItemProperty<>(myModuleTypesCombo));

    myValidatorPanel = new ValidatorPanel(this, myPanel);
    myValidatorPanel.registerValidator(model.moduleName(), moduleName ->
      moduleName.isEmpty()
      ? new Validator.Result(Validator.Severity.ERROR, GctStudioBundle.message("appengine.wizard.please_select_module_name"))
      : Validator.Result.OK);

    Expression<File> locationFile = model.moduleName().transform((String str) -> new File(model.getProject().getBasePath(), str));
    myValidatorPanel.registerValidator(locationFile, PathValidator.createDefault("module location"));

    myValidatorPanel.registerValidator(model.packageName(),
                                       value -> Validator.Result.fromNullableMessage(WizardUtils.validatePackageName(value)));

    myValidatorPanel.registerValidator(model.moduleType(), moduleType ->
      moduleType.isPresent()
      ? Validator.Result.OK
      : new Validator.Result(Validator.Severity.ERROR, GctStudioBundle.message("appengine.wizard.please_select_module_type")));

    myValidatorPanel.registerValidator(model.clientModule(), clientModuleName ->
      clientModuleName.isPresent()
      ? Validator.Result.OK
      : new Validator.Result(Validator.Severity.ERROR, GctStudioBundle.message("appengine.wizard.please_select_client_module")));

    myListeners.listenAndFire(model.moduleType(), sender -> {
      ApiComboBoxItem<File> moduleType =  model.moduleType().getValueOrNull();
      File templateFile = moduleType == null ? null : moduleType.getData();
      if (templateFile != null) {
        setModuleDescriptionText(templateFile);
        setModuleTypeIcon(templateFile);
      }
    });

    myRootPanel = new StudioWizardStepPanel(myValidatorPanel, GctStudioBundle.message("appengine.wizard.step_body"));
    FormScalingUtil.scaleComponentTree(this.getClass(), myRootPanel);
  }

  @Override
  public void dispose() {
    myBindings.releaseAll();
    myListeners.releaseAll();
  }

  @NotNull
  @Override
  protected JComponent getComponent() {
    return myRootPanel;
  }

  @Nullable
  @Override
  protected JComponent getPreferredFocusComponent() {
    return myModuleTypesCombo;
  }

  @NotNull
  @Override
  public Collection<? extends ModelWizardStep> createDependentSteps() {
    return Lists.newArrayList();
  }

  @Override
  protected void onWizardStarting(@NotNull ModelWizard.Facade wizard) {
    initModuleTypesCombo();
    initClientModuleCombo();

    myModuleDescriptionText.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true);
    myModuleDescriptionText.setFont(UIManager.getFont("Label.font"));
    myModuleDescriptionText.addHyperlinkListener(e -> {
      if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED) {
        assert e.getURL() != null;
        BrowserUtil.browse(e.getURL().toString());
      }
    });

    myClientModuleCombo.setName("ClientModule");

    myModuleTypesCombo.setSelectedIndex(0);
    // Automatically select the client module if only one option exists. Otherwise
    // force users to choose one for themselves.
    myClientModuleCombo.setSelectedIndex(myClientModuleCombo.getItemCount() == 1 ? 0 : -1);
  }

  @NotNull
  @Override
  protected ObservableBool canGoForward() {
    return myValidatorPanel.hasErrors().not();
  }

  // Suppress unchecked call to 'addItem(E)'
  @SuppressWarnings("unchecked")
  private void initModuleTypesCombo() {
    for (CloudTemplateUtils.TemplateInfo template :  CLOUD_TEMPLATES) {
      myModuleTypesCombo.addItem(new ApiComboBoxItem(template.getFile(), template.getMetadata().getTitle(), 1, 1));
    }
  }

  // Suppress unchecked call to 'addItem(E)'
  @SuppressWarnings("unchecked")
  private void initClientModuleCombo() {
    final Module[] modules = ModuleManager.getInstance(getModel().getProject()).getModules();
    for (Module module : modules) {
      final AndroidFacet facet = AndroidFacet.getInstance(module);
      if (facet != null && ModuleRootManager.getInstance(module).getContentRoots().length > 0) {
        String moduleNameLabel = module.getName();
        if (facet.getManifest() != null) {
          final String packageName = facet.getManifest().getPackage().getValue();
          if (!Strings.isNullOrEmpty(packageName)) {
            moduleNameLabel += String.format(" (%s)", packageName);
          }
        }
        myClientModuleCombo.addItem(new ApiComboBoxItem(module.getName(), moduleNameLabel, 1, 1));
      }
    }
  }

  private void setModuleDescriptionText(@NotNull File templateFile) {
    Parameter docUrlParam = null;
    TemplateMetadata metadata = null;
    for (CloudTemplateUtils.TemplateInfo templateInfo : CLOUD_TEMPLATES) {
      if (templateFile == templateInfo.getFile()) {
        metadata = templateInfo.getMetadata();
        assert metadata != null;
        docUrlParam = metadata.getParameter(CloudModuleUtils.ATTR_DOC_URL);
      }
    }
    assert metadata != null;
    assert docUrlParam != null;
    myModuleDescriptionText.setText(GctStudioBundle.message("appengine.wizard.module_type_description", docUrlParam.initial, metadata.getTitle()));
  }

  private void setModuleTypeIcon(@NotNull File templateFile) {
    for (CloudTemplateUtils.TemplateInfo templateInfo : CLOUD_TEMPLATES) {
      if (templateFile == templateInfo.getFile()) {
        TemplateMetadata metadata = templateInfo.getMetadata();
        Parameter docUrlParam = metadata.getParameter(CloudModuleUtils.ATTR_MODULE_TYPE);
        if (docUrlParam != null && docUrlParam.initial != null) {
          if (docUrlParam.initial.equals("Servlet")) {
            myModuleTypeIcon.setIcon(GoogleCloudToolsIcons.SERVLET_CARD);
          } else if (docUrlParam.initial.equals("Endpoints")) {
            myModuleTypeIcon.setIcon(GoogleCloudToolsIcons.ENDPOINTS_CARD);
          } else if (docUrlParam.initial.equals("Gcm")) {
            myModuleTypeIcon.setIcon(GoogleCloudToolsIcons.GCM_CARD);
          }
        }
      }
    }
  }
}
