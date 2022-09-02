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
package com.google.gct.login;

import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.googleapis.auth.oauth2.GoogleCredential;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.jackson2.JacksonFactory;
import com.google.api.services.oauth2.Oauth2;
import com.google.api.services.oauth2.model.Userinfoplus;
import com.google.common.annotations.VisibleForTesting;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.ui.Messages;
import java.awt.Image;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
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
   * Gets the profile picture that corresponds to the {@code userInfo} and sets it on the provided
   * {@code pictureCallback}.
   *
   * @param userInfo  the class to be parsed
   * @param pictureCallback the user image will be set on this callback
   */
  public static void provideUserPicture(@NotNull Userinfoplus userInfo, @NotNull Consumer<Image> pictureCallback) {
    final URL newUrl = appendSizeParameter(userInfo.getPicture());

    ApplicationManager.getApplication().executeOnPooledThread(() -> {
      try {
        pictureCallback.accept(ImageIO.read(newUrl));
      } catch (IOException exception) {
        pictureCallback.accept(null);
      }
    });
  }

  /**
   * Sets the size of the image depending on URL type
   * @param url profile picture URL with no existing parameters
   */
  @VisibleForTesting
  @NotNull
  static URL appendSizeParameter(@NotNull String url) {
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

  /** Sets the user info on the callback. */
  public static void getUserInfo(@NotNull final Credential credential,
                                 @NotNull final IUserPropertyCallback<? super Userinfoplus> callback) {
    final Oauth2 userInfoService =
      new Oauth2.Builder(new NetHttpTransport(), new JacksonFactory(), credential)
        .setApplicationName("Android Studio")
        .build();

    ApplicationManager.getApplication().executeOnPooledThread(() -> {
      Userinfoplus userInfo = null;
      try {
        userInfo = userInfoService.userinfo().get().execute();
      } catch (IOException e) {
        //The core IDE functionality still works, so this does
        //not affect anything right now. The user will receive
        //error messages when they attempt to do something that
        //requires a logged in state.
        LOG.warn("Error retrieving user information.", e);
      }
      catch (Throwable e) {
        // Some other unexpected error related to JRE setup, e.g.
        // java.lang.NoClassDefFoundError: Could not initialize class javax.crypto.SunJCE_b
        //     at javax.crypto.KeyGenerator.a(DashoA13*..)
        //     ....
        // See http://b.android.com/149270 for more.
        LOG.warn("Error retrieving user information.", e);
      }

      if (userInfo != null && userInfo.getId() != null) {
        callback.setProperty(userInfo);
      } else {
        callback.setProperty(null);
      }
    });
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

  /**
   * Returns a {@link Credential} object for a fake user.
   * Used for testing.
   * @return a {@link Credential} object for the fake user.
   */
  @NotNull
  public static Credential makeFakeUserCredential() {
    String clientId = System.getenv().get("ANDROID_CLIENT_ID");
    String clientSecret = System.getenv().get("ANDROID_CLIENT_SECRET");
    String refreshToken = System.getenv().get("FAKE_USER_REFRESH_TOKEN");
    String accessToken = System.getenv().get("FAKE_USER_ACCESS_TOKEN");

    Credential cred =
      new GoogleCredential.Builder()
        .setJsonFactory(new JacksonFactory())
        .setTransport(new NetHttpTransport())
        .setClientSecrets(clientId, clientSecret)
        .build();
    cred.setAccessToken(accessToken);
    cred.setRefreshToken(refreshToken);
    return cred;
  }
}
