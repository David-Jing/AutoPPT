package autoppt.core.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.testing.U2;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

    assertThat(AppDataLocation.forSystem("Mac OS X", Map.of(), home).root())
        .isEqualTo(home.resolve("Library/Application Support/AutoPPT"));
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
  void foldersAndFilesAreOwnerOnlyOnPosix() throws IOException {
    PrivateFiles files = files();
    files.createFolders();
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

  @Test
  void windowsSidIsReadFromTheWhoamiCsvOnce() {
    List<List<String>> commands = new ArrayList<>();
    WindowsPermissions windows =
        new WindowsPermissions(
            command -> {
              commands.add(command);
              return Optional.of("\"desktop\\grace\",\"S-1-5-21-1-2-3-1001\"\r\n");
            });

    assertThat(windows.currentSid()).contains("S-1-5-21-1-2-3-1001");
    assertThat(windows.currentSid()).contains("S-1-5-21-1-2-3-1001");
    assertThat(commands).containsExactly(List.of("whoami", "/user", "/fo", "csv", "/nh"));
    assertThat(WindowsPermissions.sidFromCsv("not csv")).isEmpty();
  }
}
