package autoppt.google;

import static autoppt.google.TemplateReaderTest.assertKind;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.log.Redactor;
import autoppt.core.model.AccessToken;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.SignInResult;
import autoppt.core.testing.U2;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.sun.net.httpserver.HttpServer;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@U2
class GoogleAuthTest {

  private static final String BOTH_SCOPES = GoogleAuth.PRESENTATIONS + " " + GoogleAuth.DRIVE;
  private static final String ACCESS = "ya29.access-token-1";
  private static final String REFRESH = "1//refresh-token-1";

  private final FakeGoogleServer google = new FakeGoogleServer();
  private final MemorySecretStore secrets = new MemorySecretStore();
  private final Redactor redactor = new Redactor();
  private final MovableClock clock = new MovableClock();
  private final HttpClient browserClient =
      HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();

  /** What the fake browser did: each address it was asked to open and each page it was shown. */
  private final List<URI> opened = new CopyOnWriteArrayList<>();

  private final List<HttpResponse<String>> pages = new CopyOnWriteArrayList<>();
  private final CountDownLatch browserOpened = new CountDownLatch(1);

  @AfterEach
  void stop() {
    google.close();
  }

  private GoogleAuth auth(BrowserOpener browser, Duration signInWait) {
    return new GoogleAuth(
        new NetHttpTransport(), secrets, redactor, browser, google.endpoints(), clock, signInWait);
  }

  private GoogleAuth auth(BrowserOpener browser) {
    return auth(browser, GoogleAuth.SIGN_IN_WAIT);
  }

  /** A browser where the user consents: Google redirects back with a code and the state. */
  private BrowserOpener consentingBrowser(String extraQuery) {
    return address -> {
      opened.add(address);
      Map<String, String> query = query(address);
      URI back =
          URI.create(query.get("redirect_uri") + "?state=" + query.get("state") + extraQuery);
      pages.add(get(back));
      browserOpened.countDown();
    };
  }

  /** A browser showing Google's error page for a bad client: it never comes back. */
  private BrowserOpener browserThatNeverReturns() {
    return address -> {
      opened.add(address);
      browserOpened.countDown();
    };
  }

  private void stubToken(int status, String body) {
    google.wire.stubFor(
        post(urlPathEqualTo("/token"))
            .willReturn(
                aResponse()
                    .withStatus(status)
                    .withHeader("Content-Type", "application/json")
                    .withBody(body)));
  }

  private static String tokens(String scope) {
    return """
        {"access_token": "%s", "expires_in": 3599, "refresh_token": "%s",
         "scope": "%s", "token_type": "Bearer"}"""
        .formatted(ACCESS, REFRESH, scope);
  }

  @Test
  void aConsentingUserIsSignedInWithPkceAndTheRefreshTokenIsSavedAndRedacted() throws Exception {
    stubToken(200, tokens(BOTH_SCOPES));

    SignInResult result = auth(consentingBrowser("&code=4/auth-code-1")).signIn();

    assertThat(result).isEqualTo(SignInResult.SIGNED_IN);
    assertThat(secrets.refreshToken()).contains(REFRESH);
    Map<String, String> asked = query(opened.getFirst());
    assertThat(asked.get("scope")).isEqualTo(BOTH_SCOPES);
    assertThat(asked.get("code_challenge_method")).isEqualTo("S256");
    assertThat(asked.get("state")).hasSize(43);
    assertThat(URI.create(asked.get("redirect_uri")).getHost()).isEqualTo("127.0.0.1");
    String exchange = google.bodies(postRequestedFor(urlPathEqualTo("/token"))).getFirst();
    Map<String, String> form = form(exchange);
    assertThat(form.get("grant_type")).isEqualTo("authorization_code");
    assertThat(form.get("code")).isEqualTo("4/auth-code-1");
    assertThat(GoogleAuth.challenge(form.get("code_verifier")))
        .isEqualTo(asked.get("code_challenge"));
    // The browser was sent on to /done, which shows no query text and caches nothing.
    HttpResponse<String> done = pages.getFirst();
    assertThat(done.uri().getPath()).isEqualTo("/done");
    assertThat(done.uri().getQuery()).isNull();
    assertThat(done.body()).contains("You can close this window").doesNotContain("auth-code");
    assertThat(done.headers().firstValue("Cache-Control")).contains("no-store");
    assertThat(done.headers().firstValue("Referrer-Policy")).contains("no-referrer");
    assertThat(done.headers().firstValue("Content-Security-Policy")).contains("default-src 'none'");
    assertThat(redactor.redact("a " + ACCESS + " b " + REFRESH))
        .isEqualTo("a [removed] b [removed]");
  }

