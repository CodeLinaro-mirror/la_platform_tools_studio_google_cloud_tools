/*
 * Copyright (C) 2019 The Android Open Source Project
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

import static org.junit.Assert.assertEquals;

import com.google.gct.login.GoogleLoginUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class GoogleLoginUtilsTest {
  private static final String URL_PREFIX = "https://";
  private static final String URL_ID = "AA11BB22CC33DD44EE55FF66GG77HH88II99JJ00KK";
  private static final String FIFE_PROTOBUF = URL_ID;
  private static final String FIFE_PROTOBUF_WITH_OPTION = FIFE_PROTOBUF + "=s120";
  private static final String FIFE_AVATAR_PARAM = "=s" + GoogleLoginUtils.DEFAULT_PICTURE_SIZE + "-c";
  private static final String FIFE_AVATAR_PARAM_WITH_OPTIONS = "-s" + GoogleLoginUtils.DEFAULT_PICTURE_SIZE + "-c";
  private static final String OTHER_URL_PARAM = "?sz=" + GoogleLoginUtils.DEFAULT_PICTURE_SIZE;

  @Test
  public void appendSizeParameterFifeAvatar() {
    // FIFE Avatar URL, format is:
    // protocol://host/[prefix/]encrypted-protocol-buffer[=options]
    String url1 = URL_PREFIX + "lh3.googleusercontent.com/a-/" + FIFE_PROTOBUF;
    assertEquals(url1 + FIFE_AVATAR_PARAM, GoogleLoginUtils.appendSizeParameter(url1).toString());

    String url2 = URL_PREFIX + "lh5.google.com/a/" + FIFE_PROTOBUF;
    assertEquals(url2 + FIFE_AVATAR_PARAM, GoogleLoginUtils.appendSizeParameter(url2).toString());
  }

  @Test
  public void appendSizeParameterFifeAvatarWithOptions() {
    // FIFE Avatar URL, format is:
    // protocol://host/[prefix/]encrypted-protocol-buffer[=options]
    String url1 = URL_PREFIX + "lh3.googleusercontent.com/a-/" + FIFE_PROTOBUF_WITH_OPTION;
    assertEquals(url1 + FIFE_AVATAR_PARAM_WITH_OPTIONS, GoogleLoginUtils.appendSizeParameter(url1).toString());

    String url2 = URL_PREFIX + "lh5.google.com/a/" + FIFE_PROTOBUF_WITH_OPTION;
    assertEquals(url2 + FIFE_AVATAR_PARAM_WITH_OPTIONS, GoogleLoginUtils.appendSizeParameter(url2).toString());
  }

  @Test
  public void appendSizeParameterFifeImage() {
    // Note: in this case, both ?sz=96 and /s96-c/photo.jpg work
    String url = URL_PREFIX + "lh3.googleusercontent.com/-AAAAAAAAAAA/AAAAAAAAAAI/AAAAAAAAAAA/" + URL_ID + "/photo.jpg";
    assertEquals(url + OTHER_URL_PARAM, GoogleLoginUtils.appendSizeParameter(url).toString());
  }

  @Test
  public void appendSizeParameterOther() {
    String url1 = URL_PREFIX + "www.google.com/s2/photos/public/" + URL_ID;
    assertEquals(url1 + OTHER_URL_PARAM, GoogleLoginUtils.appendSizeParameter(url1).toString());

    String url2 = URL_PREFIX + "www.google.com/s2/u/0/photos/private/" + URL_ID + URL_ID;
    assertEquals(url2 + OTHER_URL_PARAM, GoogleLoginUtils.appendSizeParameter(url2).toString());
  }
}
