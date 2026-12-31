package autoppt.google;

import autoppt.core.ports.ConnectivityProbe;
import autoppt.core.startup.StartupTimeLimit;
import jakarta.inject.Inject;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * The internet check (contract C1, functional-spec R5): one HTTPS request to a Google endpoint that
 * answers 204 with no body, within the start-up short limit. Anything else is "not connected": no
 * answer, a timeout, a blocked network, and a captive portal, which answers the request itself with
 * a page or a redirect. Redirects are not followed. It never throws. {@link
 * StartupTimeLimit#SHORT_CALL} is the connect timeout, the request timeout and a whole-call limit
 * ({@code sendAsync(...).get(limit)}), so the answer always comes within it (FR1.2; Changed
 * 2026-12-06, simplification; Changed 2026-12-31, u7-packaging code-generation, Step 1: the limit
 * is the one shared with the update check).
 */
public final class HttpsConnectivityProbe implements ConnectivityProbe {

  /** The probe's connect, request and whole-call limit (FR1.2, NFR2.1). */
  private static final Duration LIMIT = StartupTimeLimit.SHORT_CALL;

  private static final Logger LOG = LoggerFactory.getLogger(HttpsConnectivityProbe.class);

  private final GoogleEndpoints endpoints;
  private final HttpClient client;

  @Inject
  public HttpsConnectivityProbe(GoogleEndpoints endpoints) {
    this.endpoints = endpoints;
    this.client =
        HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(LIMIT)
            .build();
  }

  /**
   * Each request's line is DEBUG, so the connection monitor's check every 5 s does not fill the
   * log; the callers log the results that matter. A request slower than this is logged at INFO.
   * This is only a log threshold: it never limits or waits for anything.
   */
  static final long SLOW_LOG_MILLIS = 1_000;

  @Override
  public boolean isConnected() {
    long start = System.nanoTime();
    HttpRequest request = HttpRequest.newBuilder(endpoints.connectivity()).timeout(LIMIT).build();
    CompletableFuture<HttpResponse<Void>> future =
        client.sendAsync(request, HttpResponse.BodyHandlers.discarding());
    try {
      int status;
      try {
        status = future.get(LIMIT.toMillis(), TimeUnit.MILLISECONDS).statusCode();
      } catch (ExecutionException e) {
        throw e.getCause() instanceof IOException io ? io : new IOException(e.getCause());
      } catch (TimeoutException e) {
        future.cancel(true);
        throw new HttpTimeoutException("probe limit");
      }
      boolean connected = status == 204;
      long ms = (System.nanoTime() - start) / 1_000_000;
      LOG.atLevel(probeLogLevel(ms))
          .log("probe connected={} status={} ms={}", connected, status, ms);
      return connected;
    } catch (IOException | RuntimeException e) {
      String kind = e instanceof IOException ? "ConnectionLost" : "Unexpected";
      long ms = (System.nanoTime() - start) / 1_000_000;
      LOG.atLevel(probeLogLevel(ms))
          .log("probe connected=false kind={} code=PROBE_NETWORK ms={}", kind, ms);
      return false;
    } catch (InterruptedException e) {
      future.cancel(true);
      Thread.currentThread().interrupt();
      LOG.atLevel(probeLogLevel((System.nanoTime() - start) / 1_000_000))
          .log("probe connected=false kind=TimedOut code=PROBE_CANCELLED");
      return false;
    }
  }

  /** DEBUG, or INFO when the request took over {@link #SLOW_LOG_MILLIS}. */
  static Level probeLogLevel(long elapsedMillis) {
    return elapsedMillis > SLOW_LOG_MILLIS ? Level.INFO : Level.DEBUG;
  }
}
