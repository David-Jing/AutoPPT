package autoppt.app;

import autoppt.core.files.PlatformPermissions;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.Optional;

/**
 * Only one copy of the app runs (functional-spec R1, W1 step 1; performance-design D7). The lock is
 * an operating-system file lock ({@link FileChannel#tryLock}) on the lock file in the app-data
 * folder, held for the life of the process, so the system releases it when the process ends and a
 * crash never blocks the next launch. The lock file is created owner-only. The second copy shows
 * "AutoPPT is already open" (M8a) and exits without changing the first.
 */
public final class SingleInstanceGuard {

  /** A held lock. Keep it reachable for the life of the process. */
  public static final class Held implements AutoCloseable {
    private final FileChannel channel;
    private final FileLock lock;

    private Held(FileChannel channel, FileLock lock) {
      this.channel = channel;
      this.lock = lock;
    }

    public boolean isValid() {
      return lock.isValid();
    }

    /** Releases the lock; the operating system also does when the process ends. */
    @Override
    public void close() throws IOException {
      try {
        lock.release();
      } finally {
        channel.close();
      }
    }
  }

  private final PlatformPermissions permissions;

  public SingleInstanceGuard(PlatformPermissions permissions) {
    this.permissions = Objects.requireNonNull(permissions, "permissions");
  }

  /**
   * Takes the lock on the file, creating it owner-only if it is missing.
   *
   * @return the held lock, or empty when another copy holds it
   * @throws IOException when the lock file cannot be created or opened
   */
  public Optional<Held> tryAcquire(Path lockFile) throws IOException {
    if (!Files.exists(lockFile)) {
      try {
        permissions.createOwnerOnlyFile(lockFile);
      } catch (FileAlreadyExistsException e) {
        // Another copy made it first; its lock decides.
      }
    }
    FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.WRITE);
    try {
      FileLock lock = channel.tryLock();
      if (lock == null) {
        channel.close();
        return Optional.empty();
      }
      return Optional.of(new Held(channel, lock));
    } catch (OverlappingFileLockException e) {
      // This process already holds it: a second copy inside one process is refused the same way.
      channel.close();
      return Optional.empty();
    } catch (IOException | RuntimeException e) {
      channel.close();
      throw e;
    }
  }
}
