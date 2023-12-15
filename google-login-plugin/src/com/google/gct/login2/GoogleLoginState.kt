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
package com.google.gct.login2

import com.google.api.client.auth.oauth2.Credential
import com.google.api.client.auth.oauth2.TokenResponseException
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets
import com.google.api.client.googleapis.auth.oauth2.GoogleCredential
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.http.HttpTransport
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.JsonFactory
import com.google.api.client.json.gson.GsonFactory
import com.google.gct.login2.common.OAuthDataStore
import com.google.gct.login2.common.UiFacade
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroup
import com.intellij.notification.NotificationType
import com.intellij.openapi.diagnostic.Logger
import java.io.IOException
import java.util.GregorianCalendar
import java.util.concurrent.atomic.AtomicReference

private val logger: Logger
  get() = Logger.getInstance(GoogleLoginState::class.java)

/**
 * A login state which maintains tokens that are needed for Studio to make API requests on behalf a
 * user. It also provides methods for logging in/out and refreshing tokens.
 *
 * @param clientSecrets api info for the client application
 * @param uiFacade a platform-specific implementation of the [UiFacade] interface
 * @param oAuthServer the server for obtaining oAuth credentials
 */
class GoogleLoginState(
  private val clientSecrets: GoogleClientSecrets,
  private val uiFacade: UiFacade,
  private val oAuthServer: OAuthServer,
  private val settings: GoogleLoginApplicationSettings
) {
  private val oAuthData = AtomicReference<OAuthData?>(null)
  private val notificationGroup =
    NotificationGroup.findRegisteredGroup("Google Login")
      ?: error("No Google Login group registered.")

  private val jsonFactory: JsonFactory = GsonFactory()
  private val transport: HttpTransport = NetHttpTransport()

  fun getAllowedFeatures(): Set<LoginFeature> {
    return oAuthData.get()?.allowedFeatures ?: emptySet()
  }

  /** Returns true if the user is logged in to a specific [feature] */
  fun isLoggedIn(feature: LoginFeature): Boolean {
    return oAuthData.get()?.allowedFeatures?.contains(feature) == true
  }

  /** Returns true if credential data exists */
  fun isLoggedIn(): Boolean {
    return oAuthData.get() != null
  }

  /** Returns the user's email address, or null if the user's email couldn't be retrieved */
  var email: String = ""
    private set

  /**
   * Returns an OAuth2 access token or null if it's already revoked.
   *
   * @throws IOException if something goes wrong while refreshing the token.
   *
   * Note there's behavior change compared to v1: we don't try to log in user again here if
   * credentials are missing.
   */
  fun fetchAccessToken(): String? {
    val lastOAuthData = oAuthData.get() ?: return null

    if (isAccessTokenExpired(lastOAuthData.accessTokenExpiryTime)) {
      refreshOAuth2Token(lastOAuthData)
    }

    return oAuthData.get()?.accessToken
  }

  fun fetchOAuth2ClientId(): String {
    return clientSecrets.details.clientId
  }

  fun fetchOAuth2ClientSecret(): String {
    return clientSecrets.details.clientSecret
  }

  /**
   * Returns the OAuth2 refresh token.
   *
   * @return the refresh token, or `null`.
   *
   * TODO: Note there's behavior change compared to v1: we don't try to log in user again here if
   *   credentials are missing.
   */
  fun fetchOAuth2RefreshToken(): String? {
    return oAuthData.get()?.refreshToken
  }

  /**
   * Makes a request to get an OAuth2 access token from [lastOAuthData].
   *
   * This token is short-lived.
   *
   * @throws IOException if something goes wrong while fetching the token.
   */
  private fun refreshOAuth2Token(lastOAuthData: OAuthData) {
    try {
      oAuthData.updateAndGet { old ->
        old ?: return@updateAndGet null
        if (old != lastOAuthData) return@updateAndGet old

        val authResponse =
          oAuthServer.refreshToken(transport, jsonFactory, clientSecrets, old.refreshToken)

        val newOAuthData =
          lastOAuthData.copy(
            accessToken = authResponse.accessToken,
            accessTokenExpiryTime =
              (GregorianCalendar().timeInMillis / 1000 + authResponse.expiresInSeconds)
          )
        settings.saveOAuthData(newOAuthData.toOAuthDataStore())

        newOAuthData
      }
    } catch (e: TokenResponseException) {
      val status = oAuthData.compareAndSet(lastOAuthData, null)

      // We ask the user to log into the previously allowed features again.
      if (status) showSessionExpiredNotification(lastOAuthData.allowedFeatures)
      throw e
    }
  }

  /**
   * Conducts a user interaction, which involves a browser to allow the user to attempt to sign in,
   * and returns a result indicating whether the user is successfully signed in.
   *
   * The caller would generate their own Google authorization URL which allows the user to set their
   * local http server. This allows the user to get the verification code from a local server that
   * OAuth can redirect to.
   *
   * @param title the title to be displayed at the top of the interaction if the platform supports
   *   it, or `null` if no title is to be displayed
   * @return true if the user signed in or is already signed in, false otherwise
   */
  fun logIn(title: String?, features: Set<LoginFeature>, preferredUser: String?): Boolean {
    val featuresRequired =
      features + setOfNotNull(LoginFeature.getExtensionByName(UserInfoEnforcedFeature.NAME))
    val scopesRequired = featuresRequired.flatMap { it.oAuthScopes }

    val verificationCodeHolder =
      uiFacade.obtainVerificationCodeFromExternalUserInteraction(
        title,
        scopesRequired,
        preferredUser
      ) ?: return false
    val authResponse: GoogleTokenResponse =
      try {
        oAuthServer.getToken(transport, jsonFactory, clientSecrets, verificationCodeHolder)
      } catch (e: IOException) {
        uiFacade.showErrorDialog(
          "Error while signing in",
          "An error occurred while trying to sign in: " + e.message
        )
        logger.warn("Could not sign in", e)
        return false
      }

    updateUserCredentials(authResponse, featuresRequired)
    return true
  }

  /**
   * Logs the user out.
   *
   * We will revoke credentials with best efforts. Even it's not revoked successfully, we still
   * clear [oAuthData] to avoid another try.
   */
  fun logOut(): Boolean {
    var status = true

    try {
      oAuthData.updateAndGet { old ->
        old ?: return@updateAndGet null
        oAuthServer.revokeToken(old.accessToken ?: old.refreshToken)
        null
      }
    } catch (e: IOException) {
      logger.warn(e)
      status = false
      oAuthData.set(null)
    }

    return status
  }

  fun makeCredential(): Credential {
    return oAuthData.get().makeCredential()
  }

  fun makeOAuthDataStore(): OAuthDataStore? {
    return oAuthData.get()?.toOAuthDataStore()
  }

  private fun OAuthData?.makeCredential(): Credential {
    val cred: Credential =
      GoogleCredential.Builder()
        .setJsonFactory(jsonFactory)
        .setTransport(transport)
        .setClientSecrets(clientSecrets)
        .build()

    this?.apply {
      cred.setAccessToken(accessToken)
      cred.setRefreshToken(refreshToken)
    }

    return cred
  }

  private fun OAuthData.toOAuthDataStore(): OAuthDataStore {
    return OAuthDataStore(
      userEmail = email,
      refreshToken = refreshToken,
      allowedFeatures = allowedFeatures
    )
  }

  private fun updateUserCredentials(
    tokenResponse: GoogleTokenResponse,
    features: Set<LoginFeature>
  ) {

    val newOAuthData =
      OAuthData(
        refreshToken = tokenResponse.refreshToken ?: error("No refresh token fetched."),
        accessToken = tokenResponse.accessToken,
        accessTokenExpiryTime =
          (System.currentTimeMillis() / 1000 + tokenResponse.expiresInSeconds),
        allowedFeatures = features
      )

    email =
      oAuthServer.retrieveUserInfo(transport, jsonFactory, newOAuthData.makeCredential()).email
        ?: error("No email fetched.")

    oAuthData.updateAndGet { newOAuthData.also { settings.saveOAuthData(it.toOAuthDataStore()) } }
  }

  private fun isAccessTokenExpired(expirationTimeInSeconds: Long): Boolean {
    // Backwards compat: consider token expired if it was never initialized
    if (expirationTimeInSeconds == 0L) return true
    val currentTimeInSeconds = GregorianCalendar().timeInMillis / 1000
    return currentTimeInSeconds >= expirationTimeInSeconds
  }

  private fun showSessionExpiredNotification(featureContext: Set<LoginFeature>) {
    val features = featureContext.joinToString(",") { it.name }
    notificationGroup
      .createNotification(
        "Authentication error",
        "Your session (for $features) has expired. Please log in again",
        NotificationType.WARNING
      )
      .addAction(
        NotificationAction.createExpiring("Log in...") { _, _ ->
          GoogleLoginService.instance.logInAsync(
            message = null,
            featureContext,
            newUserIntent = NewUserIntent.NO,
            null
          )
        }
      )
      .notify(null)
  }

  data class OAuthData(
    val refreshToken: String,
    val accessToken: String?,
    val accessTokenExpiryTime: Long,
    val allowedFeatures: Set<LoginFeature>
  )

  companion object {
    fun createFromPersistence(
      oAuthDataStore: OAuthDataStore,
      clientSecrets: GoogleClientSecrets,
      uiFacade: UiFacade,
      oAuthServer: OAuthServer,
      settings: GoogleLoginApplicationSettings
    ): GoogleLoginState {
      return GoogleLoginState(clientSecrets, uiFacade, oAuthServer, settings).apply {
        email = oAuthDataStore.userEmail

        val refreshToken = oAuthDataStore.refreshToken ?: return@apply

        oAuthData.set(
          OAuthData(
            refreshToken = refreshToken,
            accessToken = null,
            accessTokenExpiryTime = 0L,
            allowedFeatures = oAuthDataStore.allowedFeatures
          )
        )
      }
    }
  }
}
