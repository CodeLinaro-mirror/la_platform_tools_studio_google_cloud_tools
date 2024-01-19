/*
 * Copyright (C) 2023 The Android Open Source Project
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
package com.google.gct.login2

import com.android.tools.idea.io.grpc.CallOptions
import com.android.tools.idea.io.grpc.Channel
import com.android.tools.idea.io.grpc.ClientCall
import com.android.tools.idea.io.grpc.ClientInterceptor
import com.android.tools.idea.io.grpc.ForwardingClientCall
import com.android.tools.idea.io.grpc.Metadata
import com.android.tools.idea.io.grpc.MethodDescriptor

private val AUTHORIZATION_HEADER =
  Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER)

internal class Interceptor(private val authTokenFetcher: () -> String?) : ClientInterceptor {
  override fun <ReqT, RespT> interceptCall(
    method: MethodDescriptor<ReqT, RespT>,
    callOptions: CallOptions?,
    next: Channel,
  ): ClientCall<ReqT, RespT> {
    var call = next.newCall(method, callOptions)
    call =
      object : ForwardingClientCall.SimpleForwardingClientCall<ReqT, RespT>(call) {
        override fun start(responseListener: Listener<RespT>, headers: Metadata) {
          authTokenFetcher()
            ?.takeUnless { it.isEmpty() }
            ?.let { headers.put(AUTHORIZATION_HEADER, "Bearer $it") }

          super.start(responseListener, headers)
        }
      }

    return call
  }
}
