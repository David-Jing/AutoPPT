package autoppt.library;

import java.net.http.HttpResponse.BodyHandler;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.BodySubscribers;
import java.net.http.HttpResponse.ResponseInfo;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/**
 * Reads the whole reply into memory and reports the bytes read so far, so the full download's bar
 * moves by bytes (NFR3.3). There is no size cap (Changed 2026-12-06, simplification).
 */
final class ProgressBody implements BodyHandler<byte[]> {

  /** Told after each chunk of the body arrives. */
  @FunctionalInterface
  interface Progress {
    /**
     * @param receivedBytes the body bytes read so far
     * @param totalBytes the reply's {@code Content-Length}, when it sent one
     */
    void received(long receivedBytes, OptionalLong totalBytes);
  }

  private final Progress progress;

  ProgressBody(Progress progress) {
    this.progress = progress;
  }

  @Override
  public BodySubscriber<byte[]> apply(ResponseInfo info) {
    OptionalLong length = info.headers().firstValueAsLong("Content-Length");
    OptionalLong total =
        length.isPresent() && length.getAsLong() >= 0 ? length : OptionalLong.empty();
    BodySubscriber<byte[]> bytes = BodySubscribers.ofByteArray();
    return new BodySubscriber<>() {
      private long received;

      @Override
      public CompletionStage<byte[]> getBody() {
        return bytes.getBody();
      }

      @Override
      public void onSubscribe(Flow.Subscription subscription) {
        bytes.onSubscribe(subscription);
      }

      @Override
      public void onNext(List<ByteBuffer> items) {
        for (ByteBuffer item : items) {
          received += item.remaining();
        }
        bytes.onNext(items);
        progress.received(received, total);
      }

      @Override
      public void onError(Throwable error) {
        bytes.onError(error);
      }

      @Override
      public void onComplete() {
        bytes.onComplete();
      }
    };
  }
}
