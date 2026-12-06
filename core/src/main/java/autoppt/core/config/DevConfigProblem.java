package autoppt.core.config;

/**
 * The developer's configuration folder cannot be used; start-up stops. The message is plain and
 * names the folder and the file, which the developer chose (added 2026-12-05).
 */
public final class DevConfigProblem extends Exception {

  private static final long serialVersionUID = 1L;

  DevConfigProblem(String message) {
    super(message);
  }
}
