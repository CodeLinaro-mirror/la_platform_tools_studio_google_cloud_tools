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

import com.android.tools.idea.gradle.project.sync.idea.data.service.AndroidProjectKeys;
import com.google.common.collect.Maps;
import com.google.gct.login.stats.UsageTrackerService;
import com.google.gct.studio.appengine.gradle.project.IdeaAppEngineProject;
import com.google.gct.studio.util.GctStudioTracking;
import com.intellij.notification.NotificationGroup;
import com.intellij.openapi.application.RunResult;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.openapi.externalSystem.model.DataNode;
import com.intellij.openapi.externalSystem.model.Key;
import com.intellij.openapi.externalSystem.model.project.ProjectData;
import com.intellij.openapi.externalSystem.service.project.IdeModifiableModelsProvider;
import com.intellij.openapi.externalSystem.service.project.manage.AbstractProjectDataService;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.MessageType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Map;

import static com.google.gct.studio.appengine.gradle.service.AppEngineGradleProjectSetup.addAppEngineGradleFacet;
import static com.google.gct.studio.appengine.gradle.service.AppEngineGradleProjectSetup.addAppEngineRunConfiguration;
import static com.intellij.openapi.ui.MessageType.ERROR;
import static com.intellij.openapi.util.text.StringUtil.isNotEmpty;

/**
 * Add necessary configuration information to an appengine modules identified by
 * {@link com.google.gct.studio.appengine.gradle.project.AppEngineGradleProjectResolver}
 */
public class AppEngineGradleProjectDataService extends AbstractProjectDataService<IdeaAppEngineProject, Void> {
  private static final Logger LOG = Logger.getInstance(AppEngineGradleProjectDataService.class);

  // Processing weight set to force AppEngineGradleProjectDataService to run *after* all data services in the 'android' plugin.
  // TODO: move this somewhere else, maybe a keys file
  @NotNull public static final Key<IdeaAppEngineProject> IDE_APP_ENGINE_PROJECT =
    Key.create(IdeaAppEngineProject.class, AndroidProjectKeys.PROJECT_CLEANUP_MODEL.getProcessingWeight() + 10);

  private NotificationGroup myLoggingNotification;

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
                         @Nullable ProjectData projectData,
                         @NotNull Project project,
                         @NotNull IdeModifiableModelsProvider modelsProvider) {
    if (toImport.isEmpty()) {
      return;
    }

    RunResult result = new WriteCommandAction.Simple(project) {
      @Override
      protected void run() throws Throwable {
        Map<String, IdeaAppEngineProject> importModulesMap = indexByModuleName(toImport);
        for (Module module : modelsProvider.getModules()) {
          if (importModulesMap.containsKey(module.getName())) {
            addAppEngineGradleFacet(importModulesMap.get(module.getName()), module, modelsProvider);
            addAppEngineRunConfiguration(module);
            UsageTrackerService.getInstance().trackEvent(GctStudioTracking.CATEGORY, GctStudioTracking.GRADLE_IMPORT, null, null);
          }
        }
      }
    }.execute();
    Throwable error = result.getThrowable();
    if (error != null) {
      LOG.warn("Failed to set up App Engine Gradle Modules");
      syncFailed(project, error.getMessage());
    }
  }

  //TODO notify the GradleSyncState that this has failed.
  public void syncFailed(@NotNull Project project, @NotNull String message) {
    String logMsg = "Gradle sync failed";
    if (isNotEmpty(message)) {
      logMsg += String.format(": %1$s", message);
    }
    addToEventLog(project, logMsg, ERROR);
  }

  private void addToEventLog(@NotNull Project project, @NotNull String message, @NotNull MessageType type) {
    getLoggingNotification().createNotification(message, type).notify(project);
  }

  private synchronized NotificationGroup getLoggingNotification() {
    if (myLoggingNotification == null) {
      NotificationGroup registeredGroup = NotificationGroup.findRegisteredGroup("Gradle sync");
      myLoggingNotification = registeredGroup != null
        ? registeredGroup
        : NotificationGroup.logOnlyGroup("Gradle sync", PluginId.getId("com.google.gct"));
    }
    return myLoggingNotification;
  }

  @NotNull
  private static Map<String, IdeaAppEngineProject> indexByModuleName(@NotNull Collection<? extends DataNode<IdeaAppEngineProject>> dataNodes) {
    Map<String, IdeaAppEngineProject> index = Maps.newHashMap();
    for (DataNode<IdeaAppEngineProject> d : dataNodes) {
      IdeaAppEngineProject appEngineProject = d.getData();
      index.put(appEngineProject.getModuleName(), appEngineProject);
    }
    return index;
  }
}
