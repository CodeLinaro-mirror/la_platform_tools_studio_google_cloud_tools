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
package com.google.gct.login2.common

import com.google.api.client.auth.oauth2.Credential
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse

/** A handler class to process callbacks of network requests from [getUrl]. */
interface LoginCallbackHandler {
  /**
   * Returns an initial url with a callback to be processed by the handler, or null if the handler
   * does not apply.
   *
   * @param authUser index of the user in the request url, -1 if not specified
   */
  fun getUrl(host: String, port: Int, authUser: Int, credential: Credential?): String?

  /** Returns true if the callback path matches the handler. */
  fun canHandle(callbackPath: String): Boolean

  /**
   * Process the [request] and write to [response] to redirect if needed. Returns true if the
   * handler finishes its work and does not need to process future requests.
   */
  fun handle(request: HttpServletRequest, response: HttpServletResponse): Boolean
}
