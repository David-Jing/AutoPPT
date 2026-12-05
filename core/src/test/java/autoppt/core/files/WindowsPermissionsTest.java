package autoppt.core.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import autoppt.core.files.WindowsPermissions.Identity;
import autoppt.core.files.WindowsPermissions.ProcessResult;
import autoppt.core.testing.U2;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * The {@code icacls} fallback, driven by a fake process runner that returns the output real {@code
 * whoami} and {@code icacls} print, so the path runs on every CI system (review C-02, C-03).
 */
@U2
class WindowsPermissionsTest {

  private static final String SID = "S-1-5-21-1004336348-1177238915-682003330-1001";
  private static final String WHOAMI = "\"desktop-ab12\\grace\",\"" + SID + "\"\r\n";
  private static final String DONE =
      "Successfully processed 1 files; Failed processing 0 files\r\n";

  @TempDir Path temp;

  /** Answers each command by its first distinguishing argument and records every call. */
  private static final class ScriptedRunner implements WindowsPermissions.ProcessRunner {
    final List<List<String>> calls = new ArrayList<>();
    final Map<String, Optional<ProcessResult>> answers = new HashMap<>();

    ScriptedRunner answer(String key, int exitCode, String output) {
      answers.put(key, Optional.of(new ProcessResult(exitCode, output)));
      return this;
    }

    @Override
    public Optional<ProcessResult> run(List<String> command) {
      calls.add(command);
      String key = command.get(0).equals("whoami") ? "whoami" : keyOf(command);
      return answers.getOrDefault(key, Optional.empty());
    }

    private static String keyOf(List<String> command) {
      return command.size() == 2 ? "read" : command.get(2);
    }

    List<String> secondArgs() {
      return calls.stream().map(c -> c.get(0).equals("whoami") ? "whoami" : keyOf(c)).toList();
    }
  }

  private static String listing(Path folder, String... entries) {
    StringBuilder out = new StringBuilder(folder.toString()).append(' ');
    String pad = " ".repeat(folder.toString().length() + 1);
    for (int i = 0; i < entries.length; i++) {
      out.append(i == 0 ? "" : pad).append(entries[i]).append("\r\n");
    }
    return out.append("\r\n").append(DONE).toString();
  }

  @Test
  void grantThenInheritanceRemovalThenReadByAccountNameKeepsTheFolderOwnerOnly() throws Exception {
    Path folder = temp.resolve("AutoPPT");
    ScriptedRunner runner =
        new ScriptedRunner()
            .answer("whoami", 0, WHOAMI)
            .answer("/grant:r", 0, "processed file: " + folder + "\r\n" + DONE)
            .answer("/inheritance:r", 0, "processed file: " + folder + "\r\n" + DONE)
            .answer("read", 0, listing(folder, "DESKTOP-AB12\\grace:(OI)(CI)(F)"));

    new WindowsPermissions(runner, false).ownerOnlyFolder(folder);

    assertThat(runner.secondArgs()).containsExactly("whoami", "/grant:r", "/inheritance:r", "read");
    assertThat(runner.calls.get(1))
        .containsExactly("icacls", folder.toString(), "/grant:r", "*" + SID + ":(OI)(CI)F");
  }

  @Test
  void anEntryShownAsARawSidCountsAsTheUser() {
    Path folder = Path.of("C:\\Users\\grace\\AppData\\Roaming\\AutoPPT");

    assertThat(
            WindowsPermissions.showsOnlyUser(
                listing(folder, SID + ":(OI)(CI)(F)"),
                folder.toString(),
                new Identity("desktop-ab12\\grace", SID)))
        .isTrue();
  }

  @Test
  void inheritedOrOtherEntriesAreNotOwnerOnly() {
    String folder = "C:\\Users\\Grace Lee\\AppData\\Roaming\\AutoPPT";
    Identity user = new Identity("desktop-ab12\\grace lee", SID);
    String withInherited =
        folder
            + " DESKTOP-AB12\\Grace Lee:(OI)(CI)(F)\r\n"
            + "    NT AUTHORITY\\SYSTEM:(I)(OI)(CI)(F)\r\n\r\n"
            + DONE;
    String withOtherUser =
        folder + " DESKTOP-AB12\\Grace Lee:(OI)(CI)(F)\r\n    BUILTIN\\Users:(OI)(CI)(RX)\r\n";

    assertThat(WindowsPermissions.showsOnlyUser(withInherited, folder, user)).isFalse();
    assertThat(WindowsPermissions.showsOnlyUser(withOtherUser, folder, user)).isFalse();
    assertThat(WindowsPermissions.showsOnlyUser(DONE, folder, user)).isFalse();
    assertThat(
            WindowsPermissions.showsOnlyUser(
                folder + " DESKTOP-AB12\\Grace Lee:(OI)(CI)(F)\r\n\r\n" + DONE, folder, user))
        .isTrue();
  }

