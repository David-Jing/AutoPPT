package autoppt.google;

import autoppt.core.ports.PortFailure;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import java.util.Optional;

/** secrets.json in memory; it can act as a file written by a newer app (contract C8). */
final class MemorySecretStore implements SecretStore {

  static final SetupKeys KEYS =
      new SetupKeys("client-1.apps", "client-secret-xyz", "esv-key-1", "library-token-1", "o/r");

  private Secrets secrets = new Secrets(KEYS, Optional.empty());
  private boolean tooNew;

  MemorySecretStore withRefreshToken(String token) {
    secrets = new Secrets(KEYS, Optional.of(token));
    return this;
  }

  MemorySecretStore writtenByANewerApp() {
    tooNew = true;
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
  public synchronized void saveKeys(SetupKeys keys) throws PortFailure {
    refuseIfTooNew();
    secrets = new Secrets(keys, secrets.googleRefreshToken());
  }

  @Override
  public synchronized void saveRefreshToken(String refreshToken) throws PortFailure {
    refuseIfTooNew();
    secrets = new Secrets(secrets.keys(), Optional.of(refreshToken));
  }

  @Override
  public synchronized void removeRefreshToken() throws PortFailure {
    refuseIfTooNew();
    secrets = new Secrets(secrets.keys(), Optional.empty());
  }

  private void refuseIfTooNew() throws PortFailure {
    if (tooNew) {
      throw new PortFailure(PortFailure.Kind.NeedsAppUpdate, "SECRETS_TOO_NEW");
    }
  }
}
