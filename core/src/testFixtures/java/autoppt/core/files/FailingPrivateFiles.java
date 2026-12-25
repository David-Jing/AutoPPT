package autoppt.core.files;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Test only: a {@link PrivateFiles} whose forced writes can be made to fail, as a full disk would,
 * after the temporary file is written and before it replaces the target, so the old file stays. It
 * lives in the test fixtures, in the same package, to reach the package-private constructor that
 * takes a forcer. Production code must never use it. Added 2026-12-25, u4-service-builder
 * code-generation, Step 15.
 */
public final class FailingPrivateFiles {

  private final PrivateFiles files;
  private final AtomicBoolean failing;

  private FailingPrivateFiles(PrivateFiles files, AtomicBoolean failing) {
    this.files = files;
    this.failing = failing;
  }

  /** Private files under {@code location}, as {@link PrivateFiles}, whose writes can fail. */
  public static FailingPrivateFiles at(AppDataLocation location, PlatformPermissions permissions) {
    AtomicBoolean failing = new AtomicBoolean();
    PrivateFiles files =
        new PrivateFiles(
            location,
            permissions,
            channel -> {
              if (failing.get()) {
                throw new IOException("disk full");
              }
              channel.force(true);
            });
    return new FailingPrivateFiles(files, failing);
  }

  public PrivateFiles files() {
    return files;
  }

  /** Every forced write fails until set back to false. */
  public void failWrites(boolean fail) {
    failing.set(fail);
  }
}
