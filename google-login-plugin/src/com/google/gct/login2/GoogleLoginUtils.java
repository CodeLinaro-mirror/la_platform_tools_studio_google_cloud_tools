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
package com.google.gct.login2;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.ui.Messages;
import java.net.MalformedURLException;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.regex.Pattern;
import org.apache.http.client.utils.URIBuilder;
import org.jetbrains.annotations.NotNull;

/**
 * Utility methods of Google Login.
 */
public class GoogleLoginUtils {
  public static final Logger LOG = Logger.getInstance(GoogleLoginUtils.class);
  public static final int DEFAULT_PICTURE_SIZE = 96;

  private static final Pattern FIFE_AVATAR_URL = Pattern.compile("lh.*(googleusercontent|google)\\.com");

  /**
   * Sets the size of the image depending on URL type
   *
   * @param url profile picture URL with no existing parameters
   */
  @NotNull
  public static URL appendSizeParameter(@NotNull String url) {
    try {
      URIBuilder uriBuilder = new URIBuilder(url);
      if (FIFE_AVATAR_URL.matcher(url).find() && (url.contains("/a/") || url.contains("/a-"))) {
        // FIFE Avatar URL, format is:
        // protocol://host/[prefix/]encrypted-protocol-buffer[=options]
        String urlPath = uriBuilder.getPath();
        // There might be options already, ensure ours are at the end, so that even if there is a
        // "s" option already, our wins (e.g. "=s128" -> "=s128-s96-c")
        int optionsIndex = urlPath.lastIndexOf('=');
        if (optionsIndex < 0) {
          urlPath += '=';
        } else {
          urlPath += '-';
        }
        // 's<n>' = size of image is <n> pixels
        // 'c' = crop center image
        urlPath += "s" + DEFAULT_PICTURE_SIZE + "-c";
        uriBuilder.setPath(urlPath);
      }
      else {
        // Focus URL or older FIFE Image URL
        uriBuilder.addParameter("sz", String.valueOf(DEFAULT_PICTURE_SIZE));
      }
      return uriBuilder.build().toURL();
    }
    catch (URISyntaxException | MalformedURLException exception) {
      throw new IllegalArgumentException(exception);
    }
  }

  /**
   * Opens an error dialog with the specified title.
   * Ensures that the error dialog is opened on the UI thread.
   *
   * @param message The message to be displayed.
   * @param title The title of the error dialog to be displayed
   */
  public static void showErrorDialog(@NotNull final String message, @NotNull final String title) {
    if (ApplicationManager.getApplication().isDispatchThread()) {
      Messages.showErrorDialog(message, title);
    } else {
      ApplicationManager.getApplication().invokeLater(() -> Messages.showErrorDialog(message, title),
                                                      ModalityState.defaultModalityState());
    }
  }
}
