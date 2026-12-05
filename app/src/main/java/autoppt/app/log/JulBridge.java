package autoppt.app.log;

import org.slf4j.bridge.SLF4JBridgeHandler;

/**
 * Sends {@code java.util.logging} into the same redacted log file (security-design S3): the JDK's
 * own console handler is removed first, then the bridge is installed. The levels stay in step
 * through the {@code LevelChangePropagator} that {@link AutoPptLogConfigurator} adds.
 */
public final class JulBridge {

  private JulBridge() {}

  /** Removes the console handler of the JUL root logger and installs the bridge, once. */
  public static synchronized void install() {
    SLF4JBridgeHandler.removeHandlersForRootLogger();
    SLF4JBridgeHandler.install();
  }
}
