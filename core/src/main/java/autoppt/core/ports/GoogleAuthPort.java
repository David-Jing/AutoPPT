package autoppt.core.ports;

import autoppt.core.model.AccessToken;

/**
 * Implemented in google (GoogleAuth). Used by the wizard and by the other google implementations.
 */
public interface GoogleAuthPort {
  /**
   * Opens the system browser and waits for the loopback redirect. Time limit 5 minutes, because it
   * waits on the user. Returns CANCELLED when the user closes or refuses the consent screen, and
   * also when the 5 minutes pass (the caller shows no error and stays on the sign-in step). Saves
   * the refresh token through SecretStore when it returns SIGNED_IN. KeyRejected when the Google
   * client is disabled or deleted (FR2.7).
   */
  SignInResult signIn() throws PortFailure;

  /**
   * An access token that is valid now. SignInExpired when the refresh token no longer works. Time
   * limit 30 s.
   */
  AccessToken accessToken() throws PortFailure;

  /** Removes the refresh token through SecretStore (FR14.2). Local only. */
  void signOut();
}
