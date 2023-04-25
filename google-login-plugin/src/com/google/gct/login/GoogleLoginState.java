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
package com.google.gct.login;

import com.android.tools.analytics.UsageTracker;
import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.auth.oauth2.TokenResponseException;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeTokenRequest;
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets;
import com.google.api.client.googleapis.auth.oauth2.GoogleCredential;
import com.google.api.client.googleapis.auth.oauth2.GoogleRefreshTokenRequest;
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse;
import com.google.api.client.http.HttpRequestFactory;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.jackson2.JacksonFactory;
import com.google.common.collect.Lists;
import com.google.gct.login.common.LoginListener;
import com.google.gct.login.common.OAuthData;
import com.google.gct.login.common.OAuthDataStore;
import com.google.gct.login.common.UiFacade;
import com.google.gct.login.common.VerificationCodeHolder;
import com.google.wireless.android.sdk.stats.AndroidStudioEvent;
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent;
import com.intellij.notification.NotificationAction;
import com.intellij.notification.NotificationGroup;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.diagnostic.Logger;
import java.io.IOException;
import java.util.Collection;
import java.util.GregorianCalendar;
import java.util.SortedSet;
import java.util.function.Function;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.VisibleForTesting;

/**
 * Provides methods for logging into and out of Google services via OAuth 2.0, and for fetching
 * credentials while a user is logged in.
 *
 * <p>This class is platform independent, but an instance is constructed with platform-specific
 * implementations of the {@link OAuthDataStore} interface to store credentials persistently on
 * the platform, the {@link UiFacade} interface to perform certain user interactions using the
 * platform UI.
 */
public class GoogleLoginState {
  private static final String EXPIRED_OR_REVOKED_MESSAGE = "Token has been expired or revoked.";
  @NotNull private static final NotificationGroup notificationGroup =
    NotificationGroup.findRegisteredGroup("Google Login");
  private static boolean isNotificationShowing = false;

  private static final JsonFactory jsonFactory = new JacksonFactory();
  private static final HttpTransport transport = new NetHttpTransport();

  private final GoogleClientSecrets clientSecrets;
  private final SortedSet<String> oAuthScopes;
  private final OAuthDataStore authDataStore;
  private final UiFacade uiFacade;
  private final UserInfoRetriever userInfoRetriever;

  private Credential oAuth2Credential;
  private String accessToken;
  private long accessTokenExpiryTime;
  private String refreshToken;
  private boolean isLoggedIn;
  private String email;
  private boolean connected; // whether we connected to the internet
  private final Function<VerificationCodeHolder, GoogleAuthorizationCodeTokenRequest> authCodeTokenRequestFactory;

  private final Collection<LoginListener> listeners;

  /**
   * Logs the login state change event
   *
   * @param eventKind - GoogleLoginPluginEvent.EventKind that is to be logged
   */
  static void trackEvent(GoogleLoginPluginEvent.EventKind eventKind) {
    UsageTracker.log(
      AndroidStudioEvent.newBuilder()
        .setKind(AndroidStudioEvent.EventKind.GOOGLE_LOGIN_EVENT)
        .setGoogleLoginEvent(
          GoogleLoginPluginEvent.newBuilder().setEvent(eventKind).build()
        )
    );
  }


  /**
   * Construct a new platform-specific {@code GoogleLoginState} for a specified client application
   * and specified authorization scopes.
   *
   * @param clientSecrets api info for the client application
   * @param oAuthScopes   the specified authorization scopes
   * @param authDataStore a platform-specific implementation of the {@link OAuthDataStore} interface
   * @param uiFacade      a platform-specific implementation of the {@link UiFacade} interface
   */
  public static GoogleLoginState create(
    GoogleClientSecrets clientSecrets, SortedSet<String> oAuthScopes,
    OAuthDataStore authDataStore, UiFacade uiFacade, boolean trackLogin) {
    Function<VerificationCodeHolder, GoogleAuthorizationCodeTokenRequest> authCodeTokenRequestFactory =
      (verificationCodeHolder) -> new GoogleAuthorizationCodeTokenRequest(
        transport,
        jsonFactory,
        clientSecrets.getDetails().getClientId(),
        clientSecrets.getDetails().getClientSecret(),
        verificationCodeHolder.getVerificationCode(),
        verificationCodeHolder.getRedirectUrl()
      );
    UserInfoRetriever userInfoRetriever = UserInfoRetriever.Companion.create();
    return create(clientSecrets, oAuthScopes, authDataStore, uiFacade, trackLogin, userInfoRetriever, authCodeTokenRequestFactory);
  }

