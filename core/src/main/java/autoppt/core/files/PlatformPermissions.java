package autoppt.core.files;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;

/**
 * Owner-only access for the app's folders and files (security-design S1): folders {@code rwx------}
 * and files {@code rw-------} where the file system has POSIX permissions (macOS). Where it has not
 * (Windows), folders and files are made normally and keep the access they inherit from the profile
 * (Changed 2026-12-06, simplification, HLD D27 and D33).
 */
public final class PlatformPermissions {

  static final Set<PosixFilePermission> FOLDER = PosixFilePermissions.fromString("rwx------");
  static final Set<PosixFilePermission> FILE = PosixFilePermissions.fromString("rw-------");

  private final boolean posix;

  private PlatformPermissions(boolean posix) {
    this.posix = posix;
  }

  /** Permissions for this system, chosen from the file system's attribute views. */
  public static PlatformPermissions forThisSystem() {
    return new PlatformPermissions(
        FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
  }

  /** Creates the folder and its parents if needed, and limits it to the current user. */
  public void ownerOnlyFolder(Path folder) throws IOException {
    if (!posix) {
      Files.createDirectories(folder);
      return;
    }
    if (!Files.isDirectory(folder)) {
      Path parent = folder.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      Files.createDirectory(folder, PosixFilePermissions.asFileAttribute(FOLDER));
    }
    // A failure to set the mode throws, so a folder that returns is always limited.
    Files.setPosixFilePermissions(folder, FOLDER);
  }

  /** Creates a new empty file that only the current user can read and write. */
  public void createOwnerOnlyFile(Path file) throws IOException {
    if (!posix) {
      Files.createFile(file, new FileAttribute<?>[0]);
      return;
    }
    Files.createFile(file, PosixFilePermissions.asFileAttribute(FILE));
    // The process umask can only remove bits, so set them explicitly as well.
    Files.setPosixFilePermissions(file, FILE);
  }
}
