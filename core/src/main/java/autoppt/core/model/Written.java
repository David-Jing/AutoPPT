package autoppt.core.model;

import java.util.Arrays;
import java.util.Objects;

/**
 * A file just written to the shared library: the exact bytes sent and the version the shared
 * library returned, so this computer's copy can take them without a request. The bytes must be
 * exactly those sent: the cache checks each file against its Git blob SHA, and one mismatch makes
 * the whole cache count as not complete.
 *
 * @param path the path in the library, for example "hymns/amazing-grace.md"
 * @param content the bytes sent; copied in and out
 * @param sha the version of the file in the shared library
 */
public record Written(String path, byte[] content, String sha) {
  public Written {
    Objects.requireNonNull(path, "path");
    content = content.clone();
    Objects.requireNonNull(sha, "sha");
  }

  @Override
  public byte[] content() {
    return content.clone();
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof Written written
        && path.equals(written.path)
        && sha.equals(written.sha)
        && Arrays.equals(content, written.content);
  }

  @Override
  public int hashCode() {
    return Objects.hash(path, sha, Arrays.hashCode(content));
  }

  /** The bytes hold lyrics, so only their number is shown. */
  @Override
  public String toString() {
    return "Written[path=" + path + ", content=" + content.length + " bytes, sha=" + sha + "]";
  }
}