  @Test
  void refusingTheConsentScreenIsCancelledAndNothingIsExchangedOrSaved() throws Exception {
    SignInResult result = auth(consentingBrowser("&error=access_denied")).signIn();

    assertThat(result).isEqualTo(SignInResult.CANCELLED);
    assertThat(secrets.refreshToken()).isEmpty();
    google.wire.verify(0, postRequestedFor(urlPathEqualTo("/token")));
  }

  @Test
  void cancelEndsAWaitThatGoogleNeverAnswersAtOnceAndStopsTheLoopbackServer() throws Exception {
    GoogleAuth auth = auth(browserThatNeverReturns(), GoogleAuth.SIGN_IN_WAIT);
    CompletableFuture<SignInResult> waiting = new CompletableFuture<>();
    Thread.ofVirtual()
        .start(
            () -> {
              try {
                waiting.complete(auth.signIn());
              } catch (Exception e) {
                waiting.completeExceptionally(e);
              }
            });
    assertThat(browserOpened.await(5, TimeUnit.SECONDS)).isTrue();
    URI redirect = URI.create(query(opened.getFirst()).get("redirect_uri"));

    long start = System.nanoTime();
    auth.cancelSignIn();

    // Room for a slow runner, and far below the 5 minutes the wait would otherwise last.
    assertThat(waiting.get(5, TimeUnit.SECONDS)).isEqualTo(SignInResult.CANCELLED);
    assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(3_000);
    assertThatThrownBy(() -> new Socket(redirect.getHost(), redirect.getPort()).close())
        .isInstanceOf(ConnectException.class);
    auth.cancelSignIn(); // nothing is waiting now: does nothing
  }

  @Test
  void theWaitEndsAsCancelledWhenTheSignInTimePasses() throws Exception {
    Duration wait = Duration.ofMillis(600); // 5 minutes becomes 600 ms
    GoogleAuth auth = auth(browserThatNeverReturns(), wait);
    CompletableFuture<SignInResult> waiting = new CompletableFuture<>();
    long start = System.nanoTime();
    // On its own thread, so a time limit that does not end the wait fails the test instead of
    // hanging it.
    Thread signingIn =
        Thread.ofVirtual()
            .start(
                () -> {
                  try {
                    waiting.complete(auth.signIn());
                  } catch (Exception e) {
                    waiting.completeExceptionally(e);
                  }
                });

    SignInResult result;
    try {
      result = waiting.get(5, TimeUnit.SECONDS);
    } catch (TimeoutException e) {
      throw new AssertionError(
          "the sign-in was still waiting 5 s after it started: its time limit did not end it", e);
    } finally {
      // Ends a wait the limit left running, which also stops its loopback server.
      auth.cancelSignIn();
      signingIn.join(Duration.ofSeconds(5));
    }

    long elapsed = (System.nanoTime() - start) / 1_000_000;
    assertThat(result).isEqualTo(SignInResult.CANCELLED);
    // The browser never comes back, so only the limit ends the wait; the upper bound is room for
    // a slow runner.
    assertThat(elapsed).isBetween(wait.toMillis() - 20, 5_000L);
  }

  @Test
  void theLoopbackRefusesAWrongStateAnotherPathAWrongHostAndAnythingAfterTheGoodAnswer()
      throws Exception {
    LoopbackReceiver receiver = LoopbackReceiver.start("good-state");
    try {
      URI callback = receiver.redirectUri();
      String base = "http://127.0.0.1:" + callback.getPort();

      assertThat(get(URI.create(callback + "?state=bad-state&code=c")).statusCode()).isEqualTo(400);
      assertThat(get(URI.create(callback + "?code=c")).statusCode()).isEqualTo(400);
      assertThat(get(URI.create(base + "/other?state=good-state&code=c")).statusCode())
          .isEqualTo(404);
      assertThat(rawStatusLine(callback, "localhost:" + callback.getPort())).contains(" 400");
      assertThat(receiver.await(Duration.ofMillis(50))).isEmpty();

      HttpResponse<String> good = get(URI.create(callback + "?state=good-state&code=c1"));
      assertThat(good.uri().getPath()).isEqualTo("/done");
      assertThat(receiver.await(Duration.ofSeconds(5))).contains("c1");

      HttpResponse<String> second = get(URI.create(callback + "?state=good-state&code=c2"));
      assertThat(second.statusCode()).isEqualTo(400);
      assertThat(second.body()).doesNotContain("c2");
      assertThat(receiver.await(Duration.ofMillis(50))).contains("c1");
    } finally {
      receiver.stopNow();
    }
  }

