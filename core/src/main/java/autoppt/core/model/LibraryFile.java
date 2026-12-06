package autoppt.core.model;

import java.util.Objects;

/**
 * One cached file of the shared library (contract C5).
 *
 * @param path the path in the library, for example "config/app.yaml"
 * @param sha the version of the file
 * @param schemaVersion the file's {@code schemaVersion}
 * @param content the file's UTF-8 text
 */
public record LibraryFile(String path, String sha, int schemaVersion, String content) {
  public LibraryFile {
    Objects.requireNonNull(path, "path");
    Objects.requireNonNull(sha, "sha");
    Objects.requireNonNull(content, "content");
  }
}