  @VisibleForTesting
  static GoogleLoginState create(
    GoogleClientSecrets clientSecrets, SortedSet<String> oAuthScopes,
    OAuthDataStore authDataStore, UiFacade uiFacade, boolean trackLogin, UserInfoRetriever userInfoRetriever,
    Function<VerificationCodeHolder, GoogleAuthorizationCodeTokenRequest> authCodeTokenRequestFactory
  ) {
    GoogleLoginState state = new GoogleLoginState(clientSecrets, oAuthScopes, authDataStore, uiFacade,
                                                  userInfoRetriever, authCodeTokenRequestFactory);
    if (trackLogin && state.isLoggedIn) {
      trackEvent(GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS);
    }
    return state;
  }

  private GoogleLoginState(
    GoogleClientSecrets clientSecrets, SortedSet<String> oAuthScopes,
    OAuthDataStore authDataStore, UiFacade uiFacade, UserInfoRetriever userInfoRetriever,
    Function<VerificationCodeHolder, GoogleAuthorizationCodeTokenRequest> authCodeTokenRequestFactory
  ) {
    this.clientSecrets = clientSecrets;
    this.oAuthScopes = oAuthScopes;
    this.authDataStore = authDataStore;
    this.uiFacade = uiFacade;

    this.isLoggedIn = false;
    this.email = "";
    this.userInfoRetriever = userInfoRetriever;
    this.authCodeTokenRequestFactory = authCodeTokenRequestFactory;
    connected = true; // assume we're connected until checkCredentials is called

    listeners = Lists.newLinkedList();
    retrieveSavedCredentials();
  }

  /**
   * Register a specified {@link LoginListener} to be notified of changes to the logged-in state.
   *
   * @param listener the specified {@code LoginListener}
   */
  public void addLoginListener(LoginListener listener) {
    synchronized (listeners) {
      listeners.add(listener);
    }
  }

  /**
   * Returns an HttpRequestFactory object that has been signed with the users's
   * authentication headers to use to make http requests. If the user has not
   * signed in, this method will block and pop up the login dialog to the user.
   * If the user cancels signing in, this method will return null.
   *
   * <p>If the access token that was used to sign this transport was revoked or
   * has expired, then execute() invoked on Request objects constructed from
   * this transport will throw an exception, for example,
   * "com.google.api.client.http.HttpResponseException: 401 Unauthorized"
   *
   * @param message The message to display in the login dialog if the user needs
   *                to log in to complete this action. If null, then no message area
   *                is created. See {@link #logIn(String)}
   */
  public HttpRequestFactory createRequestFactory(@Nullable String message) {
    if (!checkLoggedIn(message)) {
      return null;
    }
    return transport.createRequestFactory(oAuth2Credential);
  }

  /**
   * Makes a request to get an OAuth2 access token from the OAuth2 refresh token
   * if it is expired.
   *
   * @return an OAuth2 token, or null if there was an error or if the user
   * wasn't signed in and canceled signing in.
   * @throws IOException if something goes wrong while fetching the token.
   */
  public synchronized String fetchAccessToken() throws IOException {
    if (!isLoggedIn) {
      return null;
    }

    if (isAccessTokenExpired(accessTokenExpiryTime)) {
      fetchOAuth2Token();
    }

    return accessToken;
  }

  private static boolean isAccessTokenExpired(long expirationTimeInSeconds) {
    // Backwards compat: consider token expired if it was never initialized
    if (expirationTimeInSeconds == 0) return true;

    long currentTimeInSeconds = new GregorianCalendar().getTimeInMillis() / 1000;
    return currentTimeInSeconds >= expirationTimeInSeconds;
  }

  public String fetchOAuth2ClientId() {
    return clientSecrets.getDetails().getClientId();
  }

  public String fetchOAuth2ClientSecret() {
    return clientSecrets.getDetails().getClientSecret();
  }

