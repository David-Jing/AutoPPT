package autoppt.google;

import autoppt.core.model.AccessToken;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.PortFailure;
import com.google.api.client.http.HttpRequestInitializer;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.drive.Drive;
import com.google.api.services.slides.v1.Slides;
import jakarta.inject.Inject;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Slides and Drive clients on the Google library's standard transport ({@code NetHttpTransport}
 * in production), and the one way every Google call runs: what it threw turned into a failure kind
 * ({@link GoogleFailures}), and logged by call name, kind and duration only.
 *
 * <p>Each request gets a valid access token from {@link GoogleAuthPort}; a failure of that refresh
 * (for example {@code KeyRejected}) ends the call with that kind before anything is sent. Every
 * request has the ordinary timeouts below; there is no whole-call deadline. The library's own
 * retries and redirects are off: the run decides what to retry.
 *
 * <p>{@code NetHttpTransport} has no {@code PATCH}, so Drive {@code files.update} goes as {@code
 * POST} with {@code X-HTTP-Method-Override: PATCH}, which Google accepts. Fakes must match that.
 */
public final class GoogleClients {

  /** A call that may throw what the Google client library throws. */
  @FunctionalInterface
  interface GoogleCall<T> {
    T call() throws IOException, PortFailure;
  }

  static final JsonFactory JSON = GsonFactory.getDefaultInstance();

  /** Connect timeout of every Google request. */
  static final int CONNECT_TIMEOUT_MILLIS = 10_000;

  /** Read timeout of every Google request. */
  static final int READ_TIMEOUT_MILLIS = 30_000;

  private static final String APPLICATION = "AutoPPT";
  private static final Logger LOG = LoggerFactory.getLogger(GoogleClients.class);

  private final Slides slides;
  private final Drive drive;

  /** The Google library's standard transport, shared by every Google call (it is thread-safe). */
  static final HttpTransport STANDARD = new NetHttpTransport();

  @Inject
  public GoogleClients(GoogleAuthPort auth, GoogleEndpoints endpoints) {
    this(STANDARD, auth, endpoints);
  }

  /** For tests: the clients on another transport. */
  GoogleClients(HttpTransport transport, GoogleAuthPort auth, GoogleEndpoints endpoints) {
    HttpRequestInitializer initializer = initializer(auth);
    this.slides =
        new Slides.Builder(transport, JSON, initializer)
            .setRootUrl(endpoints.slidesRoot().toString())
            .setApplicationName(APPLICATION)
            .build();
    this.drive =
        new Drive.Builder(transport, JSON, initializer)
            .setRootUrl(endpoints.driveRoot().toString())
            .setApplicationName(APPLICATION)
            .build();
  }

  Slides slides() {
    return slides;
  }

  Drive drive() {
    return drive;
  }

  /** Runs one Google call and logs its name, result kind and duration. */
  <T> T run(String call, GoogleCall<T> body) throws PortFailure {
    long start = System.nanoTime();
    try {
      T result;
      try {
        result = body.call();
      } catch (IOException e) {
        throw GoogleFailures.from(call, e);
      }
      LOG.info("google call={} ms={}", call, millisSince(start));
      return result;
    } catch (PortFailure failure) {
      LOG.warn(
          "google call={} kind={} code={} ms={}",
          call,
          failure.kind(),
          failure.code(),
          millisSince(start));
      throw failure;
    }
  }

  private static long millisSince(long start) {
    return (System.nanoTime() - start) / 1_000_000;
  }

  /** The library's own retries and redirects off, and the ordinary timeouts on every request. */
  static void plainRequest(com.google.api.client.http.HttpRequest request) {
    request.setFollowRedirects(false);
    request.setNumberOfRetries(0);
    request.setIOExceptionHandler(null);
    request.setUnsuccessfulResponseHandler(null);
    request.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
    request.setReadTimeout(READ_TIMEOUT_MILLIS);
  }

  private static HttpRequestInitializer initializer(GoogleAuthPort auth) {
    return request -> {
      AccessToken token;
      try {
        token = auth.accessToken();
      } catch (PortFailure failure) {
        throw new PortFailureCarrier(failure);
      }
      request.getHeaders().setAuthorization("Bearer " + token.value());
      plainRequest(request);
    };
  }
}
