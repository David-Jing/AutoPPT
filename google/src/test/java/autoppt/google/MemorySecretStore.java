package autoppt.google;

import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import java.util.Optional;

/** secrets.json in memory (contract C8). */
final class MemorySecretStore implements SecretStore {

  static final SetupKeys KEYS =
      new SetupKeys("client-1.apps", "client-secret-xyz", "esv-key-1", "library-token-1", "o/r");

  private Secrets secrets = new Secrets(KEYS, Optional.empty());

  MemorySecretStore withRefreshToken(String token) {
    secrets = new Secrets(KEYS, Optional.of(token));
    return this;
  }

  synchronized Optional<String> refreshToken() {
    return secrets.googleRefreshToken();
  }

  @Override
  public synchronized Optional<Secrets> load() {
    return Optional.of(secrets);
  }

  @Override
  public synchronized void saveKeys(SetupKeys keys) {
    secrets = new Secrets(keys, secrets.googleRefreshToken());
  }

  @Override
  public synchronized void saveRefreshToken(String refreshToken) {
    secrets = new Secrets(secrets.keys(), Optional.of(refreshToken));
  }

  @Override
  public synchronized void removeRefreshToken() {
    secrets = new Secrets(secrets.keys(), Optional.empty());
  }
}
