package autoppt.app;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UiText;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.testing.U2;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

@U2
class SingleInstanceGuardTest {

  @TempDir Path dir;

  private final PlatformPermissions permissions = PlatformPermissions.forThisSystem();
  private final SingleInstanceGuard guard = new SingleInstanceGuard(permissions);

  private Path lockFile() {
    return dir.resolve("autoppt.lock");
  }

  @Test
  void theFirstCopyCreatesTheLockFileAndHoldsTheLock() throws Exception {
    Optional<SingleInstanceGuard.Held> held = guard.tryAcquire(lockFile());

    assertThat(held).isPresent();
    assertThat(held.get().isValid()).isTrue();
    assertThat(lockFile()).exists();
    held.get().close();
  }

  @Test
  @EnabledOnOs({OS.MAC, OS.LINUX})
  void theLockFileIsCreatedOwnerOnly() throws Exception {
    try (SingleInstanceGuard.Held held = guard.tryAcquire(lockFile()).orElseThrow()) {
      assertThat(java.nio.file.Files.getPosixFilePermissions(lockFile()))
          .isEqualTo(java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
      assertThat(held.isValid()).isTrue();
    }
  }

  @Test
  void aSecondTryWhileTheLockIsHeldIsRefusedAndWorksAgainAfterRelease() throws Exception {
    SingleInstanceGuard.Held first = guard.tryAcquire(lockFile()).orElseThrow();

    assertThat(new SingleInstanceGuard(permissions).tryAcquire(lockFile())).isEmpty();

    first.close();
    Optional<SingleInstanceGuard.Held> again = guard.tryAcquire(lockFile());
    assertThat(again).isPresent();
    again.get().close();
  }

  @Test
  void aLockFileLeftByACrashDoesNotBlockTheNextLaunch() throws Exception {
    Files.writeString(lockFile(), "");

    Optional<SingleInstanceGuard.Held> held = guard.tryAcquire(lockFile());

    assertThat(held).isPresent();
    held.get().close();
  }

  @Test
  void anotherProcessIsRefusedWhileThisOneHoldsTheLockAndTheMessageIsPlain() throws Exception {
    assertThat(probeExitCode()).isEqualTo(LockProbe.GOT_IT);

    try (SingleInstanceGuard.Held held = guard.tryAcquire(lockFile()).orElseThrow()) {
      assertThat(probeExitCode()).isEqualTo(LockProbe.REFUSED);
      assertThat(held.isValid()).isTrue();
    }
    assertThat(new UiText().get("alreadyOpen.message")).isEqualTo("AutoPPT is already open.");
  }

  private int probeExitCode() throws Exception {
    String java =
        ProcessHandle.current()
            .info()
            .command()
            .orElse(
                Path.of(System.getProperty("java.home")).resolve("bin").resolve("java").toString());
    Process process =
        new ProcessBuilder(
                List.of(
                    java,
                    "-cp",
                    System.getProperty("java.class.path"),
                    LockProbe.class.getName(),
                    lockFile().toString()))
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start();
    if (!process.waitFor(30, TimeUnit.SECONDS)) {
      process.destroyForcibly();
      throw new AssertionError("the lock probe did not finish");
    }
    return process.exitValue();
  }
}
