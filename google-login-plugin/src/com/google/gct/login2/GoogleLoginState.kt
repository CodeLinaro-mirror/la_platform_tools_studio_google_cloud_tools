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
import com.google.api.client.auth.oauth2.CredentialRefreshListener
import com.google.api.client.auth.oauth2.TokenErrorResponse
import com.google.api.client.auth.oauth2.TokenResponse
import com.google.api.client.googleapis.auth.oauth2.GoogleCredential
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.http.HttpTransport
import com.google.api.client.json.JsonFactory
import com.google.api.client.json.gson.GsonFactory
import com.google.api.client.json.webtoken.JsonWebSignature
import com.google.gct.login2.common.OAuthDataStore
import com.google.gct.login2.common.UiFacade
import com.google.gct.login2.settings.GoogleLoginApplicationSettings
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroup
import com.intellij.notification.NotificationType
import com.intellij.openapi.diagnostic.Logger
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import org.jetbrains.annotations.VisibleForTesting

private val logger: Logger
  get() = Logger.getInstance(GoogleLoginState::class.java)

private const val TOKEN_EXPIRY_THRESHOLD_SECONDS = 30L

/**
 * A login state which maintains tokens that are needed for Studio to make API requests on behalf a
 * user. It also provides methods for logging in/out and refreshing tokens.
 *
 * @param clientSecrets api info for the client application
 * @param uiFacade a platform-specific implementation of the [UiFacade] interface
 * @param oAuthServer the server for obtaining oAuth credentials
 */
