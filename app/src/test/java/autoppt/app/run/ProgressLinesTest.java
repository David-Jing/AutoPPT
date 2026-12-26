package autoppt.app.run;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import org.junit.jupiter.api.Test;

/**
 * How the progress dialog writes one row (mockups M4a to M4e). No window is opened. Added
 * 2026-12-25, u4-service-builder code-generation, Step 17. Written after the code.
 */
class ProgressLinesTest {

  private final UiText text = new UiText();

  private static ProgressViewModel.RowLine line(
      ProgressViewModel.RowState state, String word, String name, String detail) {
    return line(state, word, name, "", detail);
  }

  private static ProgressViewModel.RowLine line(
      ProgressViewModel.RowState state, String word, String name, String summary, String detail) {
    return new ProgressViewModel.RowLine(
        new RowId("r"), state, state.symbol, word, name, summary, detail);
  }

  @Test
  void theStateColumnIsTheSymbolAndTheWordWithWaitingLinedUpUnderTheOthers() {
    assertThat(ProgressLines.state(line(ProgressViewModel.RowState.DONE, "Done", "Offering", "")))
        .isEqualTo("\u2714 Done");
    assertThat(
            ProgressLines.state(
                line(ProgressViewModel.RowState.WAITING, "Waiting", "Offering", "")))
        .isEqualTo("  Waiting");
  }

  @Test
  void aRowWithAReasonOrInstructionShowsItAfterTheName() {
    assertThat(
            ProgressLines.row(
                line(
                    ProgressViewModel.RowState.PROBLEM,
                    "Problem",
                    "Sermon Passage",
                    "We couldn't find 'Jhon 3:16'"),
                text))
        .isEqualTo("Sermon Passage: We couldn't find 'Jhon 3:16'");
    assertThat(
            ProgressLines.row(line(ProgressViewModel.RowState.DONE, "Done", "Offering", ""), text))
        .isEqualTo("Offering");
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5. */
  @Test
  void theRowsMainSettingFollowsItsNameAfterAnEnSpaceBeforeAnyReason() {
    assertThat(
            ProgressLines.row(
                line(ProgressViewModel.RowState.DONE, "Done", "Hymn", "Love Incarnate", ""), text))
        .isEqualTo("Hymn\u2002Love Incarnate");
    assertThat(
            ProgressLines.row(
                line(
                    ProgressViewModel.RowState.PROBLEM,
                    "Problem",
                    "Bible Passage",
                    "Jhon 3:16",
                    "We couldn't find 'Jhon 3:16'"),
                text))
        .isEqualTo("Bible Passage\u2002Jhon 3:16: We couldn't find 'Jhon 3:16'");
  }
}
