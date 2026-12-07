package autoppt.core.secrets;

import java.io.IOException;
import java.util.Optional;

/**
 * The only writer of secrets.json (contract C8, NFR9.3). Every value it loads or saves is given to
 * the Redactor first. The file carries no version number (changed 2026-12-06, S11).
 */
public interface SecretStore {

  /** The saved secrets, or empty when secrets.json is missing or unreadable. */
  Optional<Secrets> load();

  /** Saves the five setup keys, keeping a saved refresh token. */
  void saveKeys(SetupKeys keys) throws IOException;

  /** Saves the Google refresh token; the keys must already be saved. */
  void saveRefreshToken(String refreshToken) throws IOException;

  /** Removes the Google refresh token (sign-out, W7). */
  void removeRefreshToken() throws IOException;
}
