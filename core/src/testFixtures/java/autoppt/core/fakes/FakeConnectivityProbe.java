package autoppt.core.fakes;

import autoppt.core.ports.ConnectivityProbe;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicInteger;

/** A probe that answers what the test says; it never throws (contract C1). */
public final class FakeConnectivityProbe implements ConnectivityProbe {

  private final Deque<Boolean> answers = new ArrayDeque<>();
  private final AtomicInteger calls = new AtomicInteger();
  private volatile boolean connected = true;

  /** Every later answer, after any queued ones. */
  public FakeConnectivityProbe connected(boolean value) {
    connected = value;
    return this;
  }

  /** Queues answers for the next calls. */
  public synchronized FakeConnectivityProbe thenAnswer(boolean... values) {
    for (boolean value : values) {
      answers.addLast(value);
    }
    return this;
  }

  public int calls() {
    return calls.get();
  }

  @Override
  public synchronized boolean isConnected() {
    calls.incrementAndGet();
    return answers.isEmpty() ? connected : answers.removeFirst();
  }
}
