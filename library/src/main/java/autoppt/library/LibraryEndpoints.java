package autoppt.library;

import java.net.URI;
import java.util.Objects;

/**
 * The fixed addresses of the shared library's file service (security-design S5: each adapter has
 * its fixed base address and no address comes from user input). Production binds only {@link
 * #production()}; tests point both at in-process fake servers.
 *
 * @param api the root of the file service's API, ending in {@code /}
 * @param archiveOrigin the only origin (scheme, host and port) the full download's redirect may
 *     lead to; the redirect is followed by hand and without the {@code Authorization} header
 */
public record LibraryEndpoints(URI api, URI archiveOrigin) {

  public LibraryEndpoints {
    Objects.requireNonNull(api, "api");
    Objects.requireNonNull(archiveOrigin, "archiveOrigin");
    if (!api.toString().endsWith("/")) {
      throw new IllegalArgumentException("api must end with /");
    }
  }

  /** The real addresses: {@code api.github.com} and {@code codeload.github.com} (NFR10.1). */
  public static LibraryEndpoints production() {
    return new LibraryEndpoints(
        URI.create("https://api.github.com/"), URI.create("https://codeload.github.com"));
  }

  /** True when the address has the archive origin's scheme, host and port. */
  boolean isArchiveOrigin(URI address) {
    if (address.getScheme() == null || address.getHost() == null) {
      return false;
    }
    return address.getScheme().equalsIgnoreCase(archiveOrigin.getScheme())
        && address.getHost().equalsIgnoreCase(archiveOrigin.getHost())
        && port(address) == port(archiveOrigin);
  }

  private static int port(URI address) {
    if (address.getPort() != -1) {
      return address.getPort();
    }
    return "https".equalsIgnoreCase(address.getScheme()) ? 443 : 80;
  }
}
