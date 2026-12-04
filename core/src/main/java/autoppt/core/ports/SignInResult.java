package autoppt.core.ports;

/** The normal results of {@link GoogleAuthPort#signIn()}. Cancelling is a result, not a failure. */
public enum SignInResult {
  SIGNED_IN,
  CANCELLED
}
