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

import com.google.common.io.BaseEncoding.base64Url
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Code challenge defined by OAuth PKCE.
 *
 * Ref: https://developers.google.com/identity/protocols/oauth2/native-app#create-the-code-challenge
 * also AuthorizationCodeFlow#PKCE
 */
class Pkce {
  private val challengeMethod: String = "S256"

  private val codeVerifier: String
  private val challenge: String

  init {
    // We followed https://datatracker.ietf.org/doc/html/rfc7636#section-4.2 to create a code
    // challenge.
    codeVerifier = generateVerifier()
    challenge = generateChallenge(codeVerifier)
  }

  private fun generateVerifier(): String {
    val sr = SecureRandom()
    val code = ByteArray(32)
    sr.nextBytes(code)
    return base64Url().omitPadding().encode(code)
  }

  private fun generateChallenge(verifier: String): String {
    val bytes = verifier.toByteArray()
    val md = MessageDigest.getInstance("SHA-256")
    md.update(bytes, 0, bytes.size)
    val digest = md.digest()
    return base64Url().omitPadding().encode(digest)
  }

  fun getChallenge() = challenge

  fun getChallengeMethod() = challengeMethod

  fun getCodeVerifier() = codeVerifier
}
