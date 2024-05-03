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
package com.google.gct.login2

import com.google.api.client.auth.oauth2.Credential
import com.google.api.client.util.Throwables
import com.google.common.annotations.VisibleForTesting
import com.google.gct.login2.common.LoginCallbackHandler
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.diagnostic.Logger
import java.io.IOException
import java.net.Socket
import java.util.concurrent.locks.Condition
import java.util.concurrent.locks.Lock
import java.util.concurrent.locks.ReentrantLock
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse
import org.mortbay.jetty.Request
import org.mortbay.jetty.Server
import org.mortbay.jetty.handler.AbstractHandler

private const val REQUEST_CANCELLED_STRING = "Request cancelled."
private val log = Logger.getInstance(CancellableRedirectServer::class.java)

/** A server class to open a page in the browser and process its callbacks with its handlers. */
class CancellableRedirectServer(
  @VisibleForTesting var port: Int = -1,
  private val handlers: List<LoginCallbackHandler>,
  private val authSuccessLandingPage: String?,
  private val authFailureLandingPage: String?,
) {
  private var server: Server? = null
  private var authUser = -1
  var credential: Credential? = null

  /** Lock on [error] and [success]. */
  private val lock: Lock = ReentrantLock()

  /** Condition for handling a callback response. */
  private val callbackHandled: Condition = lock.newCondition()
  var error: String? = null
    private set

  private var success: Boolean = false

  fun start() {
    if (port == -1) {
      port = getUnusedPort()
    }
    server =
      Server(port)
        .also {
          for (c in it.connectors) {
            c.host = "localhost"
          }
        }
        .also {
          val firstHandler = handlers[0]
          it.addHandler(CallbackHandler(handlers.listIterator()))
          it.start()

          val url = firstHandler.getUrl("localhost", port, -1, null) ?: error("Url is null.")
          BrowserUtil.browse(url)
          log.info("Opened url is $url.")
        }
  }

  /** Wait until all handlers are processed or error occurs. */
  fun await() {
    lock.lock()
    try {
      while (!success && error == null) {
        log.info("Listening on port $port: wait until all handlers are processed or error occurs.")
        callbackHandled.awaitUninterruptibly()
      }
      if (error != null) {
        // If the user cancels the request from Studio (Request Cancelled.), or they cancel the
        // request from the auth page ('access_denied')
        // then return null and let the UI handle the cancellation.
        if (error == REQUEST_CANCELLED_STRING || error == "access_denied") {
          throw RequestCancelledException()
        }
        throw IOException("User authorization failed ($error)")
      }
    } finally {
      server?.stop()
      server = null
      lock.unlock()
    }
  }

  /** Stops the server and handlers. */
  fun stop() {
    try {
      server?.stop()
    } catch (e: Exception) {
      Throwables.propagateIfPossible(e)
      throw IOException(e)
    }
    signalCallbackHandled(false, REQUEST_CANCELLED_STRING)
  }

  private fun signalCallbackHandled(isSuccess: Boolean, errorMessage: String?) {
    lock.lock()
    try {
      success = isSuccess
      error = errorMessage
      callbackHandled.signal()
    } finally {
      lock.unlock()
    }
  }

  /** Jetty handler that redirects the webpage and handles its callback. */
  inner class CallbackHandler(private val handlerIterator: Iterator<LoginCallbackHandler>) :
    AbstractHandler() {

    private var currentHandler: LoginCallbackHandler? = handlerIterator.next()

    override fun handle(
      target: String,
      request: HttpServletRequest,
      response: HttpServletResponse,
      dispatch: Int,
    ) {
      val activeHandler = currentHandler ?: return

      try {
        if (activeHandler.canHandle(target)) {
          // Process the request and update auth user for future handlers.
          (request as? Request)?.isHandled = true
          // Stops the process if there are errors in the request.
          error = request.getParameter("error")
          if (error != null) {
            authFailureLandingPage?.let { response.sendRedirect(it) }
            response.flushBuffer()
            signalCallbackHandled(false, REQUEST_CANCELLED_STRING)
          } else {
            if (activeHandler.handle(request, response)) {
              request.getParameter("authuser")?.toIntOrNull()?.let { authUser = it }
              // Find the next active handler to redirect and its redirect URL.
              var nextRedirectUrl: String? = null
              while (handlerIterator.hasNext() && nextRedirectUrl == null) {
                currentHandler = handlerIterator.next()
                nextRedirectUrl = currentHandler?.getUrl("localhost", port, authUser, credential)
              }

              (nextRedirectUrl ?: authSuccessLandingPage)?.let { response.sendRedirect(it) }

              response.flushBuffer()

              // Mark the end of process when all handlers are applied.
              if (nextRedirectUrl == null) {
                signalCallbackHandled(true, null)
              }
            }
          }
        }
      } catch (e: Exception) {
        signalCallbackHandled(false, e.localizedMessage)
      }
    }
  }
}

private fun getUnusedPort(): Int {
  Socket().use { s ->
    s.bind(null)
    return s.localPort
  }
}
