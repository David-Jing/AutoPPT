package autoppt.core.ports;

import autoppt.core.model.AccessToken;

/**
 * Implemented in google (GoogleAuth). Used by the wizard and by the other google implementations.
 */
public interface GoogleAuthPort {
  /**
   * Opens the system browser and waits for the loopback redirect. Time limit 5 minutes, because it
   * waits on the user. Returns CANCELLED when the user refuses the consent screen (access_denied),
   * when {@link #cancelSignIn()} is called, and when the 5 minutes pass (the caller stays on the
   * sign-in step). After the code exchange it checks the granted scopes: when presentations or
   * drive is missing it saves nothing and returns MISSING_ACCESS. Saves the refresh token through
   * SecretStore only when it returns SIGNED_IN. KeyRejected when the token endpoint answers
   * invalid_client, unauthorized_client or deleted_client (FR2.7). (Changed 2026-12-05, reviews
   * S-01 and S-02.)
   */
  SignInResult signIn() throws PortFailure;

  /**
   * Ends a waiting {@link #signIn()} as CANCELLED and stops the loopback server. Local only; does
   * nothing when no sign-in is waiting. (Added 2026-12-05, review S-01.)
   */
  void cancelSignIn();

  /**
   * An access token that is valid now. SignInExpired when the refresh token no longer works
   * (invalid_grant). KeyRejected when the token endpoint answers invalid_client,
   * unauthorized_client or deleted_client. Time limit 30 s.
   */
  AccessToken accessToken() throws PortFailure;

  /** Removes the refresh token through SecretStore (FR14.2). Local only. */
  void signOut();
}
