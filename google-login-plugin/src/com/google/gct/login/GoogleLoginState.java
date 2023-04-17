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
import com.google.api.client.googleapis.auth.oauth2.GoogleCredential;
import com.google.api.client.googleapis.auth.oauth2.GoogleRefreshTokenRequest;
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse;
import com.google.api.client.http.GenericUrl;
import com.google.api.client.http.HttpRequest;
import com.google.api.client.http.HttpRequestFactory;
import com.google.api.client.http.HttpResponse;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.jackson2.JacksonFactory;
import com.google.common.collect.Lists;
import com.google.common.reflect.TypeToken;
import com.google.gct.login.common.LoginListener;
import com.google.gct.login.common.OAuthData;
import com.google.gct.login.common.OAuthDataStore;
import com.google.gct.login.common.UiFacade;
import com.google.gct.login.common.VerificationCodeHolder;
import com.google.gson.Gson;
import com.google.wireless.android.sdk.stats.AndroidStudioEvent;
import com.google.wireless.android.sdk.stats.GoogleLoginPluginEvent;
import com.intellij.notification.NotificationAction;
import com.intellij.notification.NotificationGroup;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.diagnostic.Logger;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.GregorianCalendar;
import java.util.Objects;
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

  private static final String GET_EMAIL_URL = "https://openidconnect.googleapis.com/v1/userinfo";
  private static final String EXPIRED_OR_REVOKED_MESSAGE = "Token has been expired or revoked.";
  private static final NotificationGroup notificationGroup =
    Objects.requireNonNull(NotificationGroup.findRegisteredGroup("Google Login"));
  private static boolean isNotificationShowing = false;

  private static final JsonFactory jsonFactory = new JacksonFactory();
  private static final HttpTransport transport = new NetHttpTransport();

  private final String clientId;
  private final String clientSecret;
  private final SortedSet<String> oAuthScopes;
  private final OAuthDataStore authDataStore;
  private final UiFacade uiFacade;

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
   * @param clientId the client ID for the specified client application
   * @param clientSecret the client secret for the specified client application
   * @param oAuthScopes the specified authorization scopes
   * @param authDataStore
   *     a platform-specific implementation of the {@link OAuthDataStore} interface
   * @param uiFacade a platform-specific implementation of the {@link UiFacade} interface
   */
  public GoogleLoginState(
    String clientId, String clientSecret, SortedSet<String> oAuthScopes,
    OAuthDataStore authDataStore, UiFacade uiFacade, boolean trackLogin) {
    this(clientId, clientSecret, oAuthScopes,
      authDataStore, uiFacade, trackLogin,
      (verificationCodeHolder) -> new GoogleAuthorizationCodeTokenRequest(
        transport,
        jsonFactory,
        clientId,
        clientSecret,
        verificationCodeHolder.getVerificationCode(),
        verificationCodeHolder.getRedirectUrl()
      )
    );
  }

  @VisibleForTesting
  public GoogleLoginState(
    String clientId, String clientSecret, SortedSet<String> oAuthScopes,
    OAuthDataStore authDataStore, UiFacade uiFacade, boolean trackLogin,
    Function<VerificationCodeHolder, GoogleAuthorizationCodeTokenRequest> authCodeTokenRequestFactory
  ) {
    this.clientId = clientId;
    this.clientSecret = clientSecret;
    this.oAuthScopes = oAuthScopes;
    this.authDataStore = authDataStore;
    this.uiFacade = uiFacade;

    this.isLoggedIn = false;
    this.email = "";
    this.authCodeTokenRequestFactory = authCodeTokenRequestFactory;
    connected = true; // assume we're connected until checkCredentials is called

    listeners = Lists.newLinkedList();
    retrieveSavedCredentials(trackLogin);
  }

  /**
   * Register a specified {@link LoginListener} to be notified of changes to the logged-in state.
   *
   * @param listener the specified {@code LoginListener}
   */
  public void addLoginListener(LoginListener listener) {
    synchronized(listeners) {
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
   *          to log in to complete this action. If null, then no message area
   *          is created. See {@link #logIn(String)}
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
   *         wasn't signed in and canceled signing in.
   * @throws IOException if something goes wrong while fetching the token.
   *
   */
  public synchronized String fetchAccessToken() throws IOException {
    if (!isLoggedIn) {
      return null;
    }
    if (accessTokenExpiryTime != 0) {
      long currentTime = new GregorianCalendar().getTimeInMillis() / 1000;
      if (currentTime >= accessTokenExpiryTime) {
        fetchOAuth2Token();
      }
    } else {
      fetchOAuth2Token();
    }
    return accessToken;
  }

  public String fetchOAuth2ClientId() {
    return clientId;
  }

  public String fetchOAuth2ClientSecret() {
    return clientSecret;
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

    try {
      GoogleRefreshTokenRequest request = new GoogleRefreshTokenRequest(
        transport, jsonFactory, refreshToken, clientId, clientSecret);
      GoogleTokenResponse authResponse = request.execute();
      accessToken = authResponse.getAccessToken();
      oAuth2Credential.setAccessToken(accessToken);
      accessTokenExpiryTime = new GregorianCalendar().getTimeInMillis() / 1000
                              + authResponse.getExpiresInSeconds();
    } catch (TokenResponseException e) {
      if (e.getDetails().getErrorDescription().equals(EXPIRED_OR_REVOKED_MESSAGE)) {
        getLogger().warn(EXPIRED_OR_REVOKED_MESSAGE, e);
        if (!isNotificationShowing) {
          isNotificationShowing = true;
          GoogleLogin.getInstance().logOut(false, true);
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
        throw e;
      }
    } catch (IOException e) {
      getLogger().warn("Could not obtain an OAuth2 access token.", e);
      throw e;
    }
    saveCredentials();
  }

  public Credential getCredential() {
    if (oAuth2Credential == null) {
      oAuth2Credential = makeCredential();
    }
    return oAuth2Credential;
  }

  /**
   * @return the user's email address, or the empty string if the user is logged
   *         out, or null if the user's email couldn't be retrieved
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
   *
   * The caller would generate their own Google authorization URL which allows the user to set
   * their local http server. This allows the user to get the verification code from a local
   * server that OAuth can redirect to.
   *
   * @param title
   *     the title to be displayed at the top of the interaction if the platform supports it, or
   *     {@code null} if no title is to be displayed
   * @return true if the user signed in or is already signed in, false otherwise
   */
  public boolean logIn(@Nullable String title) {

    if (isLoggedIn) {
      return true;
    }

    connected = true;
    VerificationCodeHolder verificationCodeHolder =
      uiFacade.obtainVerificationCodeFromExternalUserInteraction(title);

    if (verificationCodeHolder == null) {
      return false;
    }

    GoogleAuthorizationCodeTokenRequest authRequest = authCodeTokenRequestFactory.apply(verificationCodeHolder);
    GoogleTokenResponse authResponse;
    try {
      authResponse = authRequest.execute();
    } catch (IOException e) {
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
   *          to log out. If false, the user is logged out
   * @return true if the user was logged out or is already logged out, and false
   *         if the user chose not to log out
   */
  public boolean logOut(boolean showPrompt, boolean isForced) {
    if (!isLoggedIn) {
      return true;
    }

    boolean logOut = true;
    if (showPrompt) {
      logOut = uiFacade.askYesOrNo("Sign out?", "Are you sure you want to sign out?");
    }

    if (logOut) {
      email = "";
      isLoggedIn = false;
      if (isForced) {
        trackEvent(GoogleLoginPluginEvent.EventKind.FORCE_LOGOUT);
      } else {
        trackEvent(GoogleLoginPluginEvent.EventKind.LOGOUT_WITH_SUCCESS);
      }
      authDataStore.clearStoredOAuthData();

      notifyLoginStatusChange(false);
      uiFacade.notifyStatusIndicator();
      return true;
    }
    return false;
  }

  public Credential makeCredential() {
    Credential cred =
      new GoogleCredential.Builder()
        .setJsonFactory(jsonFactory)
        .setTransport(transport)
        .setClientSecrets(clientId, clientSecret)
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
    email = queryEmail(createRequestFactory(null));
    saveCredentials();
    uiFacade.notifyStatusIndicator();
    notifyLoginStatusChange(true);
  }

  private void retrieveSavedCredentials(boolean trackLogin) {

    OAuthData savedAuthState = authDataStore.loadOAuthData();

    // the stored email can be null in the case where the external browser
    // was launched, because we can't extract the email from the external
    // browser
    if (savedAuthState.getRefreshToken() == null || savedAuthState.getStoredScopes() == null) {
      authDataStore.clearStoredOAuthData();
      return;
    }

    accessToken = savedAuthState.getAccessToken();
    refreshToken = savedAuthState.getRefreshToken();
    accessTokenExpiryTime = savedAuthState.getAccessTokenExpiryTime();
    this.email = savedAuthState.getStoredEmail();

    isLoggedIn = true;
    if (trackLogin) {
      trackEvent(GoogleLoginPluginEvent.EventKind.LOGIN_WITH_SUCCESS);
    }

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
    synchronized(listeners) {
      for (LoginListener listener : listeners) {
        try {
          listener.statusChanged(login);
        } catch (Throwable t) {
          getLogger().error("Exception in LoginListener", t);
        }
      }
    }
  }

  @VisibleForTesting
  protected static String queryEmail(HttpRequestFactory requestFactory) {
    String url = GET_EMAIL_URL;

    HttpResponse resp;
    try {
      HttpRequest get = requestFactory.buildGetRequest(new GenericUrl(url));
      resp = get.execute();
      Type responseData = new TypeToken<LoginResponseHolder>() {}.getType();
      LoginResponseHolder loginResponseHolder =
        new Gson()
          .fromJson(
            new InputStreamReader(resp.getContent(), StandardCharsets.UTF_8), responseData);

      String userEmail = loginResponseHolder.getEmail();
      if (userEmail == null) {
        throw new Exception("Response from server is invalid.");
      }

      return userEmail;

    } catch (Exception e) {
      // catch exception in case something goes wrong in parsing the response
      getLogger().error("Could not parse email after Google service sign-in", e);
    }

    return null;
  }

  private static @NotNull Logger getLogger() {
    return Logger.getInstance(GoogleLoginState.class);
  }

  private void saveCredentials() {
    if (!isLoggedIn) {
      authDataStore.clearStoredOAuthData();
    } else {
      OAuthData creds =
        new OAuthData(
          accessToken, refreshToken, email, oAuthScopes, accessTokenExpiryTime);
      authDataStore.saveOAuthData(creds);
    }
  }

  @SuppressWarnings("unused")
  private static class LoginResponseHolder {
    private String sub;
    private String picture;
    private String email;
    private String email_verified;
    private String hd;

    private String getSub() {
      return sub;
    }

    private String getPicture() {
      return picture;
    }

    private String getEmail() {
      return email;
    }

    private String getEmail_verified() {
      return email_verified;
    }

    private String getHd() {
      return hd;
    }
  }
}
