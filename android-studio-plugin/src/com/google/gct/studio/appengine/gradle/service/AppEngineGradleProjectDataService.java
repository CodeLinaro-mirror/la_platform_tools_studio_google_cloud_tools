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

import static com.google.gct.studio.appengine.gradle.service.AppEngineGradleProjectSetup.addAppEngineGradleFacet;
import static com.google.gct.studio.appengine.gradle.service.AppEngineGradleProjectSetup.addAppEngineRunConfiguration;

import com.android.tools.idea.gradle.project.sync.idea.data.service.ModuleModelDataService;
import com.google.gct.studio.appengine.gradle.project.IdeaAppEngineProject;
import com.intellij.openapi.externalSystem.model.DataNode;
import com.intellij.openapi.externalSystem.model.Key;
import com.intellij.openapi.externalSystem.service.project.IdeModifiableModelsProvider;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import java.util.Collection;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Add necessary configuration information to an appengine modules identified by
 * {@link com.google.gct.studio.appengine.gradle.project.AppEngineGradleProjectResolver}
 */
public class AppEngineGradleProjectDataService extends ModuleModelDataService<IdeaAppEngineProject> {
  // Processing weight set to force AppEngineGradleProjectDataService to run *after* all data services in the 'android' plugin.
  // TODO: move this somewhere else, maybe a keys file
  @NotNull public static final Key<IdeaAppEngineProject> IDE_APP_ENGINE_PROJECT =
    Key.create(IdeaAppEngineProject.class, 1000 /* process after Android studio data objects */);

  @NotNull
  @Override
  public Key<IdeaAppEngineProject> getTargetDataKey() {
    return IDE_APP_ENGINE_PROJECT;
  }

  /**
   * Add facet to App Engine module on imported modules
   */
  @Override
  public void importData(@NotNull Collection<? extends DataNode<IdeaAppEngineProject>> toImport,
                         @Nullable Project project,
                         @NotNull IdeModifiableModelsProvider modelsProvider,
                         @NotNull Map<String, DataNode<IdeaAppEngineProject>> importModulesMap) {
    if (toImport.isEmpty()) {
      return;
    }

    for (Module module : modelsProvider.getModules()) {
      if (importModulesMap.containsKey(module.getName())) {
        addAppEngineGradleFacet(importModulesMap.get(module.getName()).getData(), module, modelsProvider);
        addAppEngineRunConfiguration(module);
      }
    }
  }
}
