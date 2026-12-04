package autoppt.core.startup;

/**
 * Reads what is saved on this computer; implemented in app from SecretStore, UserSettings and the
 * cache.
 */
@FunctionalInterface
public interface SavedDataReader {
  SavedData read();
}
