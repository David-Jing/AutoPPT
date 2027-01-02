package autoppt.core.ports;

/** Implemented in google (HttpsConnectivityProbe). Used by ConnectionMonitor and Startup. */
public interface ConnectivityProbe {
  /**
   * One HTTPS request to a Google endpoint, within the start-up short limit {@link
   * autoppt.core.startup.StartupTimeLimit#SHORT_CALL}. Returns false on no answer, a timeout, a
   * captive portal or a blocked network. Never throws a PortFailure: it answers yes or no.
   */
  boolean isConnected();
}
