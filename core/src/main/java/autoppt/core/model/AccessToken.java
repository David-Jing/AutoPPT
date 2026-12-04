package autoppt.core.model;

import java.time.Instant;
import java.util.Objects;

/**
 * A Google access token (contract C5). The value is given to the Redactor and never logged, so
 * {@link #toString()} leaves it out.
 */
public record AccessToken(String value, Instant expiresAt) {
  public AccessToken {
    Objects.requireNonNull(value, "value");
    Objects.requireNonNull(expiresAt, "expiresAt");
  }

  @Override
  public String toString() {
    return "AccessToken[value=[removed], expiresAt=" + expiresAt + "]";
  }
}
