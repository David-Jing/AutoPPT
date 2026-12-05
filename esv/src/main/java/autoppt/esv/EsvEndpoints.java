package autoppt.esv;

import java.net.URI;
import java.util.Objects;

/**
 * The fixed address of the ESV passage text service (security-design S5: each adapter has its fixed
 * base address and no address comes from user input). Production binds only {@link #production()};
 * tests point it at an in-process fake server.
 *
 * @param passageText the passage text endpoint; the query is added to it
 */
public record EsvEndpoints(URI passageText) {

  public EsvEndpoints {
    Objects.requireNonNull(passageText, "passageText");
  }

  /** The real ESV address. */
  public static EsvEndpoints production() {
    return new EsvEndpoints(URI.create("https://api.esv.org/v3/passage/text/"));
  }
}
