package autoppt.google;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The sign-in's own loopback server: the JDK's {@code HttpServer} on {@code 127.0.0.1}, a random
 * free port, one thread, and the paths {@code /callback} and {@code /done}.
 *
 * <ul>
 *   <li>A request whose {@code Host} is not {@code 127.0.0.1:<port>}, another path, a missing or
 *       wrong {@code state}, or any request after the good one gets a plain refusal page and does
 *       not end the wait. The {@code state} is compared in constant time.
 *   <li>The good {@code /callback} gets a 303 to {@code /done}, so the address bar keeps no code. A
 *       callback with {@code error} (for example {@code access_denied}) also gets the 303 and then
 *       ends the wait with no code, marked {@link #refused()}, which the sign-in reports as {@code
 *       CANCELLED} after serving {@code /done}.
 *   <li>{@code /done} is refused (404) until a valid callback was answered, and is counted for
 *       {@link #stopAfterDone()} only after that.
 *   <li>{@code /done} says the window can be closed, with {@code no-store}, {@code no-referrer} and
 *       a {@code default-src 'none'} policy, and echoes no query text.
 * </ul>
 *
 * <p>Not the OAuth library's Jetty receiver: only a server of our own can enforce these rules (the
 * constant-time state check, the Host check, one answer only, the 303 to {@code /done}), and it
 * needs no Jetty.
 */
final class LoopbackReceiver {

  static final String DONE_PAGE =
      "<!doctype html><html><head><meta charset=\"utf-8\"><title>AutoPPT</title></head>"
          + "<body><p>You can close this window and return to AutoPPT.</p></body></html>";
  static final String REFUSED_PAGE =
      "<!doctype html><html><head><meta charset=\"utf-8\"><title>AutoPPT</title></head>"
          + "<body><p>This page can't be used. Return to AutoPPT.</p></body></html>";

  private static final Duration DONE_GRACE = Duration.ofSeconds(1);

  private final HttpServer server;
  private final ExecutorService executor;
  private final byte[] expectedState;
  private final CompletableFuture<Optional<String>> answer = new CompletableFuture<>();
  private final CountDownLatch doneServed = new CountDownLatch(1);
  private final AtomicBoolean stopped = new AtomicBoolean();
  private final String host;
  private volatile boolean refused;

  /**
   * Set only once a valid callback (a code or an error with the right state) has been answered, so
   * a {@code /done} request that comes earlier is refused and cannot use up the grace that {@link
   * #stopAfterDone()} gives the real browser.
   */
  private volatile boolean callbackAccepted;

  private LoopbackReceiver(HttpServer server, ExecutorService executor, String expectedState) {
    this.server = server;
    this.executor = executor;
    this.expectedState = expectedState.getBytes(StandardCharsets.US_ASCII);
    this.host = "127.0.0.1:" + server.getAddress().getPort();
    server.createContext("/callback", this::callback);
    server.createContext("/done", this::done);
    server.createContext("/", exchange -> respond(exchange, 404, REFUSED_PAGE));
  }

  /** Binds 127.0.0.1 on a free port and starts serving. */
  static LoopbackReceiver start(String expectedState) throws IOException {
    HttpServer server =
        HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
    ExecutorService executor =
        Executors.newSingleThreadExecutor(
            runnable -> {
              Thread thread = new Thread(runnable, "autoppt-sign-in");
              thread.setDaemon(true);
              return thread;
            });
    server.setExecutor(executor);
    LoopbackReceiver receiver = new LoopbackReceiver(server, executor, expectedState);
    server.start();
    return receiver;
  }

  URI redirectUri() {
    return URI.create("http://" + host + "/callback");
  }

  /** The address the server is bound to, so a test can check it is the loopback. */
  InetSocketAddress boundAddress() {
    return server.getAddress();
  }