  @Test
  void whenTheReadStillShowsInheritedEntriesInheritanceIsRestored() throws Exception {
    Path folder = temp.resolve("AutoPPT");
    ScriptedRunner runner =
        new ScriptedRunner()
            .answer("whoami", 0, WHOAMI)
            .answer("/grant:r", 0, DONE)
            .answer("/inheritance:r", 0, DONE)
            .answer(
                "read",
                0,
                listing(
                    folder,
                    "DESKTOP-AB12\\grace:(OI)(CI)(F)",
                    "BUILTIN\\Administrators:(I)(OI)(CI)(F)"))
            .answer("/inheritance:e", 0, DONE);

    new WindowsPermissions(runner, false).ownerOnlyFolder(folder);

    assertThat(runner.secondArgs())
        .containsExactly("whoami", "/grant:r", "/inheritance:r", "read", "/inheritance:e");
  }

  @Test
  void aFailedGrantLeavesInheritanceAlone() throws Exception {
    Path folder = temp.resolve("AutoPPT");
    ScriptedRunner runner =
        new ScriptedRunner()
            .answer("whoami", 0, WHOAMI)
            .answer("/grant:r", 5, folder + ": Access is denied.\r\n");

    new WindowsPermissions(runner, false).ownerOnlyFolder(folder);

    assertThat(runner.secondArgs()).containsExactly("whoami", "/grant:r");
  }

  @Test
  void aFailedInheritanceRemovalRestoresInheritanceWithoutReading() throws Exception {
    Path folder = temp.resolve("AutoPPT");
    ScriptedRunner runner =
        new ScriptedRunner()
            .answer("whoami", 0, WHOAMI)
            .answer("/grant:r", 0, DONE)
            .answer("/inheritance:r", 1, "Failed processing 1 files\r\n")
            .answer("/inheritance:e", 0, DONE);

    new WindowsPermissions(runner, false).ownerOnlyFolder(folder);

    assertThat(runner.secondArgs())
        .containsExactly("whoami", "/grant:r", "/inheritance:r", "/inheritance:e");
  }

  @Test
  void noSidMeansNoIcaclsCallAndTheFolderStillExists() throws Exception {
    Path folder = temp.resolve("AutoPPT");
    ScriptedRunner runner = new ScriptedRunner().answer("whoami", 1, "ERROR: unknown\r\n");

    new WindowsPermissions(runner, false).ownerOnlyFolder(folder);

    assertThat(runner.secondArgs()).containsExactly("whoami");
    assertThat(folder).isDirectory();
  }

  @Test
  @EnabledOnOs({OS.MAC, OS.LINUX})
  void aMissingAclViewFallsBackToIcaclsInsteadOfThrowing() {
    Path folder = temp.resolve("AutoPPT");
    ScriptedRunner runner = new ScriptedRunner().answer("whoami", 0, WHOAMI);

    assertThatCode(() -> new WindowsPermissions(runner).ownerOnlyFolder(folder))
        .doesNotThrowAnyException();
    assertThat(runner.secondArgs()).startsWith("whoami", "/grant:r");
  }

  @Test
  void theResultSaysWhetherTheFolderWasLimitedOrKeptItsInheritedAccess() throws Exception {
    Path limited = temp.resolve("limited");
    ScriptedRunner works =
        new ScriptedRunner()
            .answer("whoami", 0, WHOAMI)
            .answer("/grant:r", 0, DONE)
            .answer("/inheritance:r", 0, DONE)
            .answer("read", 0, listing(limited, "DESKTOP-AB12\\grace:(OI)(CI)(F)"));
    Path stillInherited = temp.resolve("inherited");
    ScriptedRunner restores =
        new ScriptedRunner()
            .answer("whoami", 0, WHOAMI)
            .answer("/grant:r", 0, DONE)
            .answer("/inheritance:r", 0, DONE)
            .answer(
                "read",
                0,
                listing(
                    stillInherited,
                    "DESKTOP-AB12\\grace:(OI)(CI)(F)",
                    "BUILTIN\\Users:(I)(OI)(CI)(RX)"))
            .answer("/inheritance:e", 0, DONE);
    ScriptedRunner grantFails =
        new ScriptedRunner().answer("whoami", 0, WHOAMI).answer("/grant:r", 5, "denied\r\n");

    assertThat(new WindowsPermissions(works, false).ownerOnlyFolder(limited))
        .isEqualTo(OwnerOnlyResult.LIMITED);
    assertThat(new WindowsPermissions(restores, false).ownerOnlyFolder(stillInherited))
        .isEqualTo(OwnerOnlyResult.INHERITED_ACCESS);
    assertThat(new WindowsPermissions(grantFails, false).ownerOnlyFolder(temp.resolve("g")))
        .isEqualTo(OwnerOnlyResult.INHERITED_ACCESS);
    assertThat(
            new WindowsPermissions(new ScriptedRunner(), false).ownerOnlyFolder(temp.resolve("n")))
        .isEqualTo(OwnerOnlyResult.INHERITED_ACCESS);
  }

  @Test
  void identityIsReadFromTheWhoamiCsvOnce() {
    ScriptedRunner runner = new ScriptedRunner().answer("whoami", 0, WHOAMI);
    WindowsPermissions windows = new WindowsPermissions(runner, false);

    assertThat(windows.currentIdentity()).contains(new Identity("desktop-ab12\\grace", SID));
    assertThat(windows.currentSid()).contains(SID);
    assertThat(runner.calls).hasSize(1);
    assertThat(WindowsPermissions.sidFromCsv("not csv")).isEmpty();
  }
}
