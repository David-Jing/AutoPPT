package autoppt.core.files;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Test only: a {@link PrivateFiles} whose forced writes are counted. Each forced write is still
 * forced to disk; only the count is added. It lives in the test fixtures, in the same package, to
 * reach the package-private constructor that takes a forcer. Production code must never use it; the
 * source guard ({@code PrivateFilesRules} in {@code app}) fails if it does.
 */
public final class CountingPrivateFiles {

  private final PrivateFiles files;
  private final AtomicInteger forcedWrites;

  private CountingPrivateFiles(PrivateFiles files, AtomicInteger forcedWrites) {
    this.files = files;
    this.forcedWrites = forcedWrites;
  }

  /** Private files under {@code location}, as {@link PrivateFiles}, with forced writes counted. */
  public static CountingPrivateFiles at(AppDataLocation location, PlatformPermissions permissions) {
    AtomicInteger forced = new AtomicInteger();
    PrivateFiles files =
        new PrivateFiles(
            location,
            permissions,
            channel -> {
              forced.incrementAndGet();
              channel.force(true);
            });
    return new CountingPrivateFiles(files, forced);
  }

  /** The private files whose forced writes are counted. */
  public PrivateFiles files() {
    return files;
  }

  /** The number of forced writes so far; a test may reset it with {@code set(0)}. */
  public AtomicInteger forcedWrites() {
    return forcedWrites;
  }
}
