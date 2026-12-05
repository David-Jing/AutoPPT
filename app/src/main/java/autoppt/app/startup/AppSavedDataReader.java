package autoppt.app.startup;

import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.settings.UserSettings;
import autoppt.core.startup.SavedData;
import autoppt.core.startup.SavedDataReader;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * What is saved on this computer (functional-spec R7, R8): a readable secrets.json with all five
 * keys, a saved name, a Google refresh token, and a library cache with its marker. Local reads
 * only; called inside background tasks.
 */
public final class AppSavedDataReader implements SavedDataReader {

  private final SecretStore secrets;
  private final UserSettings settings;
  private final BooleanSupplier cacheComplete;

  public AppSavedDataReader(
      SecretStore secrets, UserSettings settings, BooleanSupplier cacheComplete) {
    this.secrets = secrets;
    this.settings = settings;
    this.cacheComplete = cacheComplete;
  }

  @Override
  public SavedData read() {
    Optional<Secrets> saved = secrets.load();
    return new SavedData(
        saved.isPresent(),
        settings.name().isPresent(),
        saved.flatMap(Secrets::googleRefreshToken).isPresent(),
        cacheComplete.getAsBoolean());
  }
}
