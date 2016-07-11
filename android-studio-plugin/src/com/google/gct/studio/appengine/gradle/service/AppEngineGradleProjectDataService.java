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

import com.android.tools.idea.gradle.AndroidProjectKeys;
import com.android.tools.idea.gradle.JavaProject;
import com.android.tools.idea.gradle.facet.JavaGradleFacet;
import com.google.common.collect.Maps;
import com.google.gct.login.stats.UsageTrackerService;
import com.google.gct.studio.appengine.gradle.facet.AppEngineConfigurationProperties;
import com.google.gct.studio.appengine.gradle.facet.AppEngineGradleFacet;
import com.google.gct.studio.appengine.gradle.project.IdeaAppEngineProject;
import com.google.gct.studio.appengine.run.AppEngineRunConfiguration;
import com.google.gct.studio.appengine.run.AppEngineRunConfigurationType;
import com.google.gct.studio.util.GctStudioTracking;
import com.intellij.execution.RunManagerEx;
import com.intellij.execution.RunnerAndConfigurationSettings;
import com.intellij.execution.configurations.RunConfiguration;
import com.intellij.facet.FacetManager;
import com.intellij.facet.ModifiableFacetModel;
import com.intellij.notification.NotificationGroup;
import com.intellij.openapi.application.RunResult;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.externalSystem.model.DataNode;
import com.intellij.openapi.externalSystem.model.Key;
import com.intellij.openapi.externalSystem.model.project.ProjectData;
import com.intellij.openapi.externalSystem.service.project.IdeModifiableModelsProvider;
import com.intellij.openapi.externalSystem.service.project.manage.AbstractProjectDataService;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ContentEntry;
import com.intellij.openapi.roots.ModifiableRootModel;
import com.intellij.openapi.ui.MessageType;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.Collection;
import java.util.Map;

import static com.android.tools.idea.gradle.util.Facets.findFacet;
import static com.android.tools.idea.gradle.util.FilePaths.pathToIdeaUrl;
import static com.intellij.openapi.ui.MessageType.ERROR;
import static com.intellij.openapi.util.io.FileUtil.isAncestor;
import static com.intellij.openapi.util.text.StringUtil.isNotEmpty;
import static com.intellij.openapi.vfs.VfsUtilCore.virtualToIoFile;

/**
 * Add necessary configuration information to an appengine modules identified by
 * {@link com.google.gct.studio.appengine.gradle.project.AppEngineGradleProjectResolver}
 */
public class AppEngineGradleProjectDataService extends AbstractProjectDataService<IdeaAppEngineProject, Void> {
  private static final Logger LOG = Logger.getInstance(AppEngineGradleProjectDataService.class);

  // Processing weight set to force AppEngineGradleProjectDataService to run *after* all data services in the 'android' plugin.
  // TODO: move this somewhere else, maybe a keys file
  @NotNull public static final Key<IdeaAppEngineProject> IDE_APP_ENGINE_PROJECT =
    Key.create(IdeaAppEngineProject.class, AndroidProjectKeys.IMPORTED_MODULE.getProcessingWeight() + 10);

  private static final String[] FOLDERS_IN_BUILD_TO_EXCLUDE =
    {"classes", "client-libs", "dependency-cache", "discovery-docs", "exploded-app", "libs", "reports", "test-results", "tmp"};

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
  public void importData(@NotNull Collection<DataNode<IdeaAppEngineProject>> toImport,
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
            unhideGeneratedSourceFolder(module, modelsProvider);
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
      myLoggingNotification = registeredGroup != null ? registeredGroup : NotificationGroup.logOnlyGroup("Gradle sync");
    }
    return myLoggingNotification;
  }

  @NotNull
  private static AppEngineGradleFacet addAppEngineGradleFacet(@NotNull IdeaAppEngineProject ideaAppEngineProject,
                                                              @NotNull Module appEngineModule,
                                                              @NotNull IdeModifiableModelsProvider modelsProvider) {
    // See https://code.google.com/p/android/issues/detail?id=215686
    ModifiableFacetModel model = modelsProvider.getModifiableFacetModel(appEngineModule); // The model gets committed after sync ends.
    FacetManager facetManager = FacetManager.getInstance(appEngineModule);

    AppEngineGradleFacet facet = AppEngineGradleFacet.getInstance(appEngineModule);
    if (facet == null) {
      //Module does not have AppEngine-Gradle facet. Create one and add it.
      facet = facetManager.createFacet(AppEngineGradleFacet.getFacetType(), AppEngineGradleFacet.NAME, null);
      model.addFacet(facet);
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

  private static void unhideGeneratedSourceFolder(@NotNull Module module, @NotNull IdeModifiableModelsProvider modelsProvider) {
    File buildFolderPath = getBuildFilePath(module, modelsProvider);
    if (buildFolderPath != null) {
      // In Studio 2.2, dependencies on cloud modules are set as a "module dependency", instead of a "library dependency" pointing to
      // the compiled jar.
      // Because of this change we need to 'unhide' the 'build/generated-source' folder, to make generated source available to
      // dependent modules.
      // See https://code.google.com/p/android/issues/detail?id=215684
      ModifiableRootModel modifiableRootModel = modelsProvider.getModifiableRootModel(module);
      for (ContentEntry contentEntry : modifiableRootModel.getContentEntries()) {
        VirtualFile virtualFile = contentEntry.getFile();
        if (virtualFile == null) {
          continue;
        }
        File contentEntryPath = virtualToIoFile(virtualFile);
        if (isAncestor(contentEntryPath, buildFolderPath, false)) {
          // Now "build" folder is not excluded, but all its children, except for 'generated-source'.
          contentEntry.removeExcludeFolder(pathToIdeaUrl(buildFolderPath));

          for (String folder : FOLDERS_IN_BUILD_TO_EXCLUDE) {
            contentEntry.addExcludeFolder(pathToIdeaUrl(new File(buildFolderPath, folder)));
          }
          break;
        }
      }
    }
  }

  @Nullable
  private static File getBuildFilePath(@NotNull Module module, @NotNull IdeModifiableModelsProvider modelsProvider) {
    JavaGradleFacet facet = findFacet(module, modelsProvider, JavaGradleFacet.TYPE_ID);
    if (facet != null) {
      JavaProject javaProject = facet.getJavaProject();
      if (javaProject != null) {
        return javaProject.getBuildFolderPath();
      }
    }
    return null;
  }

  private static void addAppEngineRunConfiguration(@NotNull Module appEngineModule) {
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

  @NotNull
  private static Map<String, IdeaAppEngineProject> indexByModuleName(@NotNull Collection<DataNode<IdeaAppEngineProject>> dataNodes) {
    Map<String, IdeaAppEngineProject> index = Maps.newHashMap();
    for (DataNode<IdeaAppEngineProject> d : dataNodes) {
      IdeaAppEngineProject appEngineProject = d.getData();
      index.put(appEngineProject.getModuleName(), appEngineProject);
    }
    return index;
  }
}
