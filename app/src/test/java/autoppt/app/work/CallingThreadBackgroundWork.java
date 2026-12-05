package autoppt.app.work;

import autoppt.core.ports.PortFailure;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The calling-thread fake of {@link BackgroundWork} (performance-design D1): a task runs at once on
 * the thread that asks, and its events and its end are delivered on that thread too, so a view
 * model is tested without Swing or real threads. Like the real one it refuses a second task of a
 * kind that is running, frees the kind before the end is delivered, and turns any exception other
 * than a {@link PortFailure} into {@code Unexpected}. A test can hold the tasks of a kind and run
 * them later, for waits such as the 5-second re-check.
 */
public final class CallingThreadBackgroundWork implements BackgroundWork {

  private record Held<T>(TaskKind kind, Task<T> task, TaskListener<T> listener) {}

  private final Set<TaskKind> running = EnumSet.noneOf(TaskKind.class);
  private final Set<TaskKind> holding = EnumSet.noneOf(TaskKind.class);
  private final Map<TaskKind, Deque<Held<?>>> held = new EnumMap<>(TaskKind.class);
  private final List<TaskKind> started = new ArrayList<>();
  private final List<TaskKind> refused = new ArrayList<>();
  private boolean shutDown;

  /** From now on tasks of this kind wait until {@link #runHeld}. */
  public CallingThreadBackgroundWork hold(TaskKind kind) {
    holding.add(kind);
    return this;
  }

  /** Runs the oldest held task of the kind; false when none is held. */
  public boolean runHeld(TaskKind kind) {
    Deque<Held<?>> queue = held.get(kind);
    if (queue == null || queue.isEmpty()) {
      return false;
    }
    execute(queue.removeFirst());
    return true;
  }

  public int heldCount(TaskKind kind) {
    Deque<Held<?>> queue = held.get(kind);
    return queue == null ? 0 : queue.size();
  }

  /** Every task started, in order, by kind. */
  public List<TaskKind> started() {
    return List.copyOf(started);
  }

  public List<TaskKind> refused() {
    return List.copyOf(refused);
  }

  public boolean shutDown() {
    return shutDown;
  }

  @Override
  public <T> boolean run(TaskKind kind, Task<T> task, TaskListener<T> listener) {
    if (running.contains(kind)) {
      refused.add(kind);
      return false;
    }
    running.add(kind);
    started.add(kind);
    Held<T> one = new Held<>(kind, task, listener);
    if (holding.contains(kind)) {
      held.computeIfAbsent(kind, k -> new ArrayDeque<>()).addLast(one);
      return true;
    }
    execute(one);
    return true;
  }

  private <T> void execute(Held<T> one) {
    T result = null;
    PortFailure failure = null;
    try {
      result = one.task().run(Runnable::run);
    } catch (PortFailure portFailure) {
      failure = portFailure;
    } catch (Exception e) {
      failure =
          new PortFailure(PortFailure.Kind.Unexpected, "TASK_" + one.kind() + "_UNEXPECTED", e);
    } finally {
      running.remove(one.kind());
    }
    if (failure == null) {
      one.listener().succeeded(result);
    } else {
      one.listener().failed(failure);
    }
  }

  @Override
  public boolean isRunning(TaskKind kind) {
    return running.contains(kind);
  }

  @Override
  public void shutdown() {
    shutDown = true;
  }
}
