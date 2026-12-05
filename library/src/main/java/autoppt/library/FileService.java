package autoppt.library;

import autoppt.core.config.SafeParsing;
import autoppt.core.http.ReplyTooLargeException;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The requests to the shared library's file service and the error mapping of contract C11. Codes
 * hold the call name and the status only, never a reply body; the token is sent only in the {@code
 * Authorization} header and never logged.
 */
final class FileService {

  private static final Logger LOG = LoggerFactory.getLogger(FileService.class);

  /** What a 404 means for a call (contract C11). */
  enum Missing {
    /** On the private repository listing, the archive and the token check. */
    KEY_REJECTED,
    /** For one file read while the listing works. */
    NOT_FOUND
  }

  private final HttpClient client;
  private final Clock clock;

  FileService(Duration connectTimeout, Clock clock) {
    this.clock = clock;
    this.client =
        HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(connectTimeout)
            .build();
  }

  /** A request to the file service's API with the token. */
  static HttpRequest.Builder apiRequest(URI address, String token, Duration timeout) {
    return HttpRequest.newBuilder(address)
        .timeout(timeout)
        .header("Authorization", "Bearer " + token)
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")
        .header("User-Agent", "AutoPPT")
        .GET();
  }

  /**
   * Sends one request; network failures, the size limit and a cancel become failure kinds: a reply
   * over the limit is {@code Malformed} ({@code _TOO_LARGE}), the request's time-out is {@code
   * TimedOut} ({@code _TIMED_OUT}), a cancel by the whole-call deadline is {@code TimedOut} ({@code
   * _CANCELLED}), another {@link IOException} is {@code ConnectionLost} ({@code _NETWORK}), and
   * anything else is {@code Unexpected}.
   */
  HttpResponse<byte[]> send(
      HttpRequest request, HttpResponse.BodyHandler<byte[]> handler, String code)
      throws PortFailure {
    CompletableFuture<HttpResponse<byte[]>> future = client.sendAsync(request, handler);
    try {
      return future.get();
    } catch (InterruptedException e) {
      // The deadline cancelled the call: cancelling the future aborts the exchange.
      future.cancel(true);
      Thread.currentThread().interrupt();
      throw new PortFailure(Kind.TimedOut, code + "_CANCELLED");
    } catch (ExecutionException e) {
      throw networkFailure(code, e.getCause());
    }
  }

  private static PortFailure networkFailure(String code, Throwable cause) {
    for (Throwable t = cause; t != null; t = t.getCause()) {
      if (t instanceof ReplyTooLargeException) {
        return new PortFailure(Kind.Malformed, code + "_TOO_LARGE", t);
      }
      if (t instanceof HttpTimeoutException) {
        return new PortFailure(Kind.TimedOut, code + "_TIMED_OUT", t);
      }
    }
    if (cause instanceof IOException) {
      return new PortFailure(Kind.ConnectionLost, code + "_NETWORK", cause);
    }
    return new PortFailure(Kind.Unexpected, code + "_UNEXPECTED", cause);
  }

  /** The reply's JSON when it is a 200, otherwise its failure. */
  JsonNode json(String code, HttpResponse<byte[]> response, Missing missing) throws PortFailure {
    requireOk(code, response, missing);
    try {
      JsonNode root = SafeParsing.json().readTree(response.body());
      if (root == null || !root.isObject()) {
        throw new PortFailure(Kind.Malformed, code + "_MALFORMED");
      }
      return root;
    } catch (IOException e) {
      if (e instanceof JacksonException) {
        throw new PortFailure(Kind.Malformed, code + "_MALFORMED", e);
      }
      throw new PortFailure(Kind.Unexpected, code + "_UNEXPECTED", e);
    }
  }

  /** Throws the reply's failure unless it is a 200. */
  void requireOk(String code, HttpResponse<byte[]> response, Missing missing) throws PortFailure {
    if (response.statusCode() != 200) {
      throw failure(code, response, missing);
    }
  }

