package autoppt.google;

import autoppt.core.http.LimitedBodyHandler;
import autoppt.core.http.ReplyTooLargeException;
import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.util.StreamingContent;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipException;

/** One request of {@link JdkHttpTransport}. */
final class JdkLowLevelRequest extends LowLevelHttpRequest {

  /** Headers {@code java.net.http} sets itself and refuses from callers. */
  private static final Set<String> RESTRICTED =
      Set.of("connection", "content-length", "expect", "host", "upgrade");

  private final HttpClient client;
  private final String method;
  private final String url;
  private final long limitBytes;
  private final List<String[]> headers = new ArrayList<>();
  private int readTimeoutMillis;

  JdkLowLevelRequest(HttpClient client, String method, String url, long limitBytes) {
    this.client = client;
    this.method = method;
    this.url = url;
    this.limitBytes = limitBytes;
  }

  @Override
  public void addHeader(String name, String value) {
    headers.add(new String[] {name, value});
  }

  @Override
  public void setTimeout(int connectTimeout, int readTimeout) {
    this.readTimeoutMillis = readTimeout;
  }

  @Override
  public LowLevelHttpResponse execute() throws IOException {
    HttpRequest request = buildRequest();
    CompletableFuture<HttpResponse<byte[]>> future =
        client.sendAsync(request, new LimitedBodyHandler(limitBytes));
    HttpResponse<byte[]> response;
    try {
      response = future.get();
    } catch (InterruptedException e) {
      // The deadline cancelled the call: cancelling the future aborts the exchange.
      future.cancel(true);
      Thread.currentThread().interrupt();
      throw new InterruptedIOException("call cancelled");
    } catch (ExecutionException e) {
      throw asIoException(e.getCause());
    }
    return toResponse(response);
  }

  private HttpRequest buildRequest() throws IOException {
    HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url));
    for (String[] header : headers) {
      if (!RESTRICTED.contains(header[0].toLowerCase(Locale.ROOT))) {
        builder.header(header[0], header[1]);
      }
    }
    if (getContentType() != null) {
      builder.setHeader("Content-Type", getContentType());
    }
    if (getContentEncoding() != null) {
      builder.setHeader("Content-Encoding", getContentEncoding());
    }
    if (readTimeoutMillis > 0) {
      builder.timeout(Duration.ofMillis(readTimeoutMillis));
    }
    builder.method(method, body());
    return builder.build();
  }

  private HttpRequest.BodyPublisher body() throws IOException {
    StreamingContent content = getStreamingContent();
    if (content == null) {
      return HttpRequest.BodyPublishers.noBody();
    }
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    content.writeTo(bytes);
    return HttpRequest.BodyPublishers.ofByteArray(bytes.toByteArray());
  }

  private LowLevelHttpResponse toResponse(HttpResponse<byte[]> response) throws IOException {
    boolean gzipped =
        response
            .headers()
            .firstValue("Content-Encoding")
            .map(v -> v.trim().equalsIgnoreCase("gzip"))
            .orElse(false);
    byte[] raw = response.body();
    // A reply with no body bytes (204, 304) has nothing to decompress, whatever it is marked.
    byte[] body = gzipped && raw.length > 0 ? gunzip(raw) : raw;
    List<String[]> replyHeaders = new ArrayList<>();
    response
        .headers()
        .map()
        .forEach(
            (name, values) -> {
              String lower = name.toLowerCase(Locale.ROOT);
              boolean dropped =
                  lower.startsWith(":")
                      || (gzipped
                          && (lower.equals("content-encoding") || lower.equals("content-length")));
              if (!dropped) {
                values.forEach(v -> replyHeaders.add(new String[] {name, v}));
              }
            });
    String contentType = response.headers().firstValue("Content-Type").orElse(null);
    return new JdkLowLevelResponse(response.statusCode(), contentType, body, replyHeaders);
  }

  /**
   * Decompresses with the limit counted on the decompressed bytes. The bytes are already in memory,
   * so a corrupt or cut-off gzip body is bad content, not a network failure: it is reported as a
   * {@link ZipException}, which the adapters map to {@code Malformed} (review R6-04).
   */
  private byte[] gunzip(byte[] compressed) throws IOException {
    try {
      return inflate(compressed);
    } catch (EOFException truncated) {
      ZipException corrupt = new ZipException("truncated gzip reply");
      corrupt.initCause(truncated);
      throw corrupt;
    }
  }

  private byte[] inflate(byte[] compressed) throws IOException {
    try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[64 * 1024];
      long total = 0;
      for (int read; (read = in.read(buffer)) != -1; ) {
        total += read;
        if (total > limitBytes) {
          throw new ReplyTooLargeException(limitBytes);
        }
        out.write(buffer, 0, read);
      }
      return out.toByteArray();
    }
  }

  private static IOException asIoException(Throwable cause) {
    for (Throwable t = cause; t != null; t = t.getCause()) {
      if (t instanceof ReplyTooLargeException tooLarge) {
        return tooLarge;
      }
    }
    if (cause instanceof IOException io) {
      return io;
    }
    return new IOException("request failed", cause);
  }
}
