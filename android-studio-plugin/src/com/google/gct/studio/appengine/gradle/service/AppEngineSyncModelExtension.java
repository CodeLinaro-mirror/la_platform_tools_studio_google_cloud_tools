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
package com.google.gct.studio.appengine.gradle.service;

import com.android.tools.idea.gradle.project.sync.ng.ExtraJavaSyncModelExtension;
import com.android.tools.idea.gradle.project.sync.ng.SyncAction;
import com.google.appengine.gradle.model.AppEngineModel;
import com.google.common.collect.Sets;
import com.google.gct.login.stats.UsageTrackerService;
import com.google.gct.studio.appengine.gradle.project.IdeaAppEngineProject;
import com.google.gct.studio.util.GctStudioTracking;
import com.intellij.openapi.externalSystem.service.project.IdeModifiableModelsProvider;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.Collections;
import java.util.Set;

import static com.android.tools.idea.gradle.util.GradleProjects.findModuleRootFolderPath;
import static com.google.gct.studio.appengine.gradle.service.AppEngineGradleProjectSetup.addAppEngineGradleFacet;
import static com.google.gct.studio.appengine.gradle.service.AppEngineGradleProjectSetup.addAppEngineRunConfiguration;

/**
 * AppEngine extension point for new sync.
 * This class defines extra models to request and extra steps to setup for AppEngine modules.
 */
public class AppEngineSyncModelExtension implements ExtraJavaSyncModelExtension {
  @Override
  public void setupExtraModels(@NotNull SyncAction.ModuleModels moduleModels,
                               @NotNull Project project,
                               @NotNull Module module,
                               @NotNull IdeModifiableModelsProvider modelsProvider) {
    AppEngineModel appEngineModel = moduleModels.findModel(AppEngineModel.class);
    if (appEngineModel != null) {
      File moduleRootFolderPath = findModuleRootFolderPath(module);
      assert moduleRootFolderPath != null;
      IdeaAppEngineProject ideaAppEngineProject =
        new IdeaAppEngineProject(moduleModels.getModuleName(), moduleRootFolderPath, appEngineModel);
      addAppEngineGradleFacet(ideaAppEngineProject, module, modelsProvider);
      addAppEngineRunConfiguration(module);
      UsageTrackerService.getInstance().trackEvent(GctStudioTracking.CATEGORY, GctStudioTracking.GRADLE_IMPORT, null, null);
    }
  }

  @Override
  @NotNull
  public Set<Class<?>> getExtraProjectModelClasses() {
    return Sets.newHashSet(AppEngineModel.class);
  }

  @Override
  @NotNull
  public Set<Class<?>> getToolingExtensionsClasses() {
    return Collections.emptySet();
  }
}
