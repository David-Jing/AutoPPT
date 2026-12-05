package autoppt.google;

import autoppt.core.http.ReplyTooLargeException;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import com.google.api.client.googleapis.json.GoogleJsonError;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpResponseException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipException;

/**
 * Turns what a Google call threw into one failure kind (contracts C2 and C11, by response reason,
 * not by status alone). The codes hold the call name and the status only, never a reply body.
 */
final class GoogleFailures {

  /** The 403 reasons for a token without the needed scope, matched exactly (review S-02). */
  static final Set<String> INSUFFICIENT_SCOPE =
      Set.of("ACCESS_TOKEN_SCOPE_INSUFFICIENT", "insufficientPermissions");

  private static final Set<String> RATE_LIMIT_REASONS =
      Set.of("rateLimitExceeded", "userRateLimitExceeded");

  /** Suffix of the code for a 400 that says an object id is not unique (contract C11). */
  static final String ID_NOT_UNIQUE = "_400_ID_NOT_UNIQUE";

  private GoogleFailures() {}

  /**
   * Maps a failed call's {@link IOException}, first match wins:
   *
   * <ul>
   *   <li>a {@link PortFailureCarrier} gives back the failure it carries (for example a {@code
   *       KeyRejected} from the token refresh);
   *   <li>a reply over the 10 MB limit is {@code Malformed}, code {@code <call>_TOO_LARGE};
   *   <li>a corrupt or cut-off gzip body is {@code Malformed}, code {@code <call>_MALFORMED};
   *   <li>an HTTP error reply goes to {@link #fromResponse};
   *   <li>a time-out or an interrupted read is {@code TimedOut}, code {@code <call>_TIMED_OUT};
   *   <li>a JSON parse error is {@code Malformed}, code {@code <call>_MALFORMED};
   *   <li>anything else is {@code ConnectionLost}, code {@code <call>_NETWORK}.
   * </ul>
   */
  static PortFailure from(String call, IOException e) {
    if (e instanceof PortFailureCarrier carrier) {
      return carrier.failure();
    }
    if (e instanceof ReplyTooLargeException) {
      return new PortFailure(Kind.Malformed, call + "_TOO_LARGE", e);
    }
    if (e instanceof ZipException) {
      // A corrupt or cut-off gzip body (JdkLowLevelRequest); a closed connection stays a network
      // failure, so EOFException in general is not mapped here (review R6-04).
      return new PortFailure(Kind.Malformed, call + "_MALFORMED", e);
    }
    if (e instanceof HttpResponseException response) {
      return fromResponse(call, response);
    }
    if (e instanceof HttpTimeoutException || e instanceof InterruptedIOException) {
      return new PortFailure(Kind.TimedOut, call + "_TIMED_OUT", e);
    }
    if (isParseError(e)) {
      return new PortFailure(Kind.Malformed, call + "_MALFORMED", e);
    }
    return new PortFailure(Kind.ConnectionLost, call + "_NETWORK", e);
  }

