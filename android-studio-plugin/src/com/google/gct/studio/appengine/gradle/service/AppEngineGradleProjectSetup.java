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
package com.google.gct.studio.appengine.gradle.service;

import com.google.gct.studio.appengine.gradle.facet.AppEngineConfigurationProperties;
import com.google.gct.studio.appengine.gradle.facet.AppEngineGradleFacet;
import com.google.gct.studio.appengine.gradle.project.IdeaAppEngineProject;
import com.google.gct.studio.appengine.run.AppEngineRunConfiguration;
import com.google.gct.studio.appengine.run.AppEngineRunConfigurationType;
import com.intellij.execution.RunManagerEx;
import com.intellij.execution.RunnerAndConfigurationSettings;
import com.intellij.execution.configurations.RunConfiguration;
import com.intellij.facet.FacetManager;
import com.intellij.facet.ModifiableFacetModel;
import com.intellij.openapi.externalSystem.service.project.IdeModifiableModelsProvider;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.roots.ExternalProjectSystemRegistry;
import org.jetbrains.annotations.NotNull;

/**
 * Defines common steps to setup AppEngine modules
 */
public class AppEngineGradleProjectSetup {
  @NotNull
  public static AppEngineGradleFacet addAppEngineGradleFacet(@NotNull IdeaAppEngineProject ideaAppEngineProject,
                                                             @NotNull Module appEngineModule,
                                                             @NotNull IdeModifiableModelsProvider modelsProvider) {
    // See https://code.google.com/p/android/issues/detail?id=215686
    ModifiableFacetModel model = modelsProvider.getModifiableFacetModel(appEngineModule); // The model gets committed after sync ends.
    FacetManager facetManager = FacetManager.getInstance(appEngineModule);

    AppEngineGradleFacet facet = AppEngineGradleFacet.getInstance(appEngineModule);
    if (facet == null) {
      //Module does not have AppEngine-Gradle facet. Create one and add it.
      facet = facetManager.createFacet(AppEngineGradleFacet.getFacetType(), AppEngineGradleFacet.NAME, null);
      model.addFacet(facet, ExternalProjectSystemRegistry.getInstance().getExternalSource(appEngineModule));
    }

    //deserialize state from ideaAppEngineProject into facet config.
    AppEngineConfigurationProperties state = facet.getConfiguration().getState();
    if (state != null) {
      state.APPENGINE_SDKROOT = ideaAppEngineProject.getDelegate().getAppEngineSdkRoot();
      state.HTTP_ADDRESS = ideaAppEngineProject.getDelegate().getHttpAddress();
      state.HTTP_PORT = ideaAppEngineProject.getDelegate().getHttpPort();
      state.JVM_FLAGS.clear();
      for (String flag : ideaAppEngineProject.getDelegate().getJvmFlags()) {
        state.JVM_FLAGS.add(flag);
      }
      state.WAR_DIR = ideaAppEngineProject.getDelegate().getWarDir().getAbsolutePath();
      state.WEB_APP_DIR = ideaAppEngineProject.getDelegate().getWebAppDir().getAbsolutePath();
      state.DISABLE_UPDATE_CHECK = ideaAppEngineProject.getDelegate().isDisableUpdateCheck();
    }
    return facet;
  }

  public static void addAppEngineRunConfiguration(@NotNull Module appEngineModule) {
    RunManagerEx runManager = RunManagerEx.getInstanceEx(appEngineModule.getProject());
    for (RunConfiguration configuration : runManager.getAllConfigurationsList()) {
      if (configuration.getName().equals(appEngineModule.getName())) {
        // TODO, we might want to check if this module already has a run configuration configured instead of the name
        return;
      }
    }
    RunnerAndConfigurationSettings settings =
      runManager.createRunConfiguration(appEngineModule.getName(), AppEngineRunConfigurationType.getInstance().getFactory());
    settings.setSingleton(true);
    AppEngineRunConfiguration configuration = (AppEngineRunConfiguration)settings.getConfiguration();
    configuration.setModule(appEngineModule);
    // pull configuration out of gradle
    configuration.setSyncWithGradle(true);
    runManager.addConfiguration(settings, false);
  }
}
