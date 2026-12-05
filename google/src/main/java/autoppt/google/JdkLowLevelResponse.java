package autoppt.google;

import com.google.api.client.http.LowLevelHttpResponse;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.List;

/**
 * A reply read whole by {@link JdkLowLevelRequest}. A gzipped body is already decompressed, so the
 * content encoding is always reported as none.
 */
final class JdkLowLevelResponse extends LowLevelHttpResponse {

  private final int status;
  private final String contentType;
  private final byte[] body;
  private final List<String[]> headers;

  JdkLowLevelResponse(int status, String contentType, byte[] body, List<String[]> headers) {
    this.status = status;
    this.contentType = contentType;
    this.body = body;
    this.headers = List.copyOf(headers);
  }

  @Override
  public InputStream getContent() {
    return new ByteArrayInputStream(body);
  }

  @Override
  public String getContentEncoding() {
    return null;
  }

  @Override
  public long getContentLength() {
    return body.length;
  }

  @Override
  public String getContentType() {
    return contentType;
  }

  @Override
  public String getStatusLine() {
    return "HTTP/1.1 " + status;
  }

  @Override
  public int getStatusCode() {
    return status;
  }

  @Override
  public String getReasonPhrase() {
    return null;
  }

  @Override
  public int getHeaderCount() {
    return headers.size();
  }

  @Override
  public String getHeaderName(int index) {
    return headers.get(index)[0];
  }

  @Override
  public String getHeaderValue(int index) {
    return headers.get(index)[1];
  }
}
