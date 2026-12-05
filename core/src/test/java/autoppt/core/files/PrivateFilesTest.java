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
      assertThat(Files.getPosixFilePermissions(staged)).isEqualTo(PosixPermissions.FILE);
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

  /** Real folders, with a scripted result for each folder name. */
  private static PlatformPermissions scripted(Map<String, OwnerOnlyResult> byName) {
    return new PlatformPermissions() {
      @Override
      public OwnerOnlyResult ownerOnlyFolder(Path folder) throws IOException {
        Files.createDirectories(folder);
        return byName.getOrDefault(folder.getFileName().toString(), OwnerOnlyResult.LIMITED);
      }

      @Override
      public void createOwnerOnlyFile(Path file) throws IOException {
        Files.createFile(file);
      }

      @Override
      public boolean isOwnerOnly(Path path) {
        return true;
      }
    };
  }

  @Test
  void createFoldersKeepsTheWorstResultForTheSupportDetails() throws IOException {
    String library = location().libraryFolder().getFileName().toString();
    PrivateFiles limited = new PrivateFiles(location(), scripted(Map.of()));
    PrivateFiles oneInherited =
        new PrivateFiles(location(), scripted(Map.of(library, OwnerOnlyResult.INHERITED_ACCESS)));

    assertThat(limited.folderResult()).isEmpty();
    assertThat(limited.createFolders()).isEqualTo(OwnerOnlyResult.LIMITED);
    assertThat(limited.folderResult()).contains(OwnerOnlyResult.LIMITED);

    assertThat(oneInherited.createFolders()).isEqualTo(OwnerOnlyResult.INHERITED_ACCESS);
    oneInherited.ownerOnlyFolder(location().root().resolve("later"));
    assertThat(oneInherited.folderResult()).contains(OwnerOnlyResult.INHERITED_ACCESS);
    assertThat(location().libraryFolder()).isDirectory();
  }

  @Test
  @EnabledOnOs({OS.MAC, OS.LINUX})
  void foldersAndFilesAreOwnerOnlyOnPosix() throws IOException {
    PrivateFiles files = files();
    assertThat(files.createFolders()).isEqualTo(OwnerOnlyResult.LIMITED);
    Path target = location().root().resolve("secrets.json");
    files.writeAtomically(target, "{}".getBytes(StandardCharsets.UTF_8));
    PosixPermissions posix = new PosixPermissions();

    assertThat(posix.isOwnerOnly(location().root())).isTrue();
    assertThat(posix.isOwnerOnly(location().logsFolder())).isTrue();
    assertThat(Files.getPosixFilePermissions(target)).isEqualTo(PosixPermissions.FILE);
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void foldersAreOwnerOnlyOnWindows() throws IOException {
    PrivateFiles files = files();
    files.createFolders();

    assertThat(PlatformPermissions.forThisSystem().isOwnerOnly(location().root())).isTrue();
    files.writeAtomically(location().root().resolve("x.json"), new byte[] {1});
    assertThat(location().root().resolve("x.json")).exists();
  }
}