  /**
   * Returns the OAuth2 refresh token, logging in to obtain it if necessary. If the user has not
   * signed in, this method blocks and prompts the user to log in.
   *
   * @return the refresh token, or {@code null} if the user cancels out of a request to log in
   */
  public String fetchOAuth2RefreshToken() {
    if (!checkLoggedIn(null)) {
      return null;
    }
    return refreshToken;
  }

  /**
   * Makes a request to get an OAuth2 access token from the OAuth2 refresh
   * token. This token is short lived.
   *
   * @throws IOException if something goes wrong while fetching the token.
   */
  private void fetchOAuth2Token() throws IOException {
    if (!checkLoggedIn(null)) {
      return;
    }

    GoogleTokenResponse authResponse;
    try {
      GoogleRefreshTokenRequest request = new GoogleRefreshTokenRequest(
        transport, jsonFactory, refreshToken, clientSecrets.getDetails().getClientId(), clientSecrets.getDetails().getClientSecret());
      authResponse = request.execute();
    }
    catch (TokenResponseException e) {
      if (e.getDetails().getErrorDescription().equals(EXPIRED_OR_REVOKED_MESSAGE)) {
        getLogger().warn(EXPIRED_OR_REVOKED_MESSAGE, e);
        GoogleLogin.getInstance().logOut(false, true);
        showSessionExpiredNotification();
      }
      throw e;
    }
    catch (IOException e) {
      getLogger().warn("Could not obtain an OAuth2 access token.", e);
      throw e;
    }

    accessToken = authResponse.getAccessToken();
    oAuth2Credential.setAccessToken(accessToken);
    accessTokenExpiryTime = new GregorianCalendar().getTimeInMillis() / 1000
                            + authResponse.getExpiresInSeconds();
    saveCredentials();
  }

  private static void showSessionExpiredNotification() {
    if (isNotificationShowing) {
      return;
    }

    isNotificationShowing = true;
    notificationGroup.createNotification(
      "Authentication error",
      "Your session has expired. Please login again",
      NotificationType.WARNING
    ).addAction(
      NotificationAction.createExpiring(
        "Login...",
        (action, notification) -> GoogleLogin.getInstance().logIn()
      )
    ).whenExpired(
      () -> isNotificationShowing = false
    ).notify(null);
  }

  public Credential getCredential() {
    if (oAuth2Credential == null) {
      oAuth2Credential = makeCredential();
    }
    return oAuth2Credential;
  }

  /**
   * @return the user's email address, or the empty string if the user is logged
   * out, or null if the user's email couldn't be retrieved
   */
  public String getEmail() {
    return email;
  }

  /**
   * Returns true if the plugin was able to connect to the internet to try to ,
   * true if there were no stored credentials, and false if there were stored
   * credentials, but it could not connect to verify.
   */
  public boolean isConnected() {
    return connected;
  }

  /**
   * @return true if the user is logged in, false otherwise
   */
  public boolean isLoggedIn() {
    return isLoggedIn;
  }

  /**
   * Conducts a user interaction, which may involve a browser or platform-specific UI widgets,
   * if the user is not already signed in, to allow the user to attempt to sign in, and returns a
   * result indicating whether the user is successfully signed in. (If the user is already signed in
   * when this method is called, then the method immediately returns true, without conducting any
   * user interaction.)
   * <p>
   * The caller would generate their own Google authorization URL which allows the user to set
   * their local http server. This allows the user to get the verification code from a local
   * server that OAuth can redirect to.
   *
   * @param title the title to be displayed at the top of the interaction if the platform supports it, or
   *              {@code null} if no title is to be displayed
   * @return true if the user signed in or is already signed in, false otherwise
   */
  public boolean logIn(@Nullable String title) {
    if (isLoggedIn) {
      return true;
    }

    connected = true;
    VerificationCodeHolder verificationCodeHolder =
      uiFacade.obtainVerificationCodeFromExternalUserInteraction(title, OAuthScopeRegistry.getScopes());

    if (verificationCodeHolder == null) {
      return false;
    }

    GoogleAuthorizationCodeTokenRequest authRequest = authCodeTokenRequestFactory.apply(verificationCodeHolder);
    GoogleTokenResponse authResponse;
    try {
      authResponse = authRequest.execute();
    }
    catch (IOException e) {
      uiFacade.showErrorDialog(
        "Error while signing in",
        "An error occurred while trying to sign in: " + e.getMessage());
      getLogger().warn("Could not sign in", e);
      return false;
    }
    isLoggedIn = true;
    trackEvent(GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS);
    updateUserCredentials(authResponse);
    return true;
  }

