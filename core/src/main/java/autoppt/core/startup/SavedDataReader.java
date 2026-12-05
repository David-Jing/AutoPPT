package autoppt.core.startup;

/**
 * Reads what is saved on this computer; implemented in app from SecretStore, UserSettings and the
 * cache.
 */
@FunctionalInterface
public interface SavedDataReader {
  /** What is saved now: the keys, the name, the sign-in and whether the cache is complete. */
  SavedData read();
}
