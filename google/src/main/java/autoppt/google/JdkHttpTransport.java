package autoppt.google;

import com.google.api.client.http.HttpTransport;
import com.google.api.client.http.LowLevelHttpRequest;
import jakarta.inject.Inject;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Set;

/**
 * The Google clients' HTTP transport, on {@code java.net.http.HttpClient} (security-design S5,
 * performance-design D2; replaces the unbuildable {@code LimitedHttpTransport}, review S-03). It
 * gives the Google clients the same 10 MB reply limit and the same deadline cancel as the other
 * adapters:
 *
 * <ul>
 *   <li>{@code Content-Type} and {@code Content-Encoding} are sent from the request's content
 *       fields, which the client library sets through its own setters and not as headers;
 *   <li>a gzipped reply is decompressed here, with the limit counted after decompression, and the
 *       library is told there is no content encoding;
 *   <li>{@link #supportsMethod} also allows {@code PATCH};
 *   <li>the whole body is read through a limiting body handler, never as a stream, so the {@code
 *       sendAsync} future completes only after the body and cancelling it stops a slow body;
 *   <li>redirects are never followed.
 * </ul>
 */
public final class JdkHttpTransport extends HttpTransport {

  /** Every reply is read up to 10 MB (NFR9.16). */
  static final long REPLY_LIMIT_BYTES = 10L * 1024 * 1024;

  private static final Set<String> METHODS =
      Set.of("DELETE", "GET", "HEAD", "OPTIONS", "PATCH", "POST", "PUT");
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

  private final HttpClient client;

  @Inject
  public JdkHttpTransport() {
    this.client =
        HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();
  }

  @Override
  public boolean supportsMethod(String method) {
    return METHODS.contains(method);
  }

  @Override
  protected LowLevelHttpRequest buildRequest(String method, String url) {
    return new JdkLowLevelRequest(client, method, url, REPLY_LIMIT_BYTES);
  }
}
