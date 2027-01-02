package autoppt.core.secrets;

import java.io.IOException;
import java.util.Optional;

/**
 * The only writer of secrets.json. Every value it loads or saves is given to the Redactor first.
 * The file carries no version number.
 */
public interface SecretStore {

  /** The saved secrets, or empty when secrets.json is missing or unreadable. */
  Optional<Secrets> load();

  /** Saves the five setup keys, keeping a saved refresh token. */
  void saveKeys(SetupKeys keys) throws IOException;

  /** Saves the Google refresh token; the keys must already be saved. */
  void saveRefreshToken(String refreshToken) throws IOException;

  /** Removes the Google refresh token (sign-out). */
  void removeRefreshToken() throws IOException;
}