class GoogleLoginState
@VisibleForTesting
internal constructor(
  private val transport: HttpTransport,
  private val uiFacade: UiFacade,
  private val oAuthServer: OAuthServer,
  private val settings: GoogleLoginApplicationSettings,
  val email: String,
) {

  constructor(
    transport: HttpTransport,
    uiFacade: UiFacade,
    oAuthServer: OAuthServer,
    settings: GoogleLoginApplicationSettings,
    authResponse: GoogleTokenResponse,
    features: Set<LoginFeature>,
  ) : this(
    transport,
    uiFacade,
    oAuthServer,
    settings,
    (JsonWebSignature.parse(GsonFactory(), authResponse.idToken).payload["email"] as? String
      ?: throw Exception("Didn't receive email in JWT")),
  ) {
    updateUserCredentials(authResponse, features)
  }

  private val oAuthData = AtomicReference<OAuthData?>(null)
  private val notificationGroup =
    NotificationGroup.findRegisteredGroup("Google Login")
      ?: error("No Google Login group registered.")

  private val tokenRefreshListener =
    object : CredentialRefreshListener {
      override fun onTokenResponse(credential: Credential, tokenResponse: TokenResponse) = Unit

      override fun onTokenErrorResponse(
        credential: Credential,
        tokenErrorResponse: TokenErrorResponse?,
      ) {
        logger.warn("Error on token refresh: $tokenErrorResponse")
        val lastOAuthData = oAuthData.getAndSet(null) ?: return

        // We ask the user to log into the previously allowed features again.
        showSessionExpiredNotification(lastOAuthData.allowedFeatures)
      }
    }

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

  /**
   * Returns an OAuth2 access token
   *
   * @throws IOException if something goes wrong while refreshing the token.
   */
  fun fetchAccessToken(): String? {
    val lastOAuthData = oAuthData.get() ?: return null
    val credential = lastOAuthData.credential

    if (credential.expiresInSeconds <= TOKEN_EXPIRY_THRESHOLD_SECONDS) {
      lastOAuthData.credential.refreshToken()
    }
    return credential.accessToken
  }

  fun getCredential(): Credential? {
    return oAuthData.get()?.credential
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
        oAuthServer.revokeToken(old.credential.accessToken ?: old.credential.refreshToken)
        null
      }
    } catch (e: IOException) {
      logger.warn(e)
      status = false
      oAuthData.set(null)
    }

    return status
  }

  fun makeOAuthDataStore(): OAuthDataStore? {
    return oAuthData.get()?.toOAuthDataStore()
  }

  private fun makeCredential(
    accessToken: String?,
    refreshToken: String,
    accessTokenExpiryTimeInSeconds: Long,
  ): Credential {
    val cred: Credential =
      GoogleCredential.Builder()
        .apply {
          setTokenServerEncodedUrl(tokenUrl) // "https://oauth2.googleapis.com/token"
          jsonFactory = GoogleLoginState.jsonFactory
          transport = this@GoogleLoginState.transport
          setClientSecrets(studioClientInfo)
          addRefreshListener(tokenRefreshListener)
        }
        .build()

    cred.setAccessToken(accessToken)
    cred.setRefreshToken(refreshToken)
    cred.setExpiresInSeconds(accessTokenExpiryTimeInSeconds)

    return cred
  }

  private fun OAuthData.toOAuthDataStore(): OAuthDataStore {
    return OAuthDataStore(
      userEmail = email,
      refreshToken = credential.refreshToken,
      allowedFeatures = allowedFeatures,
    )
  }

  private fun updateUserCredentials(
    tokenResponse: GoogleTokenResponse,
    features: Set<LoginFeature>,
  ) {

    val newOAuthData =
      OAuthData(
        credential =
          makeCredential(
            accessToken = tokenResponse.accessToken,
            refreshToken = tokenResponse.refreshToken,
            accessTokenExpiryTimeInSeconds = tokenResponse.expiresInSeconds,
          ),
        allowedFeatures = features,
      )

    oAuthData.updateAndGet {
      newOAuthData.also { settings.saveIncrementalOAuthData(it.toOAuthDataStore()) }
    }
  }

  private fun showSessionExpiredNotification(featureContext: Set<LoginFeature>) {
    val features = featureContext.joinToString(",") { it.key }
    notificationGroup
      .createNotification(
        "Authentication error",
        "Your session (for $features) has expired. Please sign in again",
        NotificationType.WARNING,
      )
      .addAction(
        NotificationAction.createExpiring("Sign in...") { _, _ ->
          GoogleLoginService.instance.logInBlocking(
            featureContext,
            preferredUser = PreferredUser.User(email),
            loginCompletedCallback = null,
            loginType = GoogleLoginPluginEvent.LoginType.AUTH_ERROR_NOTIFICATION_LOGIN,
          )
        }
      )
      .notify(null)
  }

  data class OAuthData(val credential: Credential, val allowedFeatures: Set<LoginFeature>)

  companion object {
    private val jsonFactory: JsonFactory = GsonFactory()

    /**
     * Conducts a user interaction, which involves a browser to allow the user to attempt to sign
     * in, and returns a result indicating whether the user is successfully signed in.
     *
     * The caller would generate their own Google authorization URL which allows the user to set
     * their local http server. This allows the user to get the authorization code from a local
     * server that OAuth can redirect to.
     *
     * @return a new GoogleLoginState if the user successfully logged in, null otherwise.
     */
    fun loginAndCreate(
      features: Set<LoginFeature>,
      preferredUser: String?,
      transport: HttpTransport,
      uiFacade: UiFacade,
      oAuthServer: OAuthServer,
      settings: GoogleLoginApplicationSettings,
      loginType: GoogleLoginPluginEvent.LoginType,
    ): GoogleLoginState? {
      val enforcedFeatures =
        setOfNotNull(
          LoginFeature.getExtensionByKey(UserInfoEnforcedFeature.KEY),
          LoginFeature.getExtensionByKey(NotificationsEnforcedFeature.KEY),
        )
      val featuresRequired = features + enforcedFeatures

      val scopesRequired = featuresRequired.flatMap { it.oAuthScopes }.map { it.scope }
      var loginState: GoogleLoginState? = null

      val success =
        uiFacade.interactWithBrowser(
          scopesRequired,
          preferredUser,
          featuresRequired.mapNotNull { it.handler },
        ) { authorizationCodeHolder ->
          val authResponse: GoogleTokenResponse = oAuthServer.getToken(authorizationCodeHolder)

          GoogleLoginState(
              transport,
              uiFacade,
              oAuthServer,
              settings,
              authResponse,
              featuresRequired,
            )
            .also { loginState = it }
            .getCredential()
        }
      return if (success) {
        enforcedFeatures.forEach {
          it.onLoginCompleted?.onCompleted(
            PreferredUser.User(checkNotNull(loginState).email),
            loginType,
          )
        }
        loginState
      } else {
        null
      }
    }

    fun createFromPersistence(
      oAuthDataStore: OAuthDataStore,
      transport: HttpTransport,
      uiFacade: UiFacade,
      oAuthServer: OAuthServer,
      settings: GoogleLoginApplicationSettings,
    ): GoogleLoginState {
      return GoogleLoginState(transport, uiFacade, oAuthServer, settings, oAuthDataStore.userEmail)
        .apply {
          val refreshToken = oAuthDataStore.refreshToken ?: return@apply

          val credential =
            makeCredential(
              accessToken = null,
              refreshToken = refreshToken,
              accessTokenExpiryTimeInSeconds = 0,
            )
          oAuthData.set(
            OAuthData(credential = credential, allowedFeatures = oAuthDataStore.allowedFeatures)
          )
        }
    }
  }
}