  /**
   * Maps an HTTP error reply by status and reason; the code is {@code <call>_<status>} plus the
   * suffix named here:
   *
   * <ul>
   *   <li>401 is {@code SignInExpired};
   *   <li>403 with reason {@code ACCESS_TOKEN_SCOPE_INSUFFICIENT} or {@code
   *       insufficientPermissions} is {@code SignInExpired} ({@code _SCOPE}); with {@code
   *       storageQuotaExceeded} it is {@code DriveFull} ({@code _STORAGE}); with {@code
   *       rateLimitExceeded} or {@code userRateLimitExceeded} it is {@code RateLimited} ({@code
   *       _RATE}); any other 403, Drive's {@code insufficientFilePermissions} included, is {@code
   *       AccessDenied};
   *   <li>404 is {@code NotFound};
   *   <li>429 is {@code RateLimited}, with a {@code Retry-After} in seconds as the wait hint;
   *   <li>5xx is {@code ServerBusy};
   *   <li>a 400 saying an object id is not unique is {@code Unexpected} with code {@code
   *       <call>_400_ID_NOT_UNIQUE}. {@code SlideWriter} checks {@link #saysIdNotUnique} on the raw
   *       reply before this mapping: on a retried row write it accepts the row only when every
   *       derived slide id is present. So this failure means that recovery did not apply;
   *   <li>anything else is {@code Unexpected}.
   * </ul>
   */
  static PortFailure fromResponse(String call, HttpResponseException e) {
    int status = e.getStatusCode();
    Set<String> reasons = reasons(e);
    String code = call + "_" + status;
    if (status == 401) {
      return new PortFailure(Kind.SignInExpired, code, e);
    }
    if (status == 403) {
      if (reasons.stream().anyMatch(INSUFFICIENT_SCOPE::contains)) {
        return new PortFailure(Kind.SignInExpired, code + "_SCOPE", e);
      }
      if (reasons.contains("storageQuotaExceeded")) {
        return new PortFailure(Kind.DriveFull, code + "_STORAGE", e);
      }
      if (reasons.stream().anyMatch(RATE_LIMIT_REASONS::contains)) {
        return rateLimited(code + "_RATE", e);
      }
      return new PortFailure(Kind.AccessDenied, code, e);
    }
    if (status == 404) {
      return new PortFailure(Kind.NotFound, code, e);
    }
    if (status == 429) {
      return rateLimited(code, e);
    }
    if (status >= 500) {
      return new PortFailure(Kind.ServerBusy, code, e);
    }
    if (status == 400 && saysIdNotUnique(e)) {
      return new PortFailure(Kind.Unexpected, call + ID_NOT_UNIQUE, e);
    }
    return new PortFailure(Kind.Unexpected, code, e);
  }

  /** True for a 400 whose message says an object id is already used (contract C11). */
  static boolean saysIdNotUnique(HttpResponseException e) {
    if (e.getStatusCode() != 400) {
      return false;
    }
    String message = messageOf(e).toLowerCase(Locale.ROOT);
    return message.contains("unique") || message.contains("already exists");
  }

  private static String messageOf(HttpResponseException e) {
    if (e instanceof GoogleJsonResponseException json && json.getDetails() != null) {
      String message = json.getDetails().getMessage();
      return message == null ? "" : message;
    }
    return e.getContent() == null ? "" : e.getContent();
  }

  private static PortFailure rateLimited(String code, HttpResponseException e) {
    Optional<Duration> hint = retryAfter(e);
    return hint.map(h -> PortFailure.rateLimited(h, code))
        .orElseGet(() -> new PortFailure(Kind.RateLimited, code, e));
  }

  private static Optional<Duration> retryAfter(HttpResponseException e) {
    String value = e.getHeaders() == null ? null : e.getHeaders().getRetryAfter();
    if (value == null) {
      return Optional.empty();
    }
    try {
      long seconds = Long.parseLong(value.trim());
      return seconds >= 0 ? Optional.of(Duration.ofSeconds(seconds)) : Optional.empty();
    } catch (NumberFormatException notSeconds) {
      return Optional.empty();
    }
  }

  /** Every reason in the error reply: {@code errors[].reason} and {@code details[].reason}. */
  static Set<String> reasons(HttpResponseException e) {
    Set<String> reasons = new HashSet<>();
    if (e instanceof GoogleJsonResponseException json && json.getDetails() != null) {
      GoogleJsonError details = json.getDetails();
      if (details.getErrors() != null) {
        details.getErrors().stream()
            .map(GoogleJsonError.ErrorInfo::getReason)
            .filter(r -> r != null)
            .forEach(reasons::add);
      }
      if (details.getDetails() != null) {
        details.getDetails().stream()
            .map(GoogleJsonError.Details::getReason)
            .filter(r -> r != null)
            .forEach(reasons::add);
      }
    }
    return reasons;
  }

  private static boolean isParseError(IOException e) {
    String name = e.getClass().getName();
    return name.startsWith("com.google.gson.") || name.contains("Json");
  }
}