  /**
   * Logs the user out.
   *
   * @param showPrompt if true, opens a prompt asking if the user really wants
   *                   to log out. If false, the user is logged out
   * @return true if the user was logged out or is already logged out, and false
   * if the user chose not to log out
   */
  public boolean logOut(boolean showPrompt, boolean isForced) {
    if (!isLoggedIn) {
      return true;
    }

    if (showPrompt && !uiFacade.askYesOrNo("Sign out?", "Are you sure you want to sign out?")) {
      // user rejected sign out
      return false;
    }

    email = "";
    isLoggedIn = false;
    if (isForced) {
      trackEvent(GoogleLoginPluginEvent.EventKind.FORCE_LOGOUT);
    }
    else {
      trackEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS);
    }
    authDataStore.clearStoredOAuthData();

    notifyLoginStatusChange(false);
    uiFacade.notifyStatusIndicator();
    return true;
  }

  public Credential makeCredential() {
    Credential cred =
      new GoogleCredential.Builder()
        .setJsonFactory(jsonFactory)
        .setTransport(transport)
        .setClientSecrets(clientSecrets)
        .build();
    cred.setAccessToken(accessToken);
    cred.setRefreshToken(refreshToken);
    return cred;
  }

  private void updateUserCredentials(GoogleTokenResponse tokenResponse) {
    refreshToken = tokenResponse.getRefreshToken();
    accessToken = tokenResponse.getAccessToken();
    oAuth2Credential = makeCredential();
    accessTokenExpiryTime = System.currentTimeMillis() / 1000
                            + tokenResponse.getExpiresInSeconds();
    email = userInfoRetriever.retrieveEmail(transport, jsonFactory, oAuth2Credential);
    saveCredentials();
    uiFacade.notifyStatusIndicator();
    notifyLoginStatusChange(true);
  }

  private void retrieveSavedCredentials() {
    OAuthData savedAuthState = authDataStore.loadOAuthData();

    // the stored email can be null in the case where the external browser
    // was launched, because we can't extract the email from the external
    // browser
    if (savedAuthState.getRefreshToken() == null) {
      authDataStore.clearStoredOAuthData();
      return;
    }

    accessToken = savedAuthState.getAccessToken();
    refreshToken = savedAuthState.getRefreshToken();
    accessTokenExpiryTime = savedAuthState.getAccessTokenExpiryTime();
    email = savedAuthState.getStoredEmail();
    isLoggedIn = true;

    if (!oAuthScopes.equals(savedAuthState.getStoredScopes())) {
      getLogger().warn(
        "OAuth scope set for stored credentials no longer valid, logging out.");
      getLogger().warn(oAuthScopes + " vs. " + savedAuthState.getStoredScopes());
      logOut(false, true);
    }

    oAuth2Credential = makeCredential();
  }

  private boolean checkLoggedIn(String msg) {
    if (!isLoggedIn) {
      boolean rc = logIn(msg);
      if (!rc) {
        return false;
      }
      uiFacade.notifyStatusIndicator();
    }
    return true;
  }

  private void notifyLoginStatusChange(boolean login) {
    synchronized (listeners) {
      for (LoginListener listener : listeners) {
        try {
          listener.statusChanged(login);
        }
        catch (Throwable t) {
          getLogger().error("Exception in LoginListener", t);
        }
      }
    }
  }

  @NotNull
  private static Logger getLogger() {
    return Logger.getInstance(GoogleLoginState.class);
  }

  private void saveCredentials() {
    if (!isLoggedIn) {
      authDataStore.clearStoredOAuthData();
    }
    else {
      OAuthData creds =
        new OAuthData(accessToken, refreshToken, email, oAuthScopes, accessTokenExpiryTime);
      authDataStore.saveOAuthData(creds);
    }
  }
}
