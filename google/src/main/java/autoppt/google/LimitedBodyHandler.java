package autoppt.google;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.ResponseInfo;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/**
 * Reads a whole reply body into memory up to a limit (security-design S5). Over the limit it
 * cancels the body and fails with {@link ReplyTooLargeException}. Because the response future
 * completes only after the whole body has arrived, cancelling that future at the deadline also
 * stops a body that arrives slowly.
 */
final class LimitedBodyHandler implements HttpResponse.BodyHandler<byte[]> {

  private final long limitBytes;

  LimitedBodyHandler(long limitBytes) {
    this.limitBytes = limitBytes;
  }

  @Override
  public BodySubscriber<byte[]> apply(ResponseInfo responseInfo) {
    return new Subscriber(limitBytes);
  }

  private static final class Subscriber implements BodySubscriber<byte[]> {
    private final long limitBytes;
    private final CompletableFuture<byte[]> result = new CompletableFuture<>();
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();
    private Flow.Subscription subscription;
    private long received;

    Subscriber(long limitBytes) {
      this.limitBytes = limitBytes;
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
