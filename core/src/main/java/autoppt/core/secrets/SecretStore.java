package autoppt.core.secrets;

import autoppt.core.ports.PortFailure;
import java.io.IOException;
import java.util.Optional;

/**
 * The only writer of secrets.json (contract C8, NFR9.3). Every value it loads or saves is given to
 * the Redactor first. A secrets.json newer than this app understands is never overwritten: every
 * save refuses it with {@code NeedsAppUpdate}.
 */
public interface SecretStore {

  /** The saved secrets, or empty when secrets.json is missing, unreadable or too new. */
  Optional<Secrets> load();

  /**
   * Saves the five setup keys, keeping a saved refresh token.
   *
   * @throws PortFailure {@code NeedsAppUpdate} when secrets.json was written by a newer app
   */
  void saveKeys(SetupKeys keys) throws IOException, PortFailure;

  /**
   * Saves the Google refresh token; the keys must already be saved.
   *
   * @throws PortFailure {@code NeedsAppUpdate} when secrets.json was written by a newer app
   */
  void saveRefreshToken(String refreshToken) throws IOException, PortFailure;

  /**
   * Removes the Google refresh token (sign-out, W7).
   *
   * @throws PortFailure {@code NeedsAppUpdate} when secrets.json was written by a newer app
   */
  void removeRefreshToken() throws IOException, PortFailure;
}
