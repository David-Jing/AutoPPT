package autoppt.app.main;

import autoppt.core.service.ServiceSnapshot;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

/**
 * The undo and redo steps of the service: copies of it, in memory only, never saved. At most
 * {@value #LIMIT} steps are kept; the oldest goes first. Used on the Swing thread only, and only by
 * the main window's view model. Added 2026-12-25, u4-service-builder code-generation, Step 20
 * feedback. A run of typing is ended on request, and canUndo and canRedo, which only tests used,
 * are gone (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
 */
final class UndoHistory {

  static final int LIMIT = 50;

  /** The service before each step, the latest first. */
  private final Deque<ServiceSnapshot> undo = new ArrayDeque<>();

  /** The service before each undo, the latest first. */
  private final Deque<ServiceSnapshot> redo = new ArrayDeque<>();

  /**
   * The edit key of the last change recorded; empty after an undo, a redo or the end of a run.
   * Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  private Optional<String> lastKey = Optional.empty();

  /**
   * Keeps {@code before}, the service as it was before a change just made, and forgets what could
   * be redone. Changes one after the other with the same edit key, such as typing in one field, are
   * one step, which keeps the service from before the first of them, until {@link #endRun}.
   * (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.)
   */
  void record(ServiceSnapshot before, Optional<String> editKey) {
    redo.clear();
    boolean sameRun = editKey.isPresent() && editKey.equals(lastKey);
    lastKey = editKey;
    if (sameRun || before.equals(undo.peek())) {
      return;
    }
    undo.push(before);
    if (undo.size() > LIMIT) {
      undo.removeLast();
    }
  }

  /**
   * The next change is a step of its own, whatever its key, so typing on two visits to a field is
   * never one step. Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  void endRun() {
    lastKey = Optional.empty();
  }

  /**
   * The service to go back to, keeping {@code current} for redo; empty when there is nothing to
   * undo. A step that would change nothing (text typed and deleted again) is passed over.
   */
  Optional<ServiceSnapshot> undo(ServiceSnapshot current) {
    lastKey = Optional.empty();
    while (current.equals(undo.peek())) {
      undo.pop();
    }
    ServiceSnapshot back = undo.poll();
    if (back != null) {
      redo.push(current);
    }
    return Optional.ofNullable(back);
  }

  /** The service the last undo left, keeping {@code current} for undo; empty when there is none. */
  Optional<ServiceSnapshot> redo(ServiceSnapshot current) {
    lastKey = Optional.empty();
    ServiceSnapshot again = redo.poll();
    if (again != null) {
      undo.push(current);
    }
    return Optional.ofNullable(again);
  }

  void clear() {
    undo.clear();
    redo.clear();
    lastKey = Optional.empty();
  }
}