  @Test
  void aGrantWithoutBothFullScopesIsMissingAccessAndSavesNothing() throws Exception {
    stubToken(
        200, tokens("https://www.googleapis.com/auth/drive.file " + GoogleAuth.PRESENTATIONS));

    SignInResult result = auth(consentingBrowser("&code=c")).signIn();

    assertThat(result).isEqualTo(SignInResult.MISSING_ACCESS);
    assertThat(secrets.refreshToken()).isEmpty();
    assertThat(GoogleAuth.grantsEveryScope(BOTH_SCOPES)).isTrue();
    assertThat(GoogleAuth.grantsEveryScope(GoogleAuth.DRIVE + " " + GoogleAuth.PRESENTATIONS))
        .isTrue();
    assertThat(
            GoogleAuth.grantsEveryScope(
                GoogleAuth.PRESENTATIONS + ".readonly " + GoogleAuth.DRIVE + ".readonly"))
        .isFalse();
    assertThat(GoogleAuth.grantsEveryScope(BOTH_SCOPES.toUpperCase())).isFalse();
    assertThat(GoogleAuth.grantsEveryScope(GoogleAuth.PRESENTATIONS + GoogleAuth.DRIVE)).isFalse();
    assertThat(GoogleAuth.grantsEveryScope(null)).isFalse();
  }

  @Test
  void aRejectedClientAtTheCodeExchangeIsKeyRejectedAndSavesNothing() {
    for (String error : List.of("invalid_client", "unauthorized_client", "deleted_client")) {
      stubToken(
          401,
          "{\"error\": \""
              + error
              + "\", \"error_description\": \"The OAuth client was deleted.\"}");

      // A 401's body does not reach the token library: the code is the status (overrides item 17).
      assertKind(
          () -> auth(consentingBrowser("&code=c")).signIn(),
          Kind.KeyRejected,
          "GOOGLE_TOKEN_EXCHANGE_401");
    }
    stubToken(400, "{\"error\": \"invalid_client\"}");
    assertKind(
        () -> auth(consentingBrowser("&code=c")).signIn(),
        Kind.KeyRejected,
        "GOOGLE_TOKEN_EXCHANGE_INVALID_CLIENT");
    assertThat(secrets.refreshToken()).isEmpty();
  }

  @Test
  void anInvalidGrantAtTheRefreshIsSignInExpired() {
    secrets.withRefreshToken(REFRESH);
    stubToken(
        400,
        "{\"error\": \"invalid_grant\", \"error_description\": \"Token has been expired or revoked.\"}");

    assertKind(
        () -> auth(browserThatNeverReturns()).accessToken(),
        Kind.SignInExpired,
        "GOOGLE_TOKEN_REFRESH_INVALID_GRANT");
  }

  @Test
  void aRejectedClientAtTheRefreshIsKeyRejectedAndNoSavedTokenIsSignInExpired() {
    secrets.withRefreshToken(REFRESH);
    // Google answers these with a 401, whose body the standard transport does not pass on, so
    // the code is the status (overrides item 17). A 400 with the same error is read by name.
    for (String error : List.of("invalid_client", "unauthorized_client", "deleted_client")) {
      stubToken(401, "{\"error\": \"" + error + "\"}");
      assertKind(
          () -> auth(browserThatNeverReturns()).accessToken(),
          Kind.KeyRejected,
          "GOOGLE_TOKEN_REFRESH_401");
    }
    stubToken(400, "{\"error\": \"unauthorized_client\"}");
    assertKind(
        () -> auth(browserThatNeverReturns()).accessToken(),
        Kind.KeyRejected,
        "GOOGLE_TOKEN_REFRESH_UNAUTHORIZED_CLIENT");
    stubToken(503, "{}");
    assertKind(
        () -> auth(browserThatNeverReturns()).accessToken(),
        Kind.ServerBusy,
        "GOOGLE_TOKEN_REFRESH_503");

    MemorySecretStore signedOut = new MemorySecretStore();
    GoogleAuth noToken =
        new GoogleAuth(
            new NetHttpTransport(),
            signedOut,
            redactor,
            browserThatNeverReturns(),
            google.endpoints(),
            clock,
            GoogleAuth.SIGN_IN_WAIT);
    assertKind(noToken::accessToken, Kind.SignInExpired, "GOOGLE_NOT_SIGNED_IN");
  }