  /**
   * Waits for the good callback. Empty when the user refused, when {@link #cancel()} ran, when the
   * waiting thread is interrupted, or when the limit passed.
   */
  Optional<String> await(Duration limit) {
    try {
      return answer.get(limit.toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException | CancellationException | ExecutionException e) {
      return Optional.empty();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return Optional.empty();
    }
  }

  /** Ends the wait with no code and stops the server at once. */
  void cancel() {
    answer.complete(Optional.empty());
    stopNow();
  }

  /** Stops after the {@code /done} page was served, waiting at most the 1 s grace for it. */
  void stopAfterDone() {
    try {
      doneServed.await(DONE_GRACE.toMillis(), TimeUnit.MILLISECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    stopNow();
  }

  /** Stops the server; later calls do nothing. */
  void stopNow() {
    if (stopped.compareAndSet(false, true)) {
      server.stop(0);
      executor.shutdownNow();
    }
  }

  boolean isStopped() {
    return stopped.get();
  }

  /**
   * True when the wait ended because the browser came back with an {@code error} (the user
   * refused), as opposed to {@link #cancel()} or the time limit. The browser was then sent on to
   * {@code /done}, so the caller stops with {@link #stopAfterDone()}.
   */
  boolean refused() {
    return refused;
  }

  private void callback(HttpExchange exchange) throws IOException {
    if (!hostIsLoopback(exchange) || !"/callback".equals(exchange.getRequestURI().getPath())) {
      respond(exchange, 400, REFUSED_PAGE);
      return;
    }
    Map<String, String> query = query(exchange.getRequestURI().getRawQuery());
    String state = query.get("state");
    if (answer.isDone()
        || state == null
        || !MessageDigest.isEqual(expectedState, state.getBytes(StandardCharsets.US_ASCII))) {
      respond(exchange, 400, REFUSED_PAGE);
      return;
    }
    String code = query.get("code");
    if (query.containsKey("error")) {
      // The 303 goes out before the wait ends, so the sign-in still serves /done.
      callbackAccepted = true;
      try {
        redirectToDone(exchange);
      } finally {
        refused = true;
        answer.complete(Optional.empty());
      }
      return;
    }
    if (code == null || code.isBlank()) {
      respond(exchange, 400, REFUSED_PAGE);
      return;
    }
    callbackAccepted = true;
    answer.complete(Optional.of(code));
    redirectToDone(exchange);
  }

  private static void redirectToDone(HttpExchange exchange) throws IOException {
    exchange.getResponseHeaders().set("Location", "/done");
    securityHeaders(exchange);
    exchange.sendResponseHeaders(303, -1);
    exchange.close();
  }

  private void done(HttpExchange exchange) throws IOException {
    if (!hostIsLoopback(exchange) || !"/done".equals(exchange.getRequestURI().getPath())) {
      respond(exchange, 400, REFUSED_PAGE);
      return;
    }
    if (!callbackAccepted) {
      // Before the callback: not the browser's redirect, so it neither gets the page nor counts.
      respond(exchange, 404, REFUSED_PAGE);
      return;
    }
    respond(exchange, 200, DONE_PAGE);
    doneServed.countDown();
  }

  private boolean hostIsLoopback(HttpExchange exchange) {
    return host.equals(exchange.getRequestHeaders().getFirst("Host"));
  }

  private static void respond(HttpExchange exchange, int status, String page) throws IOException {
    byte[] body = page.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
    securityHeaders(exchange);
    exchange.sendResponseHeaders(status, body.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(body);
    }
  }

  private static void securityHeaders(HttpExchange exchange) {
    exchange.getResponseHeaders().set("Cache-Control", "no-store");
    exchange.getResponseHeaders().set("Referrer-Policy", "no-referrer");
    exchange.getResponseHeaders().set("Content-Security-Policy", "default-src 'none'");
  }

  private static Map<String, String> query(String raw) {
    Map<String, String> values = new HashMap<>();
    if (raw == null || raw.isEmpty()) {
      return values;
    }
    for (String pair : raw.split("&")) {
      int equals = pair.indexOf('=');
      String name = equals < 0 ? pair : pair.substring(0, equals);
      String value = equals < 0 ? "" : pair.substring(equals + 1);
      values.putIfAbsent(
          URLDecoder.decode(name, StandardCharsets.UTF_8),
          URLDecoder.decode(value, StandardCharsets.UTF_8));
    }
    return values;
  }
}