  /**
   * The failure kind of a reply that is not a success (contract C11); the code is {@code
   * <call>_<status>} plus the suffix named here:
   *
   * <ul>
   *   <li>401 is {@code KeyRejected};
   *   <li>403 is {@code RateLimited} ({@code _RATE}) when {@code x-ratelimit-remaining} is 0, a
   *       {@code Retry-After} is present or the body says "rate limit"; any other 403 is {@code
   *       KeyRejected};
   *   <li>429 is {@code RateLimited};
   *   <li>404 is {@code KeyRejected} for {@link Missing#KEY_REJECTED} calls (the private listing,
   *       the archive and the token check) and {@code NotFound} for {@link Missing#NOT_FOUND};
   *   <li>5xx is {@code ServerBusy};
   *   <li>anything else is {@code Unexpected}.
   * </ul>
   *
   * A {@code RateLimited} carries the wait until {@code x-ratelimit-reset}, or else the {@code
   * Retry-After} seconds, as its hint.
   */
  PortFailure failure(String code, HttpResponse<byte[]> response, Missing missing) {
    int status = response.statusCode();
    String prefix = code + "_" + status;
    response
        .headers()
        .firstValue("x-ratelimit-remaining")
        .ifPresent(
            remaining -> LOG.info("library call={} ratelimit-remaining={}", code, remaining));
    if (status == 401) {
      return new PortFailure(Kind.KeyRejected, prefix);
    }
    if (status == 403) {
      return isRateLimited(response)
          ? rateLimited(prefix + "_RATE", response)
          : keyRejected(prefix);
    }
    if (status == 429) {
      return rateLimited(prefix, response);
    }
    if (status == 404) {
      return missing == Missing.KEY_REJECTED
          ? new PortFailure(Kind.KeyRejected, prefix)
          : new PortFailure(Kind.NotFound, prefix);
    }
    if (status >= 500) {
      return new PortFailure(Kind.ServerBusy, prefix);
    }
    return new PortFailure(Kind.Unexpected, prefix);
  }

  private static PortFailure keyRejected(String code) {
    return new PortFailure(Kind.KeyRejected, code);
  }

  /** A 403 is a rate limit when the headers or the message say so; otherwise access is refused. */
  private static boolean isRateLimited(HttpResponse<byte[]> response) {
    boolean noneLeft =
        response.headers().firstValue("x-ratelimit-remaining").map("0"::equals).orElse(false);
    boolean retryAfter = response.headers().firstValue("Retry-After").isPresent();
    String body = new String(response.body(), StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
    return noneLeft || retryAfter || body.contains("rate limit");
  }

  private PortFailure rateLimited(String code, HttpResponse<byte[]> response) {
    Optional<Duration> hint = resetHint(response).or(() -> retryAfter(response));
    return hint.map(h -> PortFailure.rateLimited(h, code))
        .orElseGet(() -> new PortFailure(Kind.RateLimited, code));
  }

  /** The wait until {@code x-ratelimit-reset}, a time in seconds since 1970 (contract C11). */
  private Optional<Duration> resetHint(HttpResponse<byte[]> response) {
    return response
        .headers()
        .firstValue("x-ratelimit-reset")
        .flatMap(FileService::seconds)
        .map(
            reset -> {
              Duration wait = Duration.between(clock.instant(), Instant.ofEpochSecond(reset));
              return wait.isNegative() ? Duration.ZERO : wait;
            });
  }

  private static Optional<Duration> retryAfter(HttpResponse<byte[]> response) {
    return response
        .headers()
        .firstValue("Retry-After")
        .flatMap(FileService::seconds)
        .map(Duration::ofSeconds);
  }

  private static Optional<Long> seconds(String value) {
    try {
      long seconds = Long.parseLong(value.trim());
      return seconds >= 0 ? Optional.of(seconds) : Optional.empty();
    } catch (NumberFormatException notSeconds) {
      return Optional.empty();
    }
  }
}