  @Test
  void aRefreshedTokenIsRedactedAtOnceKeptUntilNearItsEndThenRefreshedAgain() throws Exception {
    secrets.withRefreshToken(REFRESH);
    stubToken(200, "{\"access_token\": \"" + ACCESS + "\", \"expires_in\": 3599}");
    GoogleAuth auth = auth(browserThatNeverReturns());

    AccessToken first = auth.accessToken();
    AccessToken cached = auth.accessToken();
    clock.advance(Duration.ofSeconds(3_599 - 30));
    auth.accessToken();

    assertThat(first.value()).isEqualTo(ACCESS);
    assertThat(cached).isSameAs(first);
    assertThat(first.expiresAt()).isEqualTo(MovableClock.START.plusSeconds(3_599));
    assertThat(redactor.redact("token " + ACCESS)).isEqualTo("token [removed]");
    assertThat(first.toString()).doesNotContain(ACCESS);
    google.wire.verify(
        2,
        postRequestedFor(urlPathEqualTo("/token"))
            .withRequestBody(containing("grant_type=refresh_token")));
  }

  @Test
  void signOutRemovesTheSavedTokenButLeavesASecretsFileWrittenByANewerApp() throws Exception {
    secrets.withRefreshToken(REFRESH);
    stubToken(200, "{\"access_token\": \"" + ACCESS + "\", \"expires_in\": 3599}");
    GoogleAuth auth = auth(browserThatNeverReturns());
    auth.accessToken();

    auth.signOut();

    assertThat(secrets.refreshToken()).isEmpty();
    assertKind(auth::accessToken, Kind.SignInExpired, "GOOGLE_NOT_SIGNED_IN");
    google.wire.verify(1, postRequestedFor(urlPathEqualTo("/token")));

    MemorySecretStore newer =
        new MemorySecretStore().withRefreshToken(REFRESH).writtenByANewerApp();
    new GoogleAuth(
            new NetHttpTransport(),
            newer,
            redactor,
            browserThatNeverReturns(),
            google.endpoints(),
            clock,
            GoogleAuth.SIGN_IN_WAIT)
        .signOut();
    assertThat(newer.refreshToken()).contains(REFRESH);
  }

