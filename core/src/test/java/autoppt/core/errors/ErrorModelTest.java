package autoppt.core.errors;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.log.Redactor;
import autoppt.core.model.RowId;
import autoppt.core.ports.PortFailure;
import autoppt.core.run.SupportFacts;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The plain messages and the support details (functional-spec R13, R26, R28; security-design S1,
 * S2; FR15.2, FR15.3, NFR9.3). Added 2026-12-25, u4-service-builder code-generation, Step 8. The
 * support text holds fixed fields only: never an exception message, a stack trace, a secret or
 * passage text.
 */
class ErrorModelTest {

  private static final String SECRET = "esv-secret-4711";

  private final Redactor redactor = new Redactor();

  private final Map<String, String> system =
      Map.of("os.name", "Mac OS X", "os.version", "15.2", "java.version", "21.0.5");

  private ErrorModel model() {
    redactor.register(SECRET);
    return new ErrorModel("1.0.0", redactor, key -> system.get(key));
  }

  // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: a row is named by
  // its type, with its main setting.
  private static final ErrorModel.AffectedRow ROW =
      new ErrorModel.AffectedRow("Sermon Passage", "", "John 3:16-18");

  @Test
  void aStoppedRunsSupportTextHasTheFixedFieldsInOrder() {
    SupportFacts facts =
        new SupportFacts(
            "SLIDES_WRITE_503",
            PortFailure.class.getName(),
            Optional.of(new RowId("r7")),
            Optional.of("John 3:16\u201318"));

    String text = model().supportText(facts, Optional.of(ROW));

    assertThat(text.lines())
        .containsExactly(
            "AutoPPT 1.0.0",
            "Operating system: Mac OS X 15.2",
            "Java: 21.0.5",
            "Error code: SLIDES_WRITE_503",
            "Exception: autoppt.core.ports.PortFailure",
            "Row: Sermon Passage",
            "Passage as typed: John 3:16-18",
            "Reference: John 3:16\u201318");
  }

  @Test
  void aStopWithNoRowOrNoExceptionLeavesThoseLinesOut() {
    SupportFacts facts =
        new SupportFacts("SETTING_MISSING", "", Optional.empty(), Optional.empty());

    String text = model().supportText(facts, Optional.empty());

    assertThat(text.lines())
        .containsExactly(
            "AutoPPT 1.0.0",
            "Operating system: Mac OS X 15.2",
            "Java: 21.0.5",
            "Error code: SETTING_MISSING");
  }

  @Test
  void aRowWithNoPassageFieldShowsItsNameOnly() {
    SupportFacts facts =
        new SupportFacts(
            "UNEXPECTED", "java.lang.IllegalStateException", Optional.empty(), Optional.empty());

    String text =
        model().supportText(facts, Optional.of(new ErrorModel.AffectedRow("Hymn", "Amazing", "")));

    assertThat(text).contains("Row: Hymn (Amazing)").doesNotContain("Passage as typed");
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5. */
  private List<String> rowLines(String name, String summary, String passageField) {
    SupportFacts facts =
        new SupportFacts("UNEXPECTED", "", Optional.of(new RowId("r1")), Optional.empty());
    ErrorModel.AffectedRow row = new ErrorModel.AffectedRow(name, summary, passageField);
    return model()
        .supportText(facts, Optional.of(row))
        .lines()
        .filter(line -> line.startsWith("Row") || line.startsWith("Passage"))
        .toList();
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5. */
  @Test
  void aRowsMainSettingFollowsItsNameAndAPassageIsWrittenOnce() {
    assertThat(rowLines("Bible Verse Memorization", "John 3:16", " John 3:16 "))
        .containsExactly("Row: Bible Verse Memorization (John 3:16)");
    assertThat(rowLines("Sermon", "The Light", "John 8:12"))
        .containsExactly("Row: Sermon (The Light)", "Passage as typed: John 8:12");
    // An item count already has its brackets.
    assertThat(rowLines("Announcements", "(3)", "")).containsExactly("Row: Announcements (3)");
    assertThat(rowLines("Offering", "", "")).containsExactly("Row: Offering");
  }

  @Test
  void aFailureOutsideARunHasItsOwnCodeAndTheClassButNeitherTheMessageNorAStackTrace() {
    IOException cause = new IOException("disk full at /Users/grace/secret-path " + SECRET);

    String text = model().supportText(ErrorModel.SERVICE_SAVE_FAILED, cause);

    assertThat(text.lines())
        .containsExactly(
            "AutoPPT 1.0.0",
            "Operating system: Mac OS X 15.2",
            "Java: 21.0.5",
            "Error code: SERVICE_SAVE_FAILED",
            "Exception: java.io.IOException");
    assertThat(text).doesNotContain("disk full", "secret-path", SECRET, "\tat ", ".java:");
  }

  @Test
  void aPortFailureOutsideARunGivesItsOwnCode() {
    PortFailure failure = new PortFailure(PortFailure.Kind.ConnectionLost, "DRIVE_LIST_NETWORK");

    String text = model().supportText(failure);

    assertThat(text)
        .contains("Error code: DRIVE_LIST_NETWORK", "Exception: autoppt.core.ports.PortFailure")
        .doesNotContain("ConnectionLost DRIVE");
  }

  @Test
  void aSecretTypedIntoARowIsRemovedAndLineBreaksCannotAddALine() {
    SupportFacts facts =
        new SupportFacts("UNEXPECTED", "x.Y", Optional.of(new RowId("r1")), Optional.empty());
    ErrorModel.AffectedRow typed =
        new ErrorModel.AffectedRow("Title\nError code: FORGED", "", "John 3:16 " + SECRET);

    String text = model().supportText(facts, Optional.of(typed));

    assertThat(text).doesNotContain(SECRET).contains("John 3:16 [removed]");
    assertThat(text.lines().filter(line -> line.startsWith("Error code:"))).hasSize(1);
    assertThat(text).contains("Row: Title Error code: FORGED");
  }

  @Test
  void aMissingSystemPropertyIsLeftEmpty() {
    ErrorModel bare = new ErrorModel("1.0.0", redactor, key -> null);

    String text =
        bare.supportText(
            new SupportFacts("UNEXPECTED", "", Optional.empty(), Optional.empty()),
            Optional.empty());

    assertThat(text.lines()).contains("Operating system: ", "Java: ");
  }

  @Test
  void theSaveFailureAndTheUnexpectedFailureHaveTheirPlainSummaryAndWhatToTry() {
    ErrorModel.Problem save = model().saveFailed();
    ErrorModel.Problem unexpected = model().unexpected();

    assertThat(save.code()).isEqualTo("SERVICE_SAVE_FAILED");
    assertThat(save.summary()).isEqualTo("\u26a0 Your changes couldn't be saved on this computer.");
    assertThat(save.whatToTry())
        .isEqualTo("Check that the disk has free space. What you typed stays in the window.");
    assertThat(unexpected.code()).isEqualTo("UNEXPECTED");
    assertThat(unexpected.summary()).isEqualTo("\u26a0 Something went wrong.");
    assertThat(unexpected.whatToTry())
        .isEqualTo("Try again. If it keeps happening, contact the developer.");
    assertThat(ErrorModel.SERVICE_READ_FAILED).isEqualTo("SERVICE_READ_FAILED");
  }
}
