package autoppt.core.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.testing.U2;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.ResponseInfo;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Flow;
import org.junit.jupiter.api.Test;

@U2
class LimitedBodyHandlerTest {

  /** A subscription that counts what the subscriber asked for and whether it cancelled. */
  private static final class CountingSubscription implements Flow.Subscription {
    long requested;
    boolean cancelled;

    @Override
    public void request(long n) {
      requested += n;
    }

    @Override
    public void cancel() {
      cancelled = true;
    }
  }

  private static ResponseInfo info(Map<String, List<String>> headers) {
    return new ResponseInfo() {
      @Override
      public int statusCode() {
        return 200;
      }

      @Override
      public HttpHeaders headers() {
        return HttpHeaders.of(headers, (name, value) -> true);
      }

      @Override
      public HttpClient.Version version() {
        return HttpClient.Version.HTTP_1_1;
      }
    };
  }

  private static List<ByteBuffer> chunk(int size) {
    return List.of(ByteBuffer.wrap(new byte[size]));
  }

  @Test
  void aBodyOfExactlyTheLimitIsReadWhole() {
    BodySubscriber<byte[]> body = new LimitedBodyHandler(10).apply(info(Map.of()));
    CountingSubscription subscription = new CountingSubscription();

    body.onSubscribe(subscription);
    body.onNext(chunk(4));
    body.onNext(chunk(6));
    body.onComplete();

    assertThat(body.getBody().toCompletableFuture().join()).hasSize(10);
    assertThat(subscription.cancelled).isFalse();
  }

  @Test
  void oneByteOverTheLimitFailsAsTooLargeAndCancelsTheBody() {
    BodySubscriber<byte[]> body = new LimitedBodyHandler(10).apply(info(Map.of()));
    CountingSubscription subscription = new CountingSubscription();

    body.onSubscribe(subscription);
    body.onNext(chunk(10));
    body.onNext(chunk(1));

    assertThat(subscription.cancelled).isTrue();
    assertThatThrownBy(() -> body.getBody().toCompletableFuture().join())
        .isInstanceOf(CompletionException.class)
        .hasCauseInstanceOf(ReplyTooLargeException.class);
  }

  @Test
  void aLargeBodyIsCutOffAtTheLimitAndTheRestIsNotRead() {
    List<Long> seen = new ArrayList<>();
    BodySubscriber<byte[]> body =
        new LimitedBodyHandler(1024, (received, total) -> seen.add(received)).apply(info(Map.of()));
    CountingSubscription subscription = new CountingSubscription();
    body.onSubscribe(subscription);

    // A 100 MB body offered in 1 MB chunks: the second chunk passes the limit.
    for (int i = 0; i < 100 && !subscription.cancelled; i++) {
      body.onNext(chunk(1024 * 1024));
    }
    // Chunks still in flight after the cancel are ignored.
    body.onNext(chunk(1024 * 1024));
    body.onComplete();

    assertThat(subscription.cancelled).isTrue();
    assertThat(seen).isEmpty();
    assertThat(body.getBody().toCompletableFuture().isCompletedExceptionally()).isTrue();
  }

  @Test
  void progressReportsTheBytesReadAndTheContentLength() {
    List<String> seen = new ArrayList<>();
    BodySubscriber<byte[]> body =
        new LimitedBodyHandler(100, (received, total) -> seen.add(received + "/" + total))
            .apply(info(Map.of("Content-Length", List.of("30"))));
    body.onSubscribe(new CountingSubscription());

    body.onNext(chunk(10));
    body.onNext(chunk(20));
    body.onComplete();

    assertThat(seen).containsExactly("10/" + OptionalLong.of(30), "30/" + OptionalLong.of(30));
    assertThat(body.getBody().toCompletableFuture().join()).hasSize(30);
  }
}
