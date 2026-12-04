package autoppt.core.secrets;

import java.util.Objects;

/**
 * The five values of the setup file (contract C8). {@link #toString()} leaves the values out so
 * they never reach a log line.
 */
public record SetupKeys(
    String googleClientId,
    String googleClientSecret,
    String esvKey,
    String libraryToken,
    String libraryRepository) {
  public SetupKeys {
    requireValue(googleClientId, "googleClientId");
    requireValue(googleClientSecret, "googleClientSecret");
    requireValue(esvKey, "esvKey");
    requireValue(libraryToken, "libraryToken");
    requireValue(libraryRepository, "libraryRepository");
  }

  private static void requireValue(String value, String name) {
    Objects.requireNonNull(value, name);
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " is empty");
    }
  }

  @Override
  public String toString() {
    return "SetupKeys[[removed]]";
  }
}
