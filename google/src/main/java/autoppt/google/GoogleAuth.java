package autoppt.google;

import autoppt.core.log.Redactor;
import autoppt.core.model.AccessToken;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.SignInResult;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import com.google.api.client.auth.oauth2.AuthorizationCodeTokenRequest;
import com.google.api.client.auth.oauth2.ClientParametersAuthentication;
import com.google.api.client.auth.oauth2.RefreshTokenRequest;
import com.google.api.client.auth.oauth2.TokenResponse;
import com.google.api.client.auth.oauth2.TokenResponseException;
import com.google.api.client.http.GenericUrl;
import com.google.api.client.http.HttpTransport;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Google sign-in and the access token (contract C1, security-design S4; functional-spec W3, W7).
 *
 * <p>{@link #signIn()} uses PKCE (S256) and a {@code state}, both from {@link SecureRandom}, and
 * the app's own {@link LoopbackReceiver}; the Google OAuth client library is used only for the code
 * exchange and the refresh. The wait ends as {@code CANCELLED} on {@code access_denied}, on {@link
 * #cancelSignIn()}, and after 5 minutes. After the exchange the granted {@code scope} is split on
 * spaces and each full scope address must be a member, compared exactly; a missing one saves
 * nothing and gives {@code MISSING_ACCESS}. The refresh token is saved only on {@code SIGNED_IN}.
 *
 * <p>Token endpoint errors {@code invalid_client}, {@code unauthorized_client} and {@code
 * deleted_client} are {@code KeyRejected}, at the exchange and at a refresh; {@code invalid_grant}
 * at a refresh is {@code SignInExpired}. Every access token is given to the {@link Redactor} as
 * soon as it is received, before it is used. Nothing here logs a token, a code, the verifier or the
 * client secret. The token requests have the ordinary Google timeouts (connect 10 s, read 30 s) and
 * no whole-call deadline (Changed 2026-12-06, simplification).
 *
 * <p>One instance per app (review R6-03): the cached access token, the waiting sign-in that {@link
 * #cancelSignIn()} ends, and the credential lock only work when every user shares it.
 */
@Singleton
public final class GoogleAuth implements GoogleAuthPort {

  static final String PRESENTATIONS = "https://www.googleapis.com/auth/presentations";
  static final String DRIVE = "https://www.googleapis.com/auth/drive";

  private static final Set<String> CLIENT_REJECTED =
      Set.of("invalid_client", "unauthorized_client", "deleted_client");

  /** A token closer than this to its end is refreshed first. */
  private static final Duration EXPIRY_MARGIN = Duration.ofSeconds(60);

  private static final Duration DEFAULT_LIFETIME = Duration.ofHours(1);
  private static final Logger LOG = LoggerFactory.getLogger(GoogleAuth.class);

  /** How long the sign-in waits for the browser (NFR2.8, security-design S4). */
  static final Duration SIGN_IN_WAIT = Duration.ofMinutes(5);

  private final HttpTransport transport;
  private final SecretStore secrets;
  private final Redactor redactor;
  private final BrowserOpener browser;
  private final GoogleEndpoints endpoints;
  private final Duration signInWait;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();
  private final AtomicReference<LoopbackReceiver> waiting = new AtomicReference<>();
  private final ReentrantLock refreshLock = new ReentrantLock();
  private volatile AccessToken current;

  @Inject
  public GoogleAuth(
      SecretStore secrets,
      Redactor redactor,
      BrowserOpener browser,
      GoogleEndpoints endpoints,
      Clock clock) {
    this(GoogleClients.STANDARD, secrets, redactor, browser, endpoints, clock, SIGN_IN_WAIT);
  }

  /** For tests: another transport and a shorter wait for the browser. */
  GoogleAuth(
      HttpTransport transport,
      SecretStore secrets,
      Redactor redactor,
      BrowserOpener browser,
      GoogleEndpoints endpoints,
      Clock clock,
      Duration signInWait) {
    this.transport = transport;
    this.secrets = secrets;
    this.redactor = redactor;
    this.browser = browser;
    this.endpoints = endpoints;
    this.clock = clock;
    this.signInWait = signInWait;
  }

  @Override
  public SignInResult signIn() throws PortFailure {
    SetupKeys keys =
        secrets
            .load()
            .map(Secrets::keys)
            .orElseThrow(() -> new PortFailure(Kind.Unexpected, "GOOGLE_SIGN_IN_NO_KEYS"));
    String verifier = randomText();
    String state = randomText();
    LoopbackReceiver receiver = startReceiver(state);
    Thread shutdownHook = new Thread(receiver::stopNow, "autoppt-sign-in-stop");
    Runtime.getRuntime().addShutdownHook(shutdownHook);
    waiting.set(receiver);
    try {
      URI redirect = receiver.redirectUri();
      openBrowser(authorizationAddress(keys, redirect, challenge(verifier), state));
      Optional<String> code = receiver.await(signInWait);
      if (code.isEmpty()) {
        if (receiver.refused()) {
          // The browser was sent on to /done; timeout and Cancel stop at once in finally.
          receiver.stopAfterDone();
        }
        LOG.info("google signIn result=CANCELLED");
        return SignInResult.CANCELLED;
      }
      receiver.stopAfterDone();
      SignInResult result = finishSignIn(keys, code.get(), verifier, redirect);
      LOG.info("google signIn result={}", result);
      return result;
    } finally {
      waiting.compareAndSet(receiver, null);
      receiver.stopNow();
      removeHook(shutdownHook);
    }
  }

  @Override
  public void cancelSignIn() {
    LoopbackReceiver receiver = waiting.getAndSet(null);
    if (receiver != null) {
      receiver.cancel();
    }
  }

  @Override
  public AccessToken accessToken() throws PortFailure {
    AccessToken token = current;
    if (isFresh(token)) {
      return token;
    }
    refreshLock.lock();
    try {
      token = current;
      if (isFresh(token)) {
        return token;
      }
      Secrets saved =
          secrets
              .load()
              .orElseThrow(() -> new PortFailure(Kind.SignInExpired, "GOOGLE_NOT_SIGNED_IN"));
      String refreshToken =
          saved
              .googleRefreshToken()
              .orElseThrow(() -> new PortFailure(Kind.SignInExpired, "GOOGLE_NOT_SIGNED_IN"));
      TokenResponse reply = refresh(saved.keys(), refreshToken);
      redactor.register(reply.getRefreshToken());
      AccessToken fresh = received(reply, "GOOGLE_TOKEN_REFRESH");
      current = fresh;
      return fresh;
    } finally {
      refreshLock.unlock();
    }
  }

  /**
   * Takes the credential lock, so a refresh in flight finishes first and its token is then cleared
   * here, and a sign-in that commits later wins over this sign-out (review R6-01).
   */
  @Override
  public void signOut() {
    refreshLock.lock();
    try {
      current = null;
      secrets.removeRefreshToken();
      LOG.info("google signOut done");
    } catch (PortFailure failure) {
      LOG.warn("google signOut kind={} code={}", failure.kind(), failure.code());
    } catch (IOException e) {
      LOG.warn("google signOut kind={} code={}", Kind.Unexpected, "GOOGLE_SIGN_OUT_IO");
    } finally {
      refreshLock.unlock();
    }
  }

  private SignInResult finishSignIn(SetupKeys keys, String code, String verifier, URI redirect)
      throws PortFailure {
    TokenResponse reply = exchange(keys, code, verifier, redirect);
    redactor.register(reply.getRefreshToken());
    AccessToken token = received(reply, "GOOGLE_TOKEN_EXCHANGE");
    if (!grantsEveryScope(reply.getScope())) {
      return SignInResult.MISSING_ACCESS;
    }
    String refreshToken = reply.getRefreshToken();
    if (refreshToken == null || refreshToken.isBlank()) {
      throw new PortFailure(Kind.Unexpected, "GOOGLE_TOKEN_EXCHANGE_NO_REFRESH_TOKEN");
    }
    // Saved and cached under the credential lock, so sign-in and sign-out each commit whole and
    // the one that takes the lock last decides the state.
    refreshLock.lock();
    try {
      secrets.saveRefreshToken(refreshToken);
      current = token;
    } catch (IOException e) {
      throw new PortFailure(Kind.Unexpected, "GOOGLE_SAVE_REFRESH_TOKEN", e);
    } finally {
      refreshLock.unlock();
    }
    return SignInResult.SIGNED_IN;
  }

  /** The access token of a token reply, registered with the redactor before anything uses it. */
  private AccessToken received(TokenResponse reply, String call) throws PortFailure {
    String value = reply.getAccessToken();
    if (value == null || value.isBlank()) {
      throw new PortFailure(Kind.Malformed, call + "_NO_ACCESS_TOKEN");
    }
    redactor.register(value);
    Long seconds = reply.getExpiresInSeconds();
    Duration lifetime =
        seconds == null || seconds <= 0 ? DEFAULT_LIFETIME : Duration.ofSeconds(seconds);
    return new AccessToken(value, clock.instant().plus(lifetime));
  }

  /** The granted scopes, split on spaces, must hold both full addresses exactly (review S-02). */
  static boolean grantsEveryScope(String granted) {
    if (granted == null) {
      return false;
    }
    Set<String> members = Arrays.stream(granted.split(" ")).collect(Collectors.toSet());
    return members.contains(PRESENTATIONS) && members.contains(DRIVE);
  }

  private boolean isFresh(AccessToken token) {
    return token != null && token.expiresAt().isAfter(clock.instant().plus(EXPIRY_MARGIN));
  }

  private TokenResponse exchange(SetupKeys keys, String code, String verifier, URI redirect)
      throws PortFailure {
    String call = "GOOGLE_TOKEN_EXCHANGE";
    try {
      return new AuthorizationCodeTokenRequest(
              transport, GoogleClients.JSON, new GenericUrl(endpoints.token()), code)
          .setRedirectUri(redirect.toString())
          .setClientAuthentication(
              new ClientParametersAuthentication(keys.googleClientId(), keys.googleClientSecret()))
          .setRequestInitializer(GoogleClients::plainRequest)
          .set("code_verifier", verifier)
          .execute();
    } catch (TokenResponseException e) {
      throw tokenFailure(call, e, false);
    } catch (IOException e) {
      throw GoogleFailures.from(call, e);
    }
  }

  private TokenResponse refresh(SetupKeys keys, String refreshToken) throws PortFailure {
    String call = "GOOGLE_TOKEN_REFRESH";
    long start = System.nanoTime();
    try {
      TokenResponse reply;
      try {
        reply =
            new RefreshTokenRequest(
                    transport, GoogleClients.JSON, new GenericUrl(endpoints.token()), refreshToken)
                .setClientAuthentication(
                    new ClientParametersAuthentication(
                        keys.googleClientId(), keys.googleClientSecret()))
                .setRequestInitializer(GoogleClients::plainRequest)
                .execute();
      } catch (TokenResponseException e) {
        throw tokenFailure(call, e, true);
      } catch (IOException e) {
        throw GoogleFailures.from(call, e);
      }
      LOG.info("google call={} ms={}", call, (System.nanoTime() - start) / 1_000_000);
      return reply;
    } catch (PortFailure failure) {
      LOG.warn("google call={} kind={} code={}", call, failure.kind(), failure.code());
      throw failure;
    }
  }

  /**
   * Maps an error reply from the token endpoint (contract C11), at the code exchange and at
   * refresh:
   *
   * <ul>
   *   <li>{@code invalid_client}, {@code unauthorized_client} or {@code deleted_client} is {@code
   *       KeyRejected}, code {@code <call>_<ERROR>}: the setup file's Google client is refused;
   *   <li>any other 401 is {@code KeyRejected}, code {@code <call>_401}: Google sends these errors
   *       with a 401, whose body the standard transport does not pass on (Changed 2026-12-06);
   *   <li>{@code invalid_grant} at refresh is {@code SignInExpired}, code {@code
   *       <call>_INVALID_GRANT} (at the code exchange it falls through to the status rules);
   *   <li>status 429 is {@code RateLimited} (no wait hint), 5xx is {@code ServerBusy};
   *   <li>anything else is {@code Unexpected}, code {@code <call>_<status>}.
   * </ul>
   *
   * Network failures and time-outs on these calls go through {@link GoogleFailures#from}.
   */
  private static PortFailure tokenFailure(String call, TokenResponseException e, boolean refresh) {
    String error = e.getDetails() == null ? null : e.getDetails().getError();
    if (error != null && CLIENT_REJECTED.contains(error)) {
      return new PortFailure(Kind.KeyRejected, call + "_" + error.toUpperCase(Locale.ROOT), e);
    }
    if (refresh && "invalid_grant".equals(error)) {
      return new PortFailure(Kind.SignInExpired, call + "_INVALID_GRANT", e);
    }
    int status = e.getStatusCode();
    if (status == 401) {
      // The standard transport does not hand a 401's body to the token library, so the error
      // name is not readable; at the token endpoint a 401 means the client failed to authenticate
      // (RFC 6749 section 5.2; overrides item 17).
      return new PortFailure(Kind.KeyRejected, call + "_401", e);
    }
    if (status == 429) {
      return new PortFailure(Kind.RateLimited, call + "_429", e);
    }
    if (status >= 500) {
      return new PortFailure(Kind.ServerBusy, call + "_" + status, e);
    }
    return new PortFailure(Kind.Unexpected, call + "_" + status, e);
  }

  private URI authorizationAddress(SetupKeys keys, URI redirect, String challenge, String state) {
    Map<String, String> query = new LinkedHashMap<>();
    query.put("client_id", keys.googleClientId());
    query.put("redirect_uri", redirect.toString());
    query.put("response_type", "code");
    query.put("scope", PRESENTATIONS + " " + DRIVE);
    query.put("code_challenge", challenge);
    query.put("code_challenge_method", "S256");
    query.put("state", state);
    query.put("access_type", "offline");
    query.put("prompt", "consent");
    String encoded =
        query.entrySet().stream()
            .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
            .collect(Collectors.joining("&"));
    return URI.create(endpoints.authorization() + "?" + encoded);
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private LoopbackReceiver startReceiver(String state) throws PortFailure {
    try {
      return LoopbackReceiver.start(state);
    } catch (IOException e) {
      throw new PortFailure(Kind.Unexpected, "GOOGLE_SIGN_IN_SERVER", e);
    }
  }

  private void openBrowser(URI address) throws PortFailure {
    try {
      browser.open(address);
    } catch (IOException | RuntimeException e) {
      throw new PortFailure(Kind.Unexpected, "GOOGLE_SIGN_IN_BROWSER", e);
    }
  }

  private static void removeHook(Thread hook) {
    try {
      Runtime.getRuntime().removeShutdownHook(hook);
    } catch (IllegalStateException shuttingDown) {
      // The app is quitting; the hook stops the server.
    }
  }

  /** 32 random bytes, base64url without padding: 43 characters, as PKCE allows. */
  private String randomText() {
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  /** The S256 challenge of a verifier (RFC 7636). */
  static String challenge(String verifier) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
