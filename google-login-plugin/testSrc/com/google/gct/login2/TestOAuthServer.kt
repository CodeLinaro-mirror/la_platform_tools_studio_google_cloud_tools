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

import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.services.oauth2.model.Userinfo
import com.google.gson.Gson
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpHandler
import com.sun.net.httpserver.HttpServer
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.Executors
import java.util.stream.Collectors

private data class ClientInfo(val clientId: String, val clientSecret: String)

/**
 * This is a simplified OAuth server implementation.
 *
 * Basic functionality: Token endpoint (/token) for issuing access tokens, also client credentials
 * verification in included. User info endpoint (/oauth2/v2/userinfo) for sending user info.
 */
class TestOAuthServer : AutoCloseable {
  private val clientCredentials = mutableSetOf<ClientInfo>()
  private val server: HttpServer =
    HttpServer.create(InetSocketAddress(InetAddress.getByName(null), 0), 0)

  private val tokenRequestHandler =
    object : HttpHandler {
      override fun handle(exchange: HttpExchange) {
        try {
          when (val path = exchange.requestURI.path) {
            "/token" -> handleTokenRequest(exchange)
            else -> throw IllegalStateException("Handling $path is not supported.")
          }
        } catch (throwable: Throwable) {
          respondWithString(exchange, "Error on handling token request: $throwable", 500)
        }
      }

      private fun handleTokenRequest(exchange: HttpExchange) {
        val clientInfo = exchange.extractClientInfo()

        if (clientCredentials.contains(clientInfo)) {
          val accessToken: String = generateAccessToken()
          val refreshToken: String = generateRefreshToken()
          val response =
            GoogleTokenResponse().apply {
              this.accessToken = accessToken
              expiresInSeconds = 3599
              idToken = createJwtIdToken("testuser@google.com")
              this.refreshToken = refreshToken
              scope = "scope1 scope2 openid"
              tokenType = "Bearer"
            }

          respondWithString(exchange, Gson().toJson(response), 200)
        } else {
          respondWithString(exchange, "Invalid client credentials", 401)
        }

        println("Handled token request.")
      }
    }

  private val userInfoRequestHandler =
    object : HttpHandler {
      override fun handle(exchange: HttpExchange) {
        try {
          when (val path = exchange.requestURI.path) {
            "/oauth2/v2/userinfo" -> handleUserInfoRequest(exchange)
            else -> throw IllegalStateException("Handling $path is not supported.")
          }
        } catch (throwable: Throwable) {
          respondWithString(exchange, "Error on handling user info request: $throwable", 500)
        }
      }

      private fun handleUserInfoRequest(exchange: HttpExchange) {
        val response =
          Userinfo().apply {
            email = "testuser@google.com"
            hd = "google.com"
            id = "test.user.id"
            picture = "path.to.picture"
            verifiedEmail = true
          }
        respondWithString(exchange, Gson().toJson(response), 200)
        println("Handled user info request.")
      }
    }

  init {
    server.init()

    // Hardcoded studio client info
    registerClient(
      ClientInfo(
        clientId = "73723532827-bbn1q3u70e1711t3a6ngm0pkgt9ictjq.apps.googleusercontent.com",
        clientSecret = "ejfLik02xkOoWwOOt13UN4oC",
      )
    )
  }

  private fun registerClient(client: ClientInfo) {
    clientCredentials.add(client)
  }

  private fun HttpServer.init() {
    createContext("/token", tokenRequestHandler)
    createContext("/oauth2/v2/userinfo", userInfoRequestHandler)

    // Start this server on a separate thread from the rest of the framework
    // so that it can respond while debugging the framework itself.
    executor = Executors.newCachedThreadPool()
    start()
    println("OAuth Server listening on port " + address.port)
  }

  private fun generateAccessToken(): String {
    return UUID.randomUUID().toString()
  }

  private fun generateRefreshToken(): String {
    return UUID.randomUUID().toString()
  }

  fun getOrigin(): String {
    val address = server.address
    return String.format("http://%s:%d", address.hostName, address.port)
  }

  override fun close() {
    server.stop(3)
  }

  private fun HttpExchange.extractClientInfo(): ClientInfo {
    val requestBody = readRequestBody()
    // Parse the request body (assuming application/x-www-form-urlencoded)
    val parameters = mutableMapOf<String, String>()
    for (parameter in requestBody.split("&").dropLastWhile { it.isEmpty() }) {
      val keyValue = parameter.split("=").dropLastWhile { it.isEmpty() }
      if (keyValue.size == 2) {
        parameters[keyValue[0]] = URLDecoder.decode(keyValue[1], "UTF-8")
      }
    }

    // Extract client credentials
    val clientId = parameters["client_id"] ?: error("No client id found.")
    val clientSecret = parameters["client_secret"] ?: error("No client secret found.")

    return ClientInfo(clientId, clientSecret)
  }

  private fun HttpExchange.readRequestBody(): String {
    // Read the request body
    val isr = InputStreamReader(requestBody, StandardCharsets.UTF_8)
    val br = BufferedReader(isr)
    return br.lines().collect(Collectors.joining("\n"))
  }

  /** Produces a simple, string-based response to a request. */
  private fun respondWithString(exchange: HttpExchange, response: String, httpCode: Int) {
    val bytes = response.toByteArray(StandardCharsets.UTF_8)
    exchange.use { ex ->
      ex.sendResponseHeaders(httpCode, bytes.size.toLong())

      ex.responseBody.use { os -> os.write(bytes) }
    }
  }
}
