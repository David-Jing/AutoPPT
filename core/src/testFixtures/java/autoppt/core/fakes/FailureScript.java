package autoppt.core.fakes;

import autoppt.core.ports.PortFailure;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The failures a fake throws on its next calls, in order. A fake with no failure left answers
 * normally; {@link #failAlways} makes every call fail.
 */
public final class FailureScript {

  private final Deque<PortFailure> next = new ArrayDeque<>();
  private PortFailure always;

  /** The next call fails with this failure; later calls answer normally. */
  public synchronized FailureScript failNext(PortFailure failure) {
    next.addLast(failure);
    return this;
  }

  /** The next call fails with this kind. */
  public FailureScript failNext(PortFailure.Kind kind) {
    return failNext(PortFailure.of(kind));
  }

  /** Every call fails with this kind until {@link #clear()}. */
  public synchronized FailureScript failAlways(PortFailure.Kind kind) {
    always = PortFailure.of(kind);
    return this;
  }

  /** Every call answers normally again. */
  public synchronized void clear() {
    next.clear();
    always = null;
  }

  /** Throws the scripted failure for this call, if any. */
  public synchronized void throwIfScripted() throws PortFailure {
    if (!next.isEmpty()) {
      throw next.removeFirst();
    }
    if (always != null) {
      throw always;
    }
  }
}
