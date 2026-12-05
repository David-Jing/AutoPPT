package autoppt.core.http;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.ResponseInfo;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/**
 * Reads a whole reply body into memory up to a limit (security-design S5, NFR9.16). Over the limit
 * it cancels the body and fails with {@link ReplyTooLargeException}, so the rest of a large body is
 * never read. Because the response future completes only after the whole body has arrived,
 * cancelling that future at the deadline also stops a body that arrives slowly. It lives in {@code
 * core} so that {@code google}, {@code esv} and {@code library} share one rule without depending on
 * each other (ADR-001).
 */
public final class LimitedBodyHandler implements HttpResponse.BodyHandler<byte[]> {

  /** The limit of every reply except the library archive (NFR9.16). */
  public static final long REPLY_LIMIT_BYTES = 10L * 1024 * 1024;

  /** Receives the number of body bytes read so far, from the thread that reads the body. */
  @FunctionalInterface
  public interface Progress {
    /**
     * @param receivedBytes the body bytes read so far
     * @param totalBytes the reply's {@code Content-Length}, when it sent one
     */
    void received(long receivedBytes, OptionalLong totalBytes);
  }

  private final long limitBytes;
  private final Progress progress;

  /** A handler with the given limit and no progress. */
  public LimitedBodyHandler(long limitBytes) {
    this(limitBytes, (received, total) -> {});
  }

  /** A handler with the given limit that reports the bytes read. */
  public LimitedBodyHandler(long limitBytes, Progress progress) {
    if (limitBytes < 0) {
      throw new IllegalArgumentException("limitBytes must not be negative");
    }
    this.limitBytes = limitBytes;
    this.progress = Objects.requireNonNull(progress, "progress");
  }

  @Override
  public BodySubscriber<byte[]> apply(ResponseInfo responseInfo) {
    OptionalLong total = OptionalLong.empty();
    var length = responseInfo.headers().firstValueAsLong("Content-Length");
    if (length.isPresent() && length.getAsLong() >= 0) {
      total = length;
    }
    return new Subscriber(limitBytes, progress, total);
  }

  /** The subscriber for one body; package-private for its tests. */
  static final class Subscriber implements BodySubscriber<byte[]> {
    private final long limitBytes;
    private final Progress progress;
    private final OptionalLong total;
    private final CompletableFuture<byte[]> result = new CompletableFuture<>();
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();
    private Flow.Subscription subscription;
    private long received;

    Subscriber(long limitBytes, Progress progress, OptionalLong total) {
      this.limitBytes = limitBytes;
      this.progress = progress;
      this.total = total;
    }

    @Override
    public CompletionStage<byte[]> getBody() {
      return result;
    }

    @Override
    public void onSubscribe(Flow.Subscription subscription) {
      this.subscription = subscription;
      subscription.request(Long.MAX_VALUE);
    }

    @Override
    public void onNext(List<ByteBuffer> items) {
      if (result.isDone()) {
        return;
      }
      for (ByteBuffer item : items) {
        received += item.remaining();
        if (received > limitBytes) {
          subscription.cancel();
          result.completeExceptionally(new ReplyTooLargeException(limitBytes));
          return;
        }
        byte[] chunk = new byte[item.remaining()];
        item.get(chunk);
        body.writeBytes(chunk);
      }
      progress.received(received, total);
    }

    @Override
    public void onError(Throwable throwable) {
      result.completeExceptionally(throwable);
    }

    @Override
    public void onComplete() {
      result.complete(body.toByteArray());
    }
  }
}
