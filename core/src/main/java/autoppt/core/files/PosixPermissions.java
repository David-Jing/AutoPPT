package autoppt.core.files;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;

/** Owner-only folders ({@code rwx------}) and files ({@code rw-------}) on macOS (S1). */
public final class PosixPermissions implements PlatformPermissions {

  static final Set<PosixFilePermission> FOLDER = PosixFilePermissions.fromString("rwx------");
  static final Set<PosixFilePermission> FILE = PosixFilePermissions.fromString("rw-------");

  @Override
  public OwnerOnlyResult ownerOnlyFolder(Path folder) throws IOException {
    if (!Files.isDirectory(folder)) {
      Path parent = folder.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      Files.createDirectory(folder, PosixFilePermissions.asFileAttribute(FOLDER));
    }
    // A failure to set the mode throws, so a folder that returns is always limited.
    Files.setPosixFilePermissions(folder, FOLDER);
    return OwnerOnlyResult.LIMITED;
  }

  @Override
  public void createOwnerOnlyFile(Path file) throws IOException {
    Files.createFile(file, PosixFilePermissions.asFileAttribute(FILE));
    // The process umask can only remove bits, so set them explicitly as well.
    Files.setPosixFilePermissions(file, FILE);
  }

  @Override
  public boolean isOwnerOnly(Path path) throws IOException {
    Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(path);
    return permissions.stream()
        .noneMatch(p -> p.name().startsWith("GROUP") || p.name().startsWith("OTHERS"));
  }
}
