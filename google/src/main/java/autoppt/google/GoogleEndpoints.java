package autoppt.google;

import java.net.URI;
import java.util.Objects;

/**
 * The fixed Google addresses (security-design S5: each adapter has its fixed base address and no
 * address comes from user input). Production binds only {@link #production()}; tests point every
 * address at an in-process fake server.
 *
 * @param authorization the consent page the browser opens
 * @param token the token endpoint for the code exchange and the refresh
 * @param slidesRoot the root of the Slides API
 * @param driveRoot the root of the Drive API (the client adds {@code drive/v3/})
 * @param connectivity the endpoint the connectivity probe asks, which answers 204
 */
public record GoogleEndpoints(
    URI authorization, URI token, URI slidesRoot, URI driveRoot, URI connectivity) {

  public GoogleEndpoints {
    Objects.requireNonNull(authorization, "authorization");
    Objects.requireNonNull(token, "token");
    Objects.requireNonNull(slidesRoot, "slidesRoot");
    Objects.requireNonNull(driveRoot, "driveRoot");
    Objects.requireNonNull(connectivity, "connectivity");
  }

  /** The real Google addresses. */
  public static GoogleEndpoints production() {
    return new GoogleEndpoints(
        URI.create("https://accounts.google.com/o/oauth2/v2/auth"),
        URI.create("https://oauth2.googleapis.com/token"),
        URI.create("https://slides.googleapis.com/"),
        URI.create("https://www.googleapis.com/"),
        URI.create("https://www.google.com/generate_204"));
  }
}
