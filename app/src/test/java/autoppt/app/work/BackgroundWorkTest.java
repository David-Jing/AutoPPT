package autoppt.app.work;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.work.BackgroundWork.TaskListener;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@U2
class BackgroundWorkTest {

  private static final Duration LIMIT = Duration.ofSeconds(5);

  private final TestUiThread ui = new TestUiThread();
  private final VirtualThreadBackgroundWork work = new VirtualThreadBackgroundWork(ui);

  @AfterEach
  void stop() {
    work.shutdown();
    ui.close();
  }

  /** Records where each callback ran and what it got. */
  private static final class Recorder<T> implements TaskListener<T> {
    final CompletableFuture<T> result = new CompletableFuture<>();
    final CompletableFuture<PortFailure> failure = new CompletableFuture<>();
    volatile String thread;

    @Override
    public void succeeded(T value) {
      thread = Thread.currentThread().getName();
      result.complete(value);
    }

    @Override
    public void failed(PortFailure portFailure) {
      thread = Thread.currentThread().getName();
      failure.complete(portFailure);
    }
  }

  @Test
  void aTaskRunsOnAVirtualThreadAndItsEventsAndEndReachTheUiThread() throws Exception {
    List<String> events = new CopyOnWriteArrayList<>();
    Recorder<String> recorder = new Recorder<>();

    work.run(
        TaskKind.DOWNLOAD,
        context -> {
          boolean virtual = Thread.currentThread().isVirtual();
          context.toUi(() -> events.add("progress on " + Thread.currentThread().getName()));
          return virtual ? "virtual" : "platform";
        },
        recorder);

    assertThat(recorder.result.get(LIMIT.toMillis(), TimeUnit.MILLISECONDS)).isEqualTo("virtual");
    assertThat(recorder.thread).isEqualTo(TestUiThread.NAME);
    ui.awaitIdle(LIMIT);
    assertThat(events).containsExactly("progress on " + TestUiThread.NAME);
  }

  @Test
  void aSecondTaskOfTheSameKindIsRefusedUntilTheFirstEnds() throws Exception {
    CountDownLatch release = new CountDownLatch(1);
    Recorder<String> first = new Recorder<>();
    Recorder<String> other = new Recorder<>();

    assertThat(
            work.run(
                TaskKind.RUN,
                context -> {
                  release.await();
                  return "first";
                },
                first))
        .isTrue();
    assertThat(work.run(TaskKind.RUN, context -> "second", new Recorder<>())).isFalse();
    assertThat(work.isRunning(TaskKind.RUN)).isTrue();
    assertThat(work.run(TaskKind.LOAD, context -> "other kind", other)).isTrue();
    assertThat(other.result.get(LIMIT.toMillis(), TimeUnit.MILLISECONDS)).isEqualTo("other kind");

    release.countDown();
    assertThat(first.result.get(LIMIT.toMillis(), TimeUnit.MILLISECONDS)).isEqualTo("first");
    assertThat(work.isRunning(TaskKind.RUN)).isFalse();
    Recorder<String> again = new Recorder<>();
    assertThat(work.run(TaskKind.RUN, context -> "again", again)).isTrue();
    assertThat(again.result.get(LIMIT.toMillis(), TimeUnit.MILLISECONDS)).isEqualTo("again");
  }

  @Test
  void aPortFailureReachesTheListenerUnchanged() throws Exception {
    PortFailure thrown = PortFailure.rateLimited(Duration.ofSeconds(3), "ESV_429");
    Recorder<Object> recorder = new Recorder<>();

    work.run(
        TaskKind.SETUP_CHECK,
        context -> {
          throw thrown;
        },
        recorder);

    assertThat(recorder.failure.get(LIMIT.toMillis(), TimeUnit.MILLISECONDS)).isSameAs(thrown);
    assertThat(recorder.thread).isEqualTo(TestUiThread.NAME);
    assertThat(recorder.result).isNotDone();
  }

  @Test
  void anUnhandledExceptionIsReportedAsUnexpectedWithItsCodeAndTheKindIsFreed() throws Exception {
    Recorder<Object> recorder = new Recorder<>();

    work.run(
        TaskKind.SAVE,
        context -> {
          throw new IllegalStateException("disk said test-secret-123");
        },
        recorder);

    PortFailure failure = recorder.failure.get(LIMIT.toMillis(), TimeUnit.MILLISECONDS);
    assertThat(failure.kind()).isEqualTo(Kind.Unexpected);
    assertThat(failure.code()).isEqualTo("TASK_SAVE_UNEXPECTED");
    assertThat(failure.getMessage()).doesNotContain("test-secret-123");
    assertThat(work.isRunning(TaskKind.SAVE)).isFalse();
  }
}
