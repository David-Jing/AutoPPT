package autoppt.google;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.testing.U2;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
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
