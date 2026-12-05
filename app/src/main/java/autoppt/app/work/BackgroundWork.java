package autoppt.app.work;

import autoppt.core.ports.PortFailure;

/**
 * Runs every port call and every other slow task off the Swing thread (performance-design D1,
 * contract C1: a port call blocks its thread and is never made on the Swing thread). Each task runs
 * on its own virtual thread; its result, its failure and every event it sends with {@link
 * TaskContext#toUi} reach the view model on the UI thread. At most one task of each {@link
 * TaskKind} runs at once.
 */
public interface BackgroundWork {

  /** One task. It may block; it never runs on the UI thread. */
  @FunctionalInterface
  interface Task<T> {
    T run(TaskContext context) throws Exception;
  }

  /** What a running task may use. */
  @FunctionalInterface
  interface TaskContext {
    /** Moves an event, for example a progress step, to the UI thread. */
    void toUi(Runnable event);
  }

  /** Receives the end of a task, on the UI thread. */
  interface TaskListener<T> {
    void succeeded(T result);

    /**
     * The task's own {@link PortFailure}, unchanged, or {@code Unexpected} with the code {@code
     * TASK_<KIND>_UNEXPECTED} for any other exception, which is also logged safely.
     */
    void failed(PortFailure failure);

    /** A listener that ignores the end; for tasks whose events all go through {@code toUi}. */
    static <T> TaskListener<T> ignoring() {
      return new TaskListener<>() {
        @Override
        public void succeeded(T result) {}

        @Override
        public void failed(PortFailure failure) {}
      };
    }
  }

  /**
   * Starts the task unless one of the same kind is running.
   *
   * @return false when it was refused because a task of that kind is running
   */
  <T> boolean run(TaskKind kind, Task<T> task, TaskListener<T> listener);

  /** True while a task of the kind runs. */
  boolean isRunning(TaskKind kind);

  /** Interrupts every running task; called when the app quits. */
  void shutdown();
}
