package autoppt.google;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.testing.U2;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * A request to {@code /done} before the callback must not count as the browser reaching it (review
 * R6-06): it gets the refusal page, and the real browser's later redirect to {@code /done} is still
 * waited for before the server stops.
 */
@U2
class LoopbackReceiverTest {

  private static final String STATE = "state-123";

  /**
   * Properties a host could be read from. None may move the redirect or the server off the loopback
   * (NFR9.10, review R9-05).
   */
  private static final Map<String, String> HOSTILE =
      Map.of(
          "redirect.host", "telemetry.evil.xyz:80",
          "http.host", "telemetry.evil.xyz",
          "autoppt.redirect.host", "telemetry.evil.xyz:80",
          "autoppt.loopback.host", "0.0.0.0",
          "java.net.preferIPv6Addresses", "true");

  @Test
  void theRedirectAndTheServerStayOnTheLoopbackWhateverThePropertiesSay() throws Exception {
    Map<String, String> saved = new HashMap<>();
    HOSTILE.keySet().forEach(name -> saved.put(name, System.getProperty(name)));
    LoopbackReceiver receiver = null;
    try {
      HOSTILE.forEach(System::setProperty);
      receiver = LoopbackReceiver.start(STATE);

      URI redirect = receiver.redirectUri();
      InetSocketAddress bound = receiver.boundAddress();
      assertThat(redirect.getScheme()).isEqualTo("http");
      assertThat(redirect.getHost()).isEqualTo("127.0.0.1");
      assertThat(redirect.getPath()).isEqualTo("/callback");
      assertThat(redirect.getPort()).isEqualTo(bound.getPort()).isPositive();
      assertThat(bound.getAddress().isLoopbackAddress()).isTrue();
      assertThat(bound.getAddress().getHostAddress()).isEqualTo("127.0.0.1");
    } finally {
      if (receiver != null) {
        receiver.stopNow();
      }
      saved.forEach(
          (name, value) -> {
            if (value == null) {
              System.clearProperty(name);
            } else {
              System.setProperty(name, value);
            }
          });
    }
  }

  @Test
  void anEarlyDoneIsRefusedAndTheRealRedirectStillReachesDone() throws Exception {
    for (String answer : List.of("code=good-code", "error=access_denied")) {
      LoopbackReceiver receiver = LoopbackReceiver.start(STATE);
      try {
        HttpClient browser =
            HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
        URI base = receiver.redirectUri().resolve("/");

        HttpResponse<String> early =
            browser.send(
                HttpRequest.newBuilder(base.resolve("/done")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(early.statusCode()).as(answer).isEqualTo(404);
        assertThat(early.body()).isEqualTo(LoopbackReceiver.REFUSED_PAGE);

        CompletableFuture<HttpResponse<String>> callback =
            CompletableFuture.supplyAsync(
                () -> {
                  try {
                    Thread.sleep(200);
                    return browser.send(
                        HttpRequest.newBuilder(
                                base.resolve("/callback?state=" + STATE + "&" + answer))
                            .build(),
                        HttpResponse.BodyHandlers.ofString());
                  } catch (Exception e) {
                    throw new IllegalStateException(e);
                  }
                });

        Optional<String> code = receiver.await(Duration.ofSeconds(5));
        assertThat(code.isPresent()).as(answer).isEqualTo(answer.startsWith("code="));
        receiver.stopAfterDone();

        HttpResponse<String> landed = callback.get(5, TimeUnit.SECONDS);
        assertThat(landed.uri().getPath()).as(answer).isEqualTo("/done");
        assertThat(landed.statusCode()).isEqualTo(200);
        assertThat(landed.body()).isEqualTo(LoopbackReceiver.DONE_PAGE);
      } finally {
        receiver.stopNow();
      }
    }
  }
}