  @Test
  void aRefreshThatFinishesAfterSignOutLeavesNoUsableToken() throws Exception {
    secrets.withRefreshToken(REFRESH);
    CountDownLatch refreshArrived = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    HttpServer tokenServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    tokenServer.createContext(
        "/token",
        exchange -> {
          exchange.getRequestBody().readAllBytes();
          refreshArrived.countDown();
          try {
            release.await(10, TimeUnit.SECONDS);
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
          byte[] body =
              ("{\"access_token\": \"" + ACCESS + "\", \"expires_in\": 3599}")
                  .getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().set("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, body.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
          }
        });
    tokenServer.start();
    try {
      GoogleEndpoints fake = google.endpoints();
      GoogleEndpoints endpoints =
          new GoogleEndpoints(
              fake.authorization(),
              URI.create("http://127.0.0.1:" + tokenServer.getAddress().getPort() + "/token"),
              fake.slidesRoot(),
              fake.driveRoot(),
              fake.connectivity());
      GoogleAuth auth =
          new GoogleAuth(
              new NetHttpTransport(),
              secrets,
              redactor,
              browserThatNeverReturns(),
              endpoints,
              clock,
              GoogleAuth.SIGN_IN_WAIT);
      CompletableFuture<AccessToken> refreshing = CompletableFuture.supplyAsync(() -> token(auth));
      assertThat(refreshArrived.await(5, TimeUnit.SECONDS)).isTrue();

      Thread signingOut = new Thread(auth::signOut, "test-sign-out");
      signingOut.start();
      waitUntilWaitingOrDone(signingOut);
      release.countDown();
      signingOut.join(5_000);
      refreshing.get(5, TimeUnit.SECONDS);

      assertThat(signingOut.isAlive()).isFalse();
      assertThat(secrets.refreshToken()).isEmpty();
      assertKind(auth::accessToken, Kind.SignInExpired, "GOOGLE_NOT_SIGNED_IN");
    } finally {
      release.countDown();
      tokenServer.stop(0);
    }
  }

  @Test
  void aRefusalSentByAnAsynchronousBrowserIsCancelledAndTheBrowserStillReachesTheDonePage()
      throws Exception {
    CompletableFuture<HttpResponse<String>> shown = new CompletableFuture<>();
    BrowserOpener asynchronous =
        address -> {
          opened.add(address);
          Map<String, String> query = query(address);
          URI back =
              URI.create(
                  query.get("redirect_uri")
                      + "?state="
                      + query.get("state")
                      + "&error=access_denied");
          Thread.ofPlatform()
              .start(
                  () -> {
                    try {
                      shown.complete(
                          browserClient.send(
                              HttpRequest.newBuilder(back).GET().build(),
                              HttpResponse.BodyHandlers.ofString()));
                    } catch (Exception e) {
                      shown.completeExceptionally(e);
                    }
                  });
        };

    SignInResult result = auth(asynchronous).signIn();

    assertThat(result).isEqualTo(SignInResult.CANCELLED);
    HttpResponse<String> done = shown.get(5, TimeUnit.SECONDS);
    assertThat(done.uri().getPath()).isEqualTo("/done");
    assertThat(done.statusCode()).isEqualTo(200);
    assertThat(done.headers().firstValue("Cache-Control")).contains("no-store");
    assertThat(secrets.refreshToken()).isEmpty();
    google.wire.verify(0, postRequestedFor(urlPathEqualTo("/token")));
  }

  private static AccessToken token(GoogleAuth auth) {
    try {
      return auth.accessToken();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  /** Waits until the thread is parked (on a lock) or has ended. */
  private static void waitUntilWaitingOrDone(Thread thread) throws InterruptedException {
    long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
    while (System.nanoTime() < end) {
      Thread.State state = thread.getState();
      if (state == Thread.State.TERMINATED
          || state == Thread.State.WAITING
          || state == Thread.State.TIMED_WAITING
          || state == Thread.State.BLOCKED) {
        return;
      }
      Thread.sleep(5);
    }
    throw new AssertionError("sign-out neither finished nor waited");
  }

  private HttpResponse<String> get(URI address) {
    try {
      return browserClient.send(
          HttpRequest.newBuilder(address).GET().build(), HttpResponse.BodyHandlers.ofString());
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  /** Sends a request with a Host header the JDK client would not let a test set. */
  private static String rawStatusLine(URI callback, String host) throws Exception {
    try (Socket socket = new Socket(callback.getHost(), callback.getPort())) {
      OutputStream out = socket.getOutputStream();
      out.write(
          ("GET /callback?state=good-state&code=c HTTP/1.1\r\nHost: "
                  + host
                  + "\r\nConnection: close\r\n\r\n")
              .getBytes(StandardCharsets.US_ASCII));
      out.flush();
      return new BufferedReader(
              new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))
          .readLine();
    }
  }

  private static Map<String, String> query(URI address) {
    return form(address.getRawQuery());
  }

  private static Map<String, String> form(String encoded) {
    Map<String, String> values = new HashMap<>();
    for (String pair : encoded.split("&")) {
      int equals = pair.indexOf('=');
      values.put(
          URLDecoder.decode(pair.substring(0, equals), StandardCharsets.UTF_8),
          URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8));
    }
    return values;
  }

  /** A clock the test moves on. */
  private static final class MovableClock extends Clock {
    static final Instant START = Instant.parse("2026-12-06T10:00:00Z");
    private final AtomicReference<Instant> now = new AtomicReference<>(START);

    void advance(Duration duration) {
      now.updateAndGet(i -> i.plus(duration));
    }

    @Override
    public Instant instant() {
      return now.get();
    }

    @Override
    public java.time.ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }
  }
}
