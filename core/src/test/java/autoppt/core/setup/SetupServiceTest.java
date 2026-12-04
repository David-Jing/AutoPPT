package autoppt.core.setup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.setup.SetupCheck.Result;
import autoppt.core.testing.U2;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@U2
class SetupServiceTest {

  static final String GOOD =
      """
      schemaVersion: 1
      googleClientId: "cid-123"
      googleClientSecret: "csecret-123"
      esvKey: "esvkey-123"
      libraryToken: "libtoken-123"
      libraryRepository: "owner/AutoPPTData"
      """;

  @TempDir Path temp;
  private final FakeBibleSource bible = new FakeBibleSource();
  private final FakeLibrarySync library = new FakeLibrarySync();
  private final Redactor redactor = new Redactor();
  private FileSecretStore secrets;
  private SetupService service;

  @BeforeEach
  void setUp() throws IOException {
    AppDataLocation location = AppDataLocation.at(temp.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    secrets = new FileSecretStore(location, files, redactor);
    service = new SetupService(bible, library, secrets, redactor);
  }

  private Path setupFile(String content) throws IOException {
    return Files.writeString(temp.resolve("autoppt-setup.yaml"), content);
  }

  @Test
  void goodFilePassesBothChecksAndIsSaved() throws Exception {
    SetupCheck check = service.acceptSetupFile(setupFile(GOOD));

    assertThat(check.passed()).isTrue();
    assertThat(secrets.load().orElseThrow().keys().esvKey()).isEqualTo("esvkey-123");
  }

  @Test
  void checksUseTheCandidateValuesFromTheFile() throws Exception {
    service.acceptSetupFile(setupFile(GOOD));

    assertThat(bible.checkedKeys()).containsExactly("esvkey-123");
    assertThat(library.calls()).containsExactly("checkToken owner/AutoPPTData");
  }

  @Test
  void rejectedKeyNamesThatPartAndSavesNothing() throws Exception {
    bible.keyCheck().failNext(Kind.KeyRejected);

    SetupCheck check = service.acceptSetupFile(setupFile(GOOD));

    assertThat(check).isEqualTo(new SetupCheck(Result.REJECTED, Result.PASSED));
    assertThat(secrets.load()).isEmpty();
  }

  @Test
  void timedOutTokenCheckIsReportedAndSavesNothing() throws Exception {
    library.tokenCheckFailures().failNext(Kind.TimedOut);

    assertThat(service.acceptSetupFile(setupFile(GOOD)).library()).isEqualTo(Result.TIMED_OUT);
    assertThat(secrets.load()).isEmpty();
  }

  @Test
  void lostConnectionIsGivenToTheCaller() {
    bible.keyCheck().failNext(Kind.ConnectionLost);

    assertThatThrownBy(() -> service.acceptSetupFile(setupFile(GOOD)))
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.ConnectionLost));
  }

  @Test
  void tooNewFileNeedsAnAppUpdateAndBrokenFileIsMalformed() {
    assertThatThrownBy(
            () ->
                service.acceptSetupFile(
                    setupFile(GOOD.replace("schemaVersion: 1", "schemaVersion: 2"))))
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.NeedsAppUpdate));
    assertThatThrownBy(() -> service.acceptSetupFile(setupFile("schemaVersion: 1\nesvKey: x\n")))
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.Malformed));
  }

  @Test
  void everyValueIsRegisteredBeforeParsingEvenWhenTheFileIsBroken() throws IOException {
    Path broken = setupFile("schemaVersion: 1\nesvKey: \"leaked-key-999\"\n  bad: [\n");

    assertThatThrownBy(() -> service.acceptSetupFile(broken)).isInstanceOf(PortFailure.class);
    assertThat(redactor.redact("leaked-key-999")).isEqualTo("[removed]");
  }

  @Test
  void setupFileIsDeletedPermanently() throws Exception {
    Path file = setupFile(GOOD);

    service.deleteSetupFile(file);

    assertThat(file).doesNotExist();
  }
}
