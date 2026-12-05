package autoppt.core.files;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Every file and folder the app writes in the app-data folder (security-design S1,
 * performance-design D7): owner-only folders, and atomic writes through an owner-only temporary
 * file in the same folder that is forced to disk and then moved over the target. A failure at any
 * step removes the temporary file and leaves the old file untouched. Disposable files that are
 * checked before use may skip the force ({@link #writeAtomicallyUnforced}).
 */
public final class PrivateFiles {

  /** The prefix of every temporary file. */
  public static final String TEMP_PREFIX = ".autoppt-tmp-";

  private static final SecureRandom RANDOM = new SecureRandom();

  /**
   * Forces a written temporary file to disk before it is moved over its target. Package-private:
   * production always forces to disk; only the test fixture {@code CountingPrivateFiles} passes
   * another one, and the source guard ({@code PrivateFilesRules}) keeps it that way.
   */
  @FunctionalInterface
  interface Forcer {
    void force(FileChannel channel) throws IOException;
  }

  private static final Forcer TO_DISK = channel -> channel.force(true);

  private final AppDataLocation location;
  private final PlatformPermissions permissions;
  private final Forcer forcer;
  private OwnerOnlyResult worstFolderResult;

  /** Private files under {@code location}, limited to the owner through {@code permissions}. */
  public PrivateFiles(AppDataLocation location, PlatformPermissions permissions) {
    this(location, permissions, TO_DISK);
  }

  /**
   * As {@link #PrivateFiles(AppDataLocation, PlatformPermissions)}, with each forced write going
   * through {@code forcer}. Package-private so production code cannot weaken a durable write; tests
   * reach it through the test fixture {@code CountingPrivateFiles}.
   */
  PrivateFiles(AppDataLocation location, PlatformPermissions permissions, Forcer forcer) {
    this.location = location;
    this.permissions = permissions;
    this.forcer = Objects.requireNonNull(forcer, "forcer");
  }

  /**
   * Creates the app-data folder and its library and logs folders, owner-only, and returns the worst
   * result of the three. The worst result of every folder made so far is also kept for the support
   * details (review S-08).
   */
  public OwnerOnlyResult createFolders() throws IOException {
    OwnerOnlyResult result = ownerOnly(location.root());
    result = result.worst(ownerOnly(location.libraryFolder()));
    return result.worst(ownerOnly(location.logsFolder()));
  }

  /** Creates an owner-only folder inside the app-data folder. */
  public OwnerOnlyResult ownerOnlyFolder(Path folder) throws IOException {
    return ownerOnly(requireInside(folder));
  }

  /**
   * The worst owner-only result of every folder made through this object, or empty before any. For
   * U4's support details.
   */
  public synchronized Optional<OwnerOnlyResult> folderResult() {
    return Optional.ofNullable(worstFolderResult);
  }

  private OwnerOnlyResult ownerOnly(Path folder) throws IOException {
    OwnerOnlyResult result = permissions.ownerOnlyFolder(folder);
    synchronized (this) {
      worstFolderResult = worstFolderResult == null ? result : worstFolderResult.worst(result);
    }
    return result;
  }

  /** Replaces the target with the content in one step; the old file survives any failure. */
  public void writeAtomically(Path target, byte[] content) throws IOException {
    write(target, content, true);
  }

  /**
   * As {@link #writeAtomically}, owner-only and moved over the target in one step, but not forced
   * to disk: after a power loss the file can hold old, partial or no content. Only for disposable
   * files whose content the caller checks before it trusts them, such as the library's staged
   * files, which are checked by SHA.
   */
  public void writeAtomicallyUnforced(Path target, byte[] content) throws IOException {
    write(target, content, false);
  }

  private void write(Path target, byte[] content, boolean toDisk) throws IOException {
    Path folder = requireInside(target).getParent();
    Path temporary = folder.resolve(TEMP_PREFIX + HexFormat.of().formatHex(randomBytes()));
    try {
      permissions.createOwnerOnlyFile(temporary);
      try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
        ByteBuffer buffer = ByteBuffer.wrap(content);
        while (buffer.hasRemaining()) {
          channel.write(buffer);
        }
        if (toDisk) {
          forcer.force(channel);
        }
      }
      Files.move(
          temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } catch (AtomicMoveNotSupportedException e) {
      Files.deleteIfExists(temporary);
      throw new IOException("the file system cannot replace a file in one step", e);
    } catch (IOException | RuntimeException e) {
      Files.deleteIfExists(temporary);
      throw e;
    }
  }

  /**
   * Deletes every stale temporary file in the app-data folder and its sub-folders. Run at start
   * only after the single-copy lock is taken, so a second launch never deletes a live file.
   */
  public int cleanStaleTemporaryFiles() throws IOException {
    if (!Files.isDirectory(location.root())) {
      return 0;
    }
    List<Path> stale;
    try (Stream<Path> paths = Files.walk(location.root())) {
      stale = paths.filter(p -> p.getFileName().toString().startsWith(TEMP_PREFIX)).toList();
    }
    for (Path path : stale) {
      Files.deleteIfExists(path);
    }
    return stale.size();
  }

  private Path requireInside(Path path) {
    Path normal = path.toAbsolutePath().normalize();
    if (!normal.startsWith(location.root())) {
      throw new IllegalArgumentException("not inside the app-data folder");
    }
    return normal;
  }

  private static byte[] randomBytes() {
    byte[] bytes = new byte[8];
    RANDOM.nextBytes(bytes);
    return bytes;
  }
}
