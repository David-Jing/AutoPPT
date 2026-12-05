package autoppt.app.work;

import autoppt.core.log.SafeThrowableFormatter;
import autoppt.core.ports.PortFailure;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@link BackgroundWork} on virtual threads (performance-design D1). The kind is freed before the
 * end is posted to the UI thread, so a listener may start the next task of the same kind, for
 * example Try again. {@code SwingWorker} is not used, because it would tie the view models to
 * Swing.
 */
@Singleton
public final class VirtualThreadBackgroundWork implements BackgroundWork {

  private static final Logger LOG = LoggerFactory.getLogger(VirtualThreadBackgroundWork.class);
  private static final SafeThrowableFormatter SAFE_TEXT = new SafeThrowableFormatter();

  private final UiThread ui;
  private final Map<TaskKind, Thread> running = new ConcurrentHashMap<>();

  @Inject
  public VirtualThreadBackgroundWork(UiThread ui) {
    this.ui = Objects.requireNonNull(ui, "ui");
  }

  @Override
  public <T> boolean run(TaskKind kind, Task<T> task, TaskListener<T> listener) {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(task, "task");
    Objects.requireNonNull(listener, "listener");
    Thread thread =
        Thread.ofVirtual()
            .name("autoppt-" + kind.name().toLowerCase(java.util.Locale.ROOT))
            .unstarted(() -> execute(kind, task, listener));
    if (running.putIfAbsent(kind, thread) != null) {
      LOG.info("task refused kind={}", kind);
      return false;
    }
    thread.start();
    return true;
  }

  private <T> void execute(TaskKind kind, Task<T> task, TaskListener<T> listener) {
    T result = null;
    PortFailure failure = null;
    Error fatal = null;
    try {
      result = task.run(ui::post);
    } catch (PortFailure portFailure) {
      failure = portFailure;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      failure = new PortFailure(PortFailure.Kind.Unexpected, "TASK_" + kind + "_INTERRUPTED", e);
    } catch (Exception e) {
      failure = unexpected(kind, e);
    } catch (Error e) {
      failure = unexpected(kind, e);
      fatal = e;
    } finally {
      running.remove(kind);
    }
    deliver(listener, result, failure);
    if (fatal != null) {
      throw fatal;
    }
  }

  private static PortFailure unexpected(TaskKind kind, Throwable e) {
    LOG.error("task unexpected kind={}\n{}", kind, SAFE_TEXT.format(e));
    return new PortFailure(PortFailure.Kind.Unexpected, "TASK_" + kind + "_UNEXPECTED", e);
  }

  private <T> void deliver(TaskListener<T> listener, T result, PortFailure failure) {
    if (failure == null) {
      ui.post(() -> listener.succeeded(result));
    } else {
      PortFailure reported = failure;
      ui.post(() -> listener.failed(reported));
    }
  }

  @Override
  public boolean isRunning(TaskKind kind) {
    return running.containsKey(kind);
  }

  @Override
  public void shutdown() {
    running.values().forEach(Thread::interrupt);
  }
}
