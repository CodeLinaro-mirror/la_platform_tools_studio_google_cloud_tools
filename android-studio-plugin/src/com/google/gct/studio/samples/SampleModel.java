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
package com.google.gct.studio.samples;

import com.android.SdkConstants;
import com.android.tools.idea.gradle.project.importing.GradleProjectImporter;
import com.android.tools.idea.ui.properties.core.OptionalProperty;
import com.android.tools.idea.ui.properties.core.OptionalValueProperty;
import com.android.tools.idea.wizard.model.WizardModel;
import com.appspot.gsamplesindex.samplesindex.model.Sample;
import com.google.common.base.Strings;
import com.google.gct.studio.util.GctStudioBundle;
import com.google.gct.studio.util.GctStudioTracking;
import com.google.gct.login.stats.UsageTrackerService;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectManager;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.util.io.FileUtilRt;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Data collected by a SampleImportWizard for a sample to download.
 */
public final class SampleModel extends WizardModel {
  private final OptionalProperty<Sample> mySample = new OptionalValueProperty<Sample>();
  private final OptionalProperty<String> myProjectName = new OptionalValueProperty<String>();
  private final OptionalProperty<File> myDir = new OptionalValueProperty<File>();

  /**
   * Trim trailing and leading forward slashes from a string
   */
  @NotNull
  public static String trimSlashes(@NotNull String path) {
    while (path.endsWith("/")) {
      path = path.substring(0, path.length() - 1);
    }
    while (path.startsWith("/")) {
      path = path.substring(1, path.length());
    }
    return path;
  }

  private static Logger getLog() {
    return Logger.getInstance(SampleModel.class);
  }

  public OptionalProperty<Sample> sample() { return mySample; }
  public OptionalProperty<String> projectName() { return myProjectName; }
  public OptionalProperty<File> dir() { return myDir; }

  @Override
  protected void handleFinished() {
    if (!mySample.get().isPresent() || !myDir.get().isPresent() || !myProjectName.get().isPresent()) {
      getLog().error("SampleImportWizard did not collect expected information and will not complete. Please report this error.");
      return;
    }

    Sample sample = mySample.getValue();
    File dir = myDir.getValue();
    String projectName = myProjectName.getValue();

    if (!FileUtilRt.createDirectory(dir)) {
      Messages.showErrorDialog(GctStudioBundle.message("create.project.dir.failed"), GctStudioBundle.message("sample.import.error.title"));
      return;
    }
    Project project = ProjectManager.getInstance().createProject(projectName, dir.getAbsolutePath());
    assert project != null;

    String url = trimSlashes(sample.getCloneUrl());

    GithubRepoContents downloadResult = GithubRepoContents.download(project, url, null, null);

    if (downloadResult.isCancelled()) {
      getLog().info("Sample download cancelled by user");
      return;
    }

    String errorMessage = downloadResult.getErrorMessage();
    if (errorMessage != null) {
      getLog().warn(errorMessage);
      Messages.showErrorDialog(errorMessage, GctStudioBundle.message("sample.import.error.title"));
      return;
    }

    List<File> sampleRoots = downloadResult.getSampleRoots();
    if (sampleRoots.size() == 0) {
      Messages.showErrorDialog(GctStudioBundle.message("git.project.dir.empty"), GctStudioBundle.message("sample.import.error.title"));
      return;
    }

    File rootFolder = downloadResult.getRootFolder();
    String basePath = project.getBasePath();
    assert basePath != null;
    try {
      String path = sample.getPath();
      if (!Strings.isNullOrEmpty(path)) {
        // we have a path to work with, find the project that matches it
        path = trimSlashes(path);
        sampleSearch:
        {
          for (File sampleRoot : sampleRoots) {
            if (sampleRoot.getCanonicalPath().equals(new File(rootFolder, path).getCanonicalPath())) {
              // we found our sample root
              FileUtil.copyDir(sampleRoot, new File(basePath));
              break sampleSearch;
            }
          }
          // we have a project that doesn't contain the sample root we're looking for... notify the user
          Messages
            .showErrorDialog(GctStudioBundle.message("git.project.missing.sample.root", path), GctStudioBundle
              .message("sample.import.error.title"));
          return;
        }
      }
      else {
        // no root was specified, just grab the first root
        FileUtil.copyDir(sampleRoots.get(0), new File(basePath));
      }
    }
    catch (IOException e) {
      getLog().error(e);
      Messages.showErrorDialog(GctStudioBundle.message("sample.copy.to.project.failed"), GctStudioBundle.message("sample.import.error.title"));
      return;
    }
    // TODO : eventually refactor this out with common code from Android wizard Util
    if (SystemInfo.isUnix) {
      File gradlewFile = new File(basePath, SdkConstants.FN_GRADLE_WRAPPER_UNIX);
      if (!gradlewFile.isFile()) {
        getLog().error("Could not find gradle wrapper for sample: " + projectName + ". Command line builds may not work properly.");
      }
      else {
        try {
          FileUtil.setExecutableAttribute(gradlewFile.getPath(), true);
        }
        catch (IOException e) {
          Messages.showWarningDialog(GctStudioBundle.message("sample.import.no.gradlew.exec", projectName),
                                     GctStudioBundle.message("sample.import.warning.title"));
        }
      }
    }

    UsageTrackerService.getInstance().trackEvent(GctStudioTracking.CATEGORY, GctStudioTracking.SAMPLES, projectName, null);
    GradleProjectImporter.getInstance().importProject(project.getBaseDir());
    // TODO : display the correct starting file for users
  }
}
