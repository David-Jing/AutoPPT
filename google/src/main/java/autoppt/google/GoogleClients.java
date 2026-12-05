package autoppt.google;

import autoppt.core.model.AccessToken;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.time.CallDeadline;
import autoppt.core.time.TimeLimits;
import com.google.api.client.http.HttpRequestInitializer;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.drive.Drive;
import com.google.api.services.slides.v1.Slides;
import jakarta.inject.Inject;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Slides and Drive clients on {@link JdkHttpTransport}, and the one way every Google call runs:
 * inside the whole-call deadline ({@link CallDeadline}, 30 s), with what it threw turned into a
 * failure kind ({@link GoogleFailures}), and logged by call name, kind and duration only.
 *
 * <p>Each request gets a valid access token from {@link GoogleAuthPort}; a failure of that refresh
 * (for example {@code KeyRejected}) ends the call with that kind before anything is sent. The
 * library's own retries and redirects are off: the run decides what to retry (contract C2).
 */
public final class GoogleClients {

  /** A call that may throw what the Google client library throws. */
  @FunctionalInterface
  interface GoogleCall<T> {
    T call() throws IOException, PortFailure;
  }

  static final JsonFactory JSON = GsonFactory.getDefaultInstance();
  private static final String APPLICATION = "AutoPPT";
  private static final Logger LOG = LoggerFactory.getLogger(GoogleClients.class);

  private final TimeLimits limits;
  private final Slides slides;
  private final Drive drive;

  @Inject
  public GoogleClients(
      JdkHttpTransport transport,
      GoogleAuthPort auth,
      GoogleEndpoints endpoints,
      TimeLimits limits) {
    this.limits = limits;
    HttpRequestInitializer initializer = initializer(auth, limits);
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

  /** Runs one Google call within its 30 s limit and logs its name, result kind and duration. */
  <T> T run(String call, GoogleCall<T> body) throws PortFailure {
    long start = System.nanoTime();
    try {
      T result =
          CallDeadline.run(
              limits.googleCall(),
              call,
              () -> {
                try {
                  return body.call();
                } catch (IOException e) {
                  throw GoogleFailures.from(call, e);
                }
              });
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

  private static HttpRequestInitializer initializer(GoogleAuthPort auth, TimeLimits limits) {
    int timeoutMillis = (int) limits.googleCall().toMillis();
    return request -> {
      AccessToken token;
      try {
        token = auth.accessToken();
      } catch (PortFailure failure) {
        throw new PortFailureCarrier(failure);
      }
      request.getHeaders().setAuthorization("Bearer " + token.value());
      request.setFollowRedirects(false);
      request.setNumberOfRetries(0);
      request.setIOExceptionHandler(null);
      request.setUnsuccessfulResponseHandler(null);
      request.setConnectTimeout(timeoutMillis);
      request.setReadTimeout(timeoutMillis);
    };
  }
}
