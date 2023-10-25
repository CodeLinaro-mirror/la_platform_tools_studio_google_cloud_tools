/*
 * Copyright (C) 2015 The Android Open Source Project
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
package com.google.gct.studio.appengine.gradle.notification;

import com.android.tools.idea.gradle.project.build.invoker.GradleBuildInvoker;
import com.android.tools.idea.gradle.util.GradleProjectSystemUtil;
import com.google.gct.studio.appengine.gradle.facet.AppEngineConfigurationProperties;
import com.google.gct.studio.appengine.gradle.facet.AppEngineGradleFacet;
import com.google.gct.studio.util.GctStudioBundle;
import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleUtilCore;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.EditorNotificationPanel;
import com.intellij.ui.EditorNotificationProvider;
import java.io.File;
import java.util.function.Function;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Notification for invalid SDK paths. Displays error message when user's Facet configuration contains
 * a reference to a non-existent App Engine SDK path.  It offers two corrective measures
 * 1. download via gradle
 * 2. open build.gradle file so the user may configure it correctly
 */
public class AppEngineStatusNotificationProvider implements EditorNotificationProvider {

  @Override
  @Nullable
  public Function<FileEditor, EditorNotificationPanel> collectNotificationData(@NotNull Project project, @NotNull VirtualFile file) {
    Module module = ModuleUtilCore.findModuleForFile(file, project);
    if (module == null) {
      return null;
    }
    AppEngineGradleFacet facet = AppEngineGradleFacet.getInstance(module);
    if (facet != null) {
      AppEngineConfigurationProperties state = facet.getConfiguration().getState();
      if (state != null && !(new File(state.APPENGINE_SDKROOT).exists())) {
        final VirtualFile buildFile = GradleProjectSystemUtil.getGradleBuildFile(module);
        return (editor) -> new DownloadSdkNotification(project, buildFile, module.getName());
      }
    }
    return null;
  }

  private static class DownloadSdkNotification extends EditorNotificationPanel {

    DownloadSdkNotification(Project myProject, VirtualFile buildFile, String moduleName) {
      setText(GctStudioBundle.message("appengine.sdk.invalid", moduleName));

      createActionLabel(GctStudioBundle.message("appengine.sdk.gradle.install"), new Runnable() {
        @Override
        public void run() {
          GradleBuildInvoker.getInstance(myProject).executeTasks(
            GradleBuildInvoker.Request
              .builder(myProject, new File(myProject.getBasePath()), "appengineDownloadSdk")
              .build());
        }
      });

      if (buildFile != null && buildFile.exists()) {
        createActionLabel(GctStudioBundle.message("appengine.sdk.open.gradle.build"), new Runnable() {
          @Override
          public void run() {
            FileEditorManager.getInstance(myProject).openFile(buildFile, true);
          }
        });
      }
    }
  }
}
