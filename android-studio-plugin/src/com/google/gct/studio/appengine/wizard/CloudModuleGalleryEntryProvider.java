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

import com.android.tools.idea.npw.module.ModuleDescriptionProvider;
import com.android.tools.idea.npw.module.ModuleGalleryEntry;
import com.android.tools.idea.npw.module.NewModuleModel;
import com.android.tools.idea.wizard.model.SkippableWizardStep;
import com.google.common.collect.ImmutableList;
import com.google.gct.studio.util.GctStudioBundle;
import icons.GoogleCloudToolsIcons;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.util.Collection;

public class CloudModuleGalleryEntryProvider implements ModuleDescriptionProvider {
  @Override
  public Collection<ModuleGalleryEntry> getDescriptions() {
    return ImmutableList.of(
      new CloudModuleGalleryEntry()
    );
  }

  private static class CloudModuleGalleryEntry implements ModuleGalleryEntry {

    @Nullable
    @Override
    public Icon getIcon() {
      return GoogleCloudToolsIcons.CLOUD_MODULE;
    }

    @NotNull
    @Override
    public String getName() {
      return GctStudioBundle.message("appengine.wizard.gallery_title");
    }

    @Nullable
    @Override
    public String getDescription() {
      return GctStudioBundle.message("appengine.wizard.gallery_description");
    }

    @NotNull
    @Override
    public SkippableWizardStep createStep(@NotNull NewModuleModel model) {
      return new CloudModuleStep(new CloudModuleModel(model.getProject().getValue()));
    }
  }
}
