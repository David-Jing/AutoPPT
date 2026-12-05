package autoppt.core.ports;

/**
 * The normal results of {@link GoogleAuthPort#signIn()} (contract C1). Cancelling is a result, not
 * a failure.
 */
public enum SignInResult {
  /** Signed in with every requested access; the refresh token is saved. */
  SIGNED_IN,
  /** The user refused or cancelled, {@link GoogleAuthPort#cancelSignIn()} ran, or time ran out. */
  CANCELLED,
  /**
   * Google granted the sign-in without the presentations or drive access; nothing is saved (added
   * 2026-12-05, review S-02).
   */
  MISSING_ACCESS
}
