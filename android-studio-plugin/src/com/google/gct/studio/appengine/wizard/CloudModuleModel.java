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

import com.android.tools.idea.npw.WizardUtils;
import com.android.tools.idea.ui.ApiComboBoxItem;
import com.android.tools.idea.ui.properties.core.OptionalProperty;
import com.android.tools.idea.ui.properties.core.OptionalValueProperty;
import com.android.tools.idea.ui.properties.core.StringProperty;
import com.android.tools.idea.ui.properties.core.StringValueProperty;
import com.android.tools.idea.wizard.model.WizardModel;
import com.google.common.base.Strings;
import com.google.gct.studio.util.GctStudioBundle;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;

import java.io.File;

public final class CloudModuleModel extends WizardModel {

  @NotNull private final StringProperty myModuleName = new StringValueProperty();
  @NotNull private final StringProperty myPackageName = new StringValueProperty();
  @NotNull private final Project myProject;
  @NotNull private final OptionalProperty<ApiComboBoxItem<File>> myModuleType = new OptionalValueProperty<>();
  @NotNull private final OptionalProperty<ApiComboBoxItem<String>> myClientModule = new OptionalValueProperty<>();

  { // Default init constructor
    myModuleName.addConstraint(String::trim);
    myPackageName.addConstraint(String::trim);
  }

  public CloudModuleModel(@NotNull Project project) {
    myProject = project;
    myModuleName.set(getUniqueModuleName(project));

    String userName = System.getProperty("user.name");
    myPackageName.set(
      Strings.isNullOrEmpty(userName) ?
      GctStudioBundle.message("appengine.wizard.prefilled_package_name") :
      GctStudioBundle.message("appengine.wizard.prefilled_user_package_name", userName));
  }

  @NotNull
  public Project getProject() {
    return myProject;
  }

  @NotNull
  public StringProperty moduleName() {
    return myModuleName;
  }

  @NotNull
  public StringProperty packageName() {
    return myPackageName;
  }

  @NotNull
  public OptionalProperty<ApiComboBoxItem<File>> moduleType() {
    return myModuleType;
  }

  @NotNull
  public OptionalProperty<ApiComboBoxItem<String>> clientModule() {
    return myClientModule;
  }

  @Override
  protected void handleFinished() {
    final File templateFile = myModuleType.getValue().getData();
    final String newModuleName = myModuleName.get();
    final String packageName = myPackageName.get();
    final String clientModuleName = myClientModule.getValue().getData();

    CloudModuleUtils.createModule(myProject, templateFile, newModuleName, packageName, clientModuleName);
  }

  private static String getUniqueModuleName(Project project) {
    String moduleName = GctStudioBundle.message("appengine.wizard.prefilled_module_name");

    int i = 2;
    String uniqueModuleName = moduleName;
    while (!WizardUtils.isUniqueModuleName(uniqueModuleName, project)) {
      uniqueModuleName = moduleName + Integer.toString(i);
      i++;
    }

    return uniqueModuleName;
  }
}
