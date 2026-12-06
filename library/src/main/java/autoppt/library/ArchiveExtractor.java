package autoppt.library;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.archivers.tar.TarConstants;

/**
 * Reads the library archive the full download fetches (security-design S9, changed 2026-12-06,
 * simplification). Apache Commons Compress reads the gzipped tar, including the pax and GNU long
 * names and the pax global header the file service writes. The archive's single top-level folder is
 * stripped from every name; only regular files whose remaining path is a library file ({@link
 * LibraryPaths#isKept}: under {@code config/} or {@code hymns/}, with no {@code ..}) are kept, and
 * every other entry (links, folders, other files) is skipped. Nothing is written to disk here.
 */
final class ArchiveExtractor {

  private ArchiveExtractor() {}

  /**
   * The kept files by their library path, for example {@code config/app.yaml}.
   *
   * @throws PortFailure {@code Malformed} when the archive cannot be read ({@code
   *     LIBRARY_ARCHIVE_MALFORMED}) or has more than one top-level folder ({@code
   *     LIBRARY_ARCHIVE_LAYOUT})
   */
  static Map<String, byte[]> extract(byte[] gzippedTar) throws PortFailure {
    Map<String, byte[]> kept = new TreeMap<>();
    Set<String> tops = new HashSet<>();
    try (TarArchiveInputStream tar =
        new TarArchiveInputStream(new GZIPInputStream(new ByteArrayInputStream(gzippedTar)))) {
      for (TarArchiveEntry entry; (entry = tar.getNextEntry()) != null; ) {
        String name = entry.getName();
        int slash = name.indexOf('/');
        tops.add(slash < 0 ? name : name.substring(0, slash));
        if (!isRegularFile(entry) || slash < 0) {
          continue;
        }
        String path = name.substring(slash + 1);
        if (LibraryPaths.isKept(path)) {
          kept.put(path, tar.readAllBytes());
        }
      }
    } catch (IOException | RuntimeException e) {
      throw new PortFailure(Kind.Malformed, "LIBRARY_ARCHIVE_MALFORMED", e);
    }
    if (tops.size() != 1) {
      throw new PortFailure(Kind.Malformed, "LIBRARY_ARCHIVE_LAYOUT");
    }
    return kept;
  }

  /**
   * A regular file by its type flag. {@link TarArchiveEntry#isFile()} is not used: it also answers
   * true for a symbolic link.
   */
  private static boolean isRegularFile(TarArchiveEntry entry) {
    byte type = entry.getLinkFlag();
    return type == TarConstants.LF_NORMAL || type == TarConstants.LF_OLDNORM;
  }
}
