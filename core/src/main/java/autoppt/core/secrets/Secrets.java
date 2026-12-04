package autoppt.core.secrets;

import java.util.Objects;
import java.util.Optional;

/**
 * What secrets.json holds (contract C8): the setup keys and the Google refresh token once signed
 * in.
 */
public record Secrets(SetupKeys keys, Optional<String> googleRefreshToken) {
  public Secrets {
    Objects.requireNonNull(keys, "keys");
    Objects.requireNonNull(googleRefreshToken, "googleRefreshToken");
  }

  @Override
  public String toString() {
    return "Secrets[[removed]]";
  }
}
