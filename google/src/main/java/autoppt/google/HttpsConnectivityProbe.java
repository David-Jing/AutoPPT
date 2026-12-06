package autoppt.google;

import autoppt.core.http.LimitedBodyHandler;
import autoppt.core.ports.ConnectivityProbe;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.time.CallDeadline;
import autoppt.core.time.TimeLimits;
import jakarta.inject.Inject;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * The internet check (contract C1, functional-spec R5): one HTTPS request to a Google endpoint that
 * answers 204 with no body, within 5 s. Anything else is "not connected": no answer, a timeout, a
 * blocked network, and a captive portal, which answers the request itself with a page or a
 * redirect. Redirects are not followed. It never throws.
 */
public final class HttpsConnectivityProbe implements ConnectivityProbe {

  private static final Logger LOG = LoggerFactory.getLogger(HttpsConnectivityProbe.class);

  private final GoogleEndpoints endpoints;
  private final TimeLimits limits;
  private final HttpClient client;

  @Inject
  public HttpsConnectivityProbe(GoogleEndpoints endpoints, TimeLimits limits) {
    this.endpoints = endpoints;
    this.limits = limits;
    this.client =
        HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(limits.quickCheck())
            .build();
  }

  /**
   * Each request's line is DEBUG, so the connection monitor's check every 5 s does not fill the
   * log; the callers log the results that matter. A request slower than this is logged at INFO.
   * This is only a log threshold: it never limits or waits for anything (the limit is {@link
   * TimeLimits#quickCheck()}).
   */
  static final long SLOW_LOG_MILLIS = 1_000;

  @Override
  public boolean isConnected() {
    long start = System.nanoTime();
    try {
      int status = CallDeadline.run(limits.quickCheck(), "PROBE", this::status);
      boolean connected = status == 204;
      long ms = (System.nanoTime() - start) / 1_000_000;
      LOG.atLevel(probeLogLevel(ms))
          .log("probe connected={} status={} ms={}", connected, status, ms);
      return connected;
    } catch (PortFailure failure) {
      long ms = (System.nanoTime() - start) / 1_000_000;
      LOG.atLevel(probeLogLevel(ms))
          .log("probe connected=false kind={} code={} ms={}", failure.kind(), failure.code(), ms);
      return false;
    }
  }

  /** DEBUG, or INFO when the request took over {@link #SLOW_LOG_MILLIS}. */
  static Level probeLogLevel(long elapsedMillis) {
    return elapsedMillis > SLOW_LOG_MILLIS ? Level.INFO : Level.DEBUG;
  }

  private int status() throws PortFailure {
    HttpRequest request =
        HttpRequest.newBuilder(endpoints.connectivity()).timeout(limits.quickCheck()).GET().build();
    CompletableFuture<HttpResponse<byte[]>> future =
        client.sendAsync(request, new LimitedBodyHandler(JdkHttpTransport.REPLY_LIMIT_BYTES));
    try {
      return future.get().statusCode();
    } catch (InterruptedException e) {
      future.cancel(true);
      Thread.currentThread().interrupt();
      throw new PortFailure(Kind.TimedOut, "PROBE_CANCELLED");
    } catch (ExecutionException e) {
      Throwable cause = e.getCause();
      Kind kind = cause instanceof IOException ? Kind.ConnectionLost : Kind.Unexpected;
      throw new PortFailure(kind, "PROBE_NETWORK", cause);
    }
  }
}
