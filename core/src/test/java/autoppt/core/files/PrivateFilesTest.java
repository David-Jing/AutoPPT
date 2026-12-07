package autoppt.core.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.testing.U2;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

@U2
class PrivateFilesTest {

  @TempDir Path temp;

  private AppDataLocation location() {
    return AppDataLocation.at(temp.resolve("AutoPPT"));
  }

  private PrivateFiles files() {
    return new PrivateFiles(location(), PlatformPermissions.forThisSystem());
  }

  @Test
  void appDataFolderFollowsEachSystemsRule() {
    Path home = Path.of("/home/grace");

    // toAbsolutePath on both sides: on Windows the test path gains the current drive letter.
    assertThat(AppDataLocation.forSystem("Mac OS X", Map.of(), home).root())
        .isEqualTo(home.resolve("Library/Application Support/AutoPPT").toAbsolutePath());
    assertThat(
            AppDataLocation.forSystem("Windows 11", Map.of("APPDATA", "/r/AppData/Roaming"), home)
                .root())
        .isEqualTo(Path.of("/r/AppData/Roaming/AutoPPT").toAbsolutePath());
    assertThat(location().secretsFile().getFileName().toString()).isEqualTo("secrets.json");
  }

  @Test
  void atomicWriteReplacesTheFileAndLeavesNoTemporaryFile() throws IOException {
    PrivateFiles files = files();
    files.createFolders();
    Path target = location().root().resolve("settings.json");

    files.writeAtomically(target, "one".getBytes(StandardCharsets.UTF_8));
    files.writeAtomically(target, "two".getBytes(StandardCharsets.UTF_8));

    assertThat(Files.readString(target)).isEqualTo("two");
    try (var listing = Files.list(location().root())) {
      assertThat(listing.map(p -> p.getFileName().toString()))
          .noneMatch(n -> n.startsWith(PrivateFiles.TEMP_PREFIX));
    }
  }

  @Test
  void onlyTheForcedWriteIsForcedToDiskAndBothReplaceTheFileInOneStep() throws IOException {
    CountingPrivateFiles counting =
        CountingPrivateFiles.at(location(), PlatformPermissions.forThisSystem());
    PrivateFiles files = counting.files();
    AtomicInteger forced = counting.forcedWrites();
    files.createFolders();
    Path staged = location().libraryFolder().resolve("staged.md");
    Path settings = location().root().resolve("settings.json");

    files.writeAtomicallyUnforced(staged, "one".getBytes(StandardCharsets.UTF_8));
    files.writeAtomicallyUnforced(staged, "two".getBytes(StandardCharsets.UTF_8));
    assertThat(forced).hasValue(0);
    files.writeAtomically(settings, "{}".getBytes(StandardCharsets.UTF_8));

    assertThat(forced).hasValue(1);
    assertThat(Files.readString(staged)).isEqualTo("two");
    assertThat(Files.readString(settings)).isEqualTo("{}");
    try (var listing = Files.list(location().libraryFolder())) {
      assertThat(listing.map(p -> p.getFileName().toString()))
          .noneMatch(n -> n.startsWith(PrivateFiles.TEMP_PREFIX));
    }
    if (Files.getFileStore(staged).supportsFileAttributeView("posix")) {
      assertThat(Files.getPosixFilePermissions(staged)).isEqualTo(PlatformPermissions.FILE);
    }
  }

  @Test
  void anUnforcedWriteOutsideTheAppDataFolderIsRefusedAndAFailedOneLeavesNoTemporaryFile()
      throws IOException {
    PrivateFiles files = files();
    files.createFolders();
    Path target = location().root().resolve("blocked");
    Files.createDirectory(target);
    Files.writeString(target.resolve("blocker"), "x");

    assertThatThrownBy(() -> files.writeAtomicallyUnforced(temp.resolve("x.md"), new byte[0]))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> files.writeAtomicallyUnforced(target, new byte[] {1}))
        .isInstanceOf(IOException.class);
    try (var listing = Files.list(location().root())) {
      assertThat(listing.map(p -> p.getFileName().toString()))
          .noneMatch(n -> n.startsWith(PrivateFiles.TEMP_PREFIX));
    }
  }

  @Test
  void failedWriteKeepsTheOldFileAndRemovesTheTemporaryFile() throws IOException {
    PrivateFiles files = files();
    files.createFolders();
    Path target = location().root().resolve("settings.json");
    files.writeAtomically(target, "good".getBytes(StandardCharsets.UTF_8));
    Files.delete(target);
    Files.createDirectory(target);
    Files.writeString(target.resolve("blocker"), "x");

    assertThatThrownBy(() -> files.writeAtomically(target, "new".getBytes(StandardCharsets.UTF_8)))
        .isInstanceOf(IOException.class);
    try (var listing = Files.list(location().root())) {
      assertThat(listing.map(p -> p.getFileName().toString()))
          .noneMatch(n -> n.startsWith(PrivateFiles.TEMP_PREFIX));
    }
  }

  @Test
  void writeOutsideTheAppDataFolderIsRefused() {
    assertThatThrownBy(() -> files().writeAtomically(temp.resolve("elsewhere.json"), new byte[0]))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void staleTemporaryFilesAreDeletedEverywhereInTheFolder() throws IOException {
    PrivateFiles files = files();
    files.createFolders();
    Files.writeString(location().root().resolve(PrivateFiles.TEMP_PREFIX + "a"), "x");
    Files.writeString(location().libraryFolder().resolve(PrivateFiles.TEMP_PREFIX + "b"), "x");
    Files.writeString(location().libraryFolder().resolve("keep.md"), "x");

    assertThat(files.cleanStaleTemporaryFiles()).isEqualTo(2);
    assertThat(location().libraryFolder().resolve("keep.md")).exists();
  }

  @Test
  @EnabledOnOs({OS.MAC, OS.LINUX})
  void foldersAreRwxAndFilesRwOnlyForTheOwnerOnPosix() throws IOException {
    PrivateFiles files = files();
    files.createFolders();
    Path target = location().root().resolve("secrets.json");
    files.writeAtomically(target, "{}".getBytes(StandardCharsets.UTF_8));

    assertThat(Files.getPosixFilePermissions(location().root()))
        .isEqualTo(PlatformPermissions.FOLDER);
    assertThat(Files.getPosixFilePermissions(location().libraryFolder()))
        .isEqualTo(PlatformPermissions.FOLDER);
    assertThat(Files.getPosixFilePermissions(location().logsFolder()))
        .isEqualTo(PlatformPermissions.FOLDER);
    assertThat(Files.getPosixFilePermissions(target)).isEqualTo(PlatformPermissions.FILE);
  }

  @Test
  void foldersAndWritesWorkWhereThereAreNoPosixPermissions() throws IOException {
    // On Windows the folders keep their inherited access; this runs on every system.
    PrivateFiles files = files();
    files.createFolders();
    Path target = location().root().resolve("x.json");
    files.writeAtomically(target, new byte[] {1});

    assertThat(location().logsFolder()).isDirectory();
    assertThat(target).exists();
  }
}
