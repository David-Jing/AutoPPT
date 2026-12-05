package autoppt.google;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.patchRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.http.ReplyTooLargeException;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.TestTimeLimits;
import autoppt.core.testing.U2;
import autoppt.core.time.CallDeadline;
import com.google.api.client.http.ByteArrayContent;
import com.google.api.client.http.GZipEncoding;
import com.google.api.client.http.GenericUrl;
import com.google.api.client.http.HttpRequest;
import com.google.api.client.http.HttpRequestFactory;
import com.google.api.client.http.HttpResponse;
import com.google.api.client.http.LowLevelHttpResponse;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@U2
class JdkHttpTransportTest {

  private static final int ELEVEN_MB = 11 * 1024 * 1024;

  private final FakeGoogleServer google = new FakeGoogleServer();
  private final JdkHttpTransport transport = new JdkHttpTransport();
  private final HttpRequestFactory requests =
      transport.createRequestFactory(r -> r.setFollowRedirects(false).setNumberOfRetries(0));

  @AfterEach
  void stop() {
    google.close();
  }

  @Test
  void sendsContentTypeAndContentEncodingFromTheRequestContentFields() throws Exception {
    google.wire.stubFor(any(urlPathEqualTo("/v1/write")).willReturn(aResponse().withStatus(200)));
    byte[] json = "{\"requests\":[]}".getBytes(StandardCharsets.UTF_8);

    HttpRequest request =
        requests.buildPostRequest(
            new GenericUrl(google.url("/v1/write")),
            new ByteArrayContent("application/json", json));
    request.setEncoding(new GZipEncoding());
    request.execute();

    var sent = google.wire.findAll(postRequestedFor(urlPathEqualTo("/v1/write"))).getFirst();
    assertThat(sent.getHeader("Content-Type")).startsWith("application/json");
    assertThat(sent.getHeader("Content-Encoding")).isEqualTo("gzip");
    assertThat(FakeGoogleServer.body(sent)).isEqualTo("{\"requests\":[]}");
  }

  @Test
  void supportsPatchAndSendsItAsPatch() throws Exception {
    google.wire.stubFor(any(urlPathEqualTo("/files/f1")).willReturn(aResponse().withStatus(200)));

    assertThat(transport.supportsMethod("PATCH")).isTrue();
    assertThat(transport.supportsMethod("TRACE")).isFalse();
    requests
        .buildPatchRequest(
            new GenericUrl(google.url("/files/f1")),
            new ByteArrayContent("application/json", "{}".getBytes(StandardCharsets.UTF_8)))
        .execute();

    google.wire.verify(1, patchRequestedFor(urlPathEqualTo("/files/f1")));
  }

  @Test
  void aGzippedReplyIsDecompressedAndReportedWithNoContentEncoding() throws Exception {
    byte[] plain = "{\"id\":\"copy1\"}".getBytes(StandardCharsets.UTF_8);
    google.wire.stubFor(
        get(urlPathEqualTo("/files/copy1"))
            .willReturn(
                aResponse()
                    .withStatus(200)
                    .withHeader("Content-Type", "application/json")
                    .withHeader("Content-Encoding", "gzip")
                    .withBody(FakeGoogleServer.gzip(plain))));

    HttpResponse response =
        requests.buildGetRequest(new GenericUrl(google.url("/files/copy1"))).execute();

    assertThat(response.getContentEncoding()).isNull();
    assertThat(response.getHeaders().get("content-encoding")).isNull();
    assertThat(response.parseAsString()).isEqualTo("{\"id\":\"copy1\"}");
  }

  @Test
  void aReplyOverTenMegabytesFailsAsTooLarge() {
    google.wire.stubFor(
        get(urlPathEqualTo("/big"))
            .willReturn(aResponse().withStatus(200).withBody(new byte[ELEVEN_MB])));

    assertThatThrownBy(() -> requests.buildGetRequest(new GenericUrl(google.url("/big"))).execute())
        .isInstanceOf(ReplyTooLargeException.class);
  }

  @Test
  void aSmallGzippedReplyThatDecompressesOverTenMegabytesFailsAsTooLarge() {
    byte[] bomb = FakeGoogleServer.gzip(new byte[ELEVEN_MB]);
    assertThat(bomb.length).isLessThan(100_000);
    google.wire.stubFor(
        get(urlPathEqualTo("/bomb"))
            .willReturn(
                aResponse().withStatus(200).withHeader("Content-Encoding", "gzip").withBody(bomb)));

    assertThatThrownBy(
            () -> requests.buildGetRequest(new GenericUrl(google.url("/bomb"))).execute())
        .isInstanceOf(ReplyTooLargeException.class);
  }

