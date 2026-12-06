package autoppt.core.config;

import autoppt.core.model.LibraryFile;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import java.util.Optional;

/**
 * Where {@link Configuration} reads the configuration files from: the library cache, or the
 * developer's configuration folder ({@link DevConfigFolder}, added 2026-12-05).
 */
@FunctionalInterface
public interface ConfigSource {

  /**
   * The text of the file, or empty when it is not there.
   *
   * @param path the path in the library, for example {@link Configuration#LAYOUT}
   */
  Optional<String> read(String path) throws PortFailure;

  /** The library's cached copy of each file. */
  static ConfigSource library(LibrarySyncPort library) {
    return path -> library.cachedFile(path).map(LibraryFile::content);
  }
}
