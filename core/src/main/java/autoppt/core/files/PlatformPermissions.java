package autoppt.core.files;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Path;

/**
 * Owner-only access for the app's folders and files (security-design S1). One implementation per
 * system family, chosen at start from the file system's attribute views.
 */
public interface PlatformPermissions {

  /**
   * Creates the folder and its parents if needed, and limits it to the current user. Returns
   * whether it was limited, or left with its inherited access (review S-08).
   */
  OwnerOnlyResult ownerOnlyFolder(Path folder) throws IOException;

  /** Creates a new empty file that only the current user can read and write. */
  void createOwnerOnlyFile(Path file) throws IOException;

  /** True when only the current user has access to the path. */
  boolean isOwnerOnly(Path path) throws IOException;

  /** POSIX on macOS, the access-list view on Windows. */
  static PlatformPermissions forThisSystem() {
    if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
      return new PosixPermissions();
    }
    return new WindowsPermissions(new WindowsPermissions.SystemProcessRunner());
  }
}