  @Test
  void aRedirectIsNotFollowed() throws Exception {
    google.wire.stubFor(
        get(urlPathEqualTo("/moved"))
            .willReturn(
                aResponse().withStatus(302).withHeader("Location", "https://example.org/x")));

    LowLevelHttpResponse moved = transport.buildRequest("GET", google.url("/moved")).execute();

    assertThat(moved.getStatusCode()).isEqualTo(302);
    google.wire.verify(1, anyRequestedFor(urlPathEqualTo("/moved")));
  }

  /**
   * The deadline must cancel the exchange itself, not only stop waiting for it (review R6-05). The
   * server sends one byte every 100 ms for 30 s, so a call that kept reading could not end within
   * the 3 s bound, which is room for a slow runner and still below the limit plus the 5 s grace.
   */
  @Test
  void aSlowBodyEndsAtTheDeadlineAndTheExchangeItselfIsCancelled() throws Exception {
    CountDownLatch clientGone = new CountDownLatch(1);
    HttpServer slow = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    slow.setExecutor(Executors.newCachedThreadPool(daemon()));
    slow.createContext(
        "/slow",
        exchange -> {
          exchange.sendResponseHeaders(200, 0);
          OutputStream out = exchange.getResponseBody();
          long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
          try {
            while (System.nanoTime() < end) {
              out.write('x');
              out.flush();
              Thread.sleep(100);
            }
            out.close();
          } catch (IOException e) {
            clientGone.countDown();
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
        });
    slow.start();
    AtomicReference<Throwable> workerEnd = new AtomicReference<>();
    CountDownLatch workerEnded = new CountDownLatch(1);
    String address = "http://127.0.0.1:" + slow.getAddress().getPort() + "/slow";
    try {
      // A warm-up outside the limit, so the limit falls inside the slow body and not before it.
      google.wire.stubFor(get(urlPathEqualTo("/warm")).willReturn(aResponse().withStatus(200)));
      requests.buildGetRequest(new GenericUrl(google.url("/warm"))).execute();
      long start = System.nanoTime();
      assertThatThrownBy(
              () ->
                  CallDeadline.run(
                      Duration.ofSeconds(1),
                      "SLOW",
                      () -> {
                        try {
                          return requests
                              .buildGetRequest(new GenericUrl(address))
                              .execute()
                              .parseAsString();
                        } catch (Throwable t) {
                          workerEnd.set(t);
                          throw new PortFailure(Kind.ConnectionLost, "SLOW_IO", t);
                        } finally {
                          workerEnded.countDown();
                        }
                      }))
          .isInstanceOfSatisfying(
              PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.TimedOut));
      assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(3_000);

      assertThat(workerEnded.await(5, TimeUnit.SECONDS))
          .as("the exchange ended soon after the deadline")
          .isTrue();
      assertThat(workerEnd.get()).isInstanceOf(InterruptedIOException.class);
      assertThat(clientGone.await(5, TimeUnit.SECONDS))
          .as("the server saw the client close the exchange")
          .isTrue();
    } finally {
      slow.stop(0);
    }
  }

  @Test
  void aCorruptOrTruncatedGzippedReplyIsMalformed() throws Exception {
    byte[] whole = FakeGoogleServer.gzip("{\"presentationId\": \"p1\"}".getBytes(UTF_8));
    byte[] truncated = Arrays.copyOf(whole, whole.length / 2);
    byte[] notGzip = "plainly not gzip".getBytes(UTF_8);
    GoogleClients clients = clients();
    for (byte[] body : List.of(truncated, notGzip)) {
      google.wire.stubFor(
          get(urlPathEqualTo("/v1/presentations/p1"))
              .willReturn(
                  aResponse()
                      .withStatus(200)
                      .withHeader("Content-Type", "application/json")
                      .withHeader("Content-Encoding", "gzip")
                      .withBody(body)));

      TemplateReaderTest.assertKind(
          () ->
              clients.run(
                  "SLIDES_READ", () -> clients.slides().presentations().get("p1").execute()),
          Kind.Malformed,
          "SLIDES_READ_MALFORMED");
    }
  }

  @Test
  void anEmptyNoContentReplyMarkedGzipSucceeds() throws Exception {
    google.wire.stubFor(
        delete(urlPathEqualTo("/drive/v3/files/f1"))
            .willReturn(aResponse().withStatus(204).withHeader("Content-Encoding", "gzip")));
    GoogleClients clients = clients();

    clients.run("DRIVE_DELETE", () -> clients.drive().files().delete("f1").execute());

    google.wire.verify(1, deleteRequestedFor(urlPathEqualTo("/drive/v3/files/f1")));
  }

  private GoogleClients clients() throws Exception {
    FakeGoogleAuth auth = new FakeGoogleAuth();
    auth.signIn();
    return new GoogleClients(transport, auth, google.endpoints(), TestTimeLimits.generous());
  }

  private static ThreadFactory daemon() {
    return runnable -> {
      Thread thread = new Thread(runnable, "test-slow-server");
      thread.setDaemon(true);
      return thread;
    };
  }
}
