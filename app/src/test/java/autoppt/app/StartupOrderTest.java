package autoppt.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.log.RedactorHolder;
import autoppt.core.testing.U2;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.helpers.NOPLogger;

/** R8-01: the owner-only folders exist before any logger or logging handler is made. */
@U2
class StartupOrderTest {

  @TempDir Path dir;

  private final List<String> steps = new ArrayList<>();

  @AfterEach
  void clearRedactor() {
    RedactorHolder.clearForTests();
  }

  private AppDataLocation location() {
    return AppDataLocation.at(dir.resolve("AutoPPT"));
  }

  /** A logger factory that records each call and what the logs folder looked like at that time. */
  private Function<String, Logger> recordingLoggers(AppDataLocation location) {
    return name -> {
      steps.add("logger " + name + " logsFolder=" + describe(location.logsFolder()));
      return NOPLogger.NOP_LOGGER;
    };
  }

  private static String describe(Path folder) {
    if (!Files.isDirectory(folder)) {
      return "missing";
    }
    try {
      return PosixFilePermissions.toString(Files.getPosixFilePermissions(folder));
    } catch (UnsupportedOperationException e) {
      return "present";
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Test
  @EnabledOnOs({OS.MAC, OS.LINUX})
  void theLogsFolderIsOwnerOnlyBeforeTheFirstLoggerIsMade() throws Exception {
    AppDataLocation location = location();
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    Redactor redactor = new Redactor();

    Logger log =
        StartupOrder.prepare(
            redactor, files, recordingLoggers(location), handler -> steps.add("handler"));

    assertThat(log).isNotNull();
    assertThat(RedactorHolder.get()).isSameAs(redactor);
    assertThat(steps)
        .containsExactly(
            "logger autoppt.app.uncaught logsFolder=rwx------",
            "handler",
            "logger autoppt.app.Main logsFolder=rwx------");
    assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(location.logsFolder())))
        .isEqualTo("rwx------");
    assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(location.root())))
        .isEqualTo("rwx------");
  }

  @Test
  void whenTheFoldersCannotBeMadeNoLoggerAndNoLoggingHandlerIsMade() throws Exception {
    // A plain file where the app-data folder should be: the folders cannot be made.
    Files.writeString(dir.resolve("AutoPPT"), "");
    AppDataLocation location = location();
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());

    assertThatThrownBy(
            () ->
                StartupOrder.prepare(
                    new Redactor(), files, recordingLoggers(location), h -> steps.add("handler")))
        .isInstanceOf(IOException.class);
    assertThat(steps).isEmpty();
  }

  @Test
  void theRedactorIsSetBeforeTheFoldersAreMade() throws Exception {
    Files.writeString(dir.resolve("AutoPPT"), "");
    Redactor redactor = new Redactor();
    PrivateFiles files = new PrivateFiles(location(), PlatformPermissions.forThisSystem());

    assertThatThrownBy(
            () -> StartupOrder.prepare(redactor, files, recordingLoggers(location()), h -> {}))
        .isInstanceOf(IOException.class);
    assertThat(RedactorHolder.get()).isSameAs(redactor);
  }
}
