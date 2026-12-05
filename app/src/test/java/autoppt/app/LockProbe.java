package autoppt.app;

import autoppt.core.files.PlatformPermissions;
import java.nio.file.Path;

/**
 * A second process for {@link SingleInstanceGuardTest}: it tries the lock on the file it is given
 * and exits 0 when it got it, 3 when another process holds it, and 4 on an error. It prints
 * nothing.
 */
public final class LockProbe {

  static final int GOT_IT = 0;
  static final int REFUSED = 3;
  static final int FAILED = 4;

  private LockProbe() {}

  public static void main(String[] args) {
    try {
      boolean got =
          new SingleInstanceGuard(PlatformPermissions.forThisSystem())
              .tryAcquire(Path.of(args[0]))
              .isPresent();
      System.exit(got ? GOT_IT : REFUSED);
    } catch (Exception e) {
      System.exit(FAILED);
    }
  }
}
