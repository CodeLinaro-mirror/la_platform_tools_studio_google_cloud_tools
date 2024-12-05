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
package com.google.gct.studio.appengine.gradle.project;

import com.android.tools.idea.gradle.project.model.ModuleModel;
import com.google.appengine.gradle.model.AppEngineModel;

import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;

import java.io.File;

/**
 * Transient project wrapper for App Engine Gradle Projects during gradle imports
 */
public class IdeaAppEngineProject implements ModuleModel {
  @NotNull private final AppEngineModel myDelegate;
  @NotNull private final String myModuleName;

  public IdeaAppEngineProject(@NotNull String moduleName, @NotNull AppEngineModel delegate) {
    myModuleName = moduleName;
    myDelegate = delegate;
  }

  @NotNull
  public String getModuleName() {
    return myModuleName;
  }

  @NotNull
  public AppEngineModel getDelegate() {
    return myDelegate;
  }
}
