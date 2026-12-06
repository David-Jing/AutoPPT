package autoppt.google;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * An in-process fake of Google's addresses (WireMock), with the replies of contract C11 set by each
 * test. It never gzips on its own, so a gzipped reply is one a test asked for.
 *
 * <p>It listens on 127.0.0.1 only, and its addresses name 127.0.0.1, not {@code localhost} (changed
 * 2026-12-05, the flaky 401 in TemplateReaderTest). On the wildcard address, as before, another
 * socket bound to 127.0.0.1 on the same port, by this JVM or another, takes the client's
 * connections (macOS allows that second bind; a probe confirmed it), so a test could be answered by
 * a server that is not its own. Bound to 127.0.0.1 itself, the fake is the only listener on the
 * address the client dials, and a clash fails the bind instead.
 */
final class FakeGoogleServer implements AutoCloseable {

  static final ObjectMapper JSON = new ObjectMapper();

  static final String HOST = "127.0.0.1";

  final WireMockServer wire;

  FakeGoogleServer() {
    wire = new WireMockServer(options().bindAddress(HOST).dynamicPort().gzipDisabled(true));
    wire.start();
  }

  /** {@code http://127.0.0.1:<port>}. */
  String baseUrl() {
    return "http://" + HOST + ":" + wire.port();
  }

  GoogleEndpoints endpoints() {
    String base = baseUrl();
    return new GoogleEndpoints(
        URI.create(base + "/o/oauth2/v2/auth"),
        URI.create(base + "/token"),
        URI.create(base + "/"),
        URI.create(base + "/"),
        URI.create(base + "/generate_204"));
  }

  String url(String path) {
    return baseUrl() + path;
  }

  /** The bodies of the matching requests, decompressed when the client gzipped them. */
  List<String> bodies(RequestPatternBuilder pattern) {
    return wire.findAll(pattern).stream().map(FakeGoogleServer::body).toList();
  }

  List<JsonNode> jsonBodies(RequestPatternBuilder pattern) {
    return bodies(pattern).stream().map(FakeGoogleServer::parse).toList();
  }

  static String body(LoggedRequest request) {
    byte[] bytes = request.getBody();
    boolean stillGzipped = bytes.length > 2 && bytes[0] == (byte) 0x1f && bytes[1] == (byte) 0x8b;
    if (stillGzipped) {
      try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
        bytes = in.readAllBytes();
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
    return new String(bytes, StandardCharsets.UTF_8);
  }

  static JsonNode parse(String json) {
    try {
      return JSON.readTree(json);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static byte[] gzip(byte[] plain) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
      gzip.write(plain);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return out.toByteArray();
  }

  /** A JSON error reply of the Google APIs with one reason in each of its two places. */
  static String error(int code, String reason) {
    return """
        {"error": {"code": %d, "message": "refused", "status": "PERMISSION_DENIED",
          "errors": [{"reason": "%s", "message": "refused", "domain": "global"}],
          "details": [{"@type": "type.googleapis.com/google.rpc.ErrorInfo", "reason": "%s"}]}}
        """
        .formatted(code, reason, reason);
  }

  @Override
  public void close() {
    wire.stop();
  }
}
