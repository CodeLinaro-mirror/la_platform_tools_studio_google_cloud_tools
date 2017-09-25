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

import com.android.tools.idea.gradle.project.sync.ng.ExtraGradleSyncJavaModels;
import com.android.tools.idea.gradle.project.sync.ng.GradleModuleModels;
import com.android.tools.idea.gradle.project.sync.ng.caching.CachedModuleModels;
import com.google.appengine.gradle.model.AppEngineModel;
import com.google.gct.login.stats.UsageTrackerService;
import com.google.gct.studio.appengine.gradle.project.IdeaAppEngineProject;
import com.intellij.openapi.externalSystem.service.project.IdeModifiableModelsProvider;
import com.intellij.openapi.module.Module;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.Collections;
import java.util.Set;

import static com.android.tools.idea.gradle.util.GradleProjects.findModuleRootFolderPath;
import static com.google.gct.studio.appengine.gradle.service.AppEngineGradleProjectSetup.addAppEngineGradleFacet;
import static com.google.gct.studio.appengine.gradle.service.AppEngineGradleProjectSetup.addAppEngineRunConfiguration;
import static com.google.gct.studio.util.GctStudioTracking.CATEGORY;
import static com.google.gct.studio.util.GctStudioTracking.GRADLE_IMPORT;

/**
 * App Engine extension point for new "Gradle Sync" infrastructure.
 */
public class AppEngineModels extends ExtraGradleSyncJavaModels {
  @Override
  public void applyModelsToModule(@NotNull GradleModuleModels moduleModels,
                                  @NotNull Module module,
                                  @NotNull IdeModifiableModelsProvider modelsProvider) {
    AppEngineModel appEngineModel = moduleModels.findModel(AppEngineModel.class);
    if (appEngineModel != null) {
      File moduleRootFolderPath = findModuleRootFolderPath(module);
      assert moduleRootFolderPath != null;
      IdeaAppEngineProject appEngineProject = new IdeaAppEngineProject(moduleModels.getModuleName(), moduleRootFolderPath, appEngineModel);
      addAppEngineGradleFacet(appEngineProject, module, modelsProvider);
      addAppEngineRunConfiguration(module);
      UsageTrackerService.getInstance().trackEvent(CATEGORY, GRADLE_IMPORT, null, null);
    }
  }

  @Override
  public void addModelsToCache(@NotNull Module module, @NotNull CachedModuleModels cache) {
    // Nothing to do. The state of IdeaAppEngineProject is stored in AppEngineGradleFacet.
  }

  @Override
  @NotNull
  public Set<Class<?>> getModelTypes() {
    return Collections.singleton(AppEngineModel.class);
  }
}
