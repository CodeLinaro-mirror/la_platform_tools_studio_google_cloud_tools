/*
 * Copyright (C) 2024 The Android Open Source Project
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
package com.google.gct.studio;

import com.android.tools.idea.flags.StudioFlags;
import com.intellij.ide.plugins.PluginManager;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.openapi.ui.Messages;

public class CloudCodePluginCheck {
  public static boolean isPresentAndEnabled() {
    var cloudCodePluginId = PluginId.findId("com.google.gct.core");
    return cloudCodePluginId != null && PluginManager.getInstance().findEnabledPlugin(cloudCodePluginId) != null;
  }

  public static boolean shouldShowDeprecationWarning() {
    return StudioFlags.SHOW_CLOUD_DEPRECATION_MESSAGES.get() || isPresentAndEnabled();
  }

  public static void showDeprecationWarningIfNecessary() {
    if (shouldShowDeprecationWarning()) {
      Messages.showWarningDialog(
        "Cloud Tools for Android Studio is deprecated and will be removed in a future version of Android Studio. " +
        "Please migrate to <a href=\"https://cloud.google.com/code/docs/intellij/install\">Cloud Code for Android Studio</a>.",
        "Cloud Tools Is Deprecated");
    }
  }
}
