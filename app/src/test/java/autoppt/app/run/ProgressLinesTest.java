package autoppt.app.run;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import org.junit.jupiter.api.Test;

/**
 * What the progress dialog writes in a row's state column and what a screen reader hears for the
 * row (mockups M4a to M4e). No window is opened. Added 2026-12-25, u4-service-builder
 * code-generation, Step 17. Written after the code. Changed 2026-12-26, u4-service-builder
 * code-generation, Step 20 feedback 25.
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

  /**
   * Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 25, and 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 26-27: a Done row, Chinese Monthly
   * Scripture's too, says nothing after its name.
   */
  @Test
  void aScreenReaderHearsTheStateTheNameAndAnyReason() {
    assertThat(
            ProgressLines.spoken(
                line(
                    ProgressViewModel.RowState.PROBLEM,
                    "Problem",
                    "Sermon Passage",
                    "We couldn't find 'Jhon 3:16'"),
                text))
        .isEqualTo("Problem Sermon Passage: We couldn't find 'Jhon 3:16'");
    assertThat(
            ProgressLines.spoken(
                line(ProgressViewModel.RowState.DONE, "Done", "Offering", ""), text))
        .isEqualTo("Done Offering");
    assertThat(
            ProgressLines.spoken(
                line(ProgressViewModel.RowState.DONE, "Done", "Chinese Monthly Scripture", ""),
                text))
        .isEqualTo("Done Chinese Monthly Scripture");
  }

  /** Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 25. */
  @Test
  void aScreenReaderHearsTheWholeMainSettingAfterTheNameAndBeforeAnyReason() {
    String setting = "A sermon title long enough to be cut on the screen";

    assertThat(
            ProgressLines.spoken(
                line(ProgressViewModel.RowState.DONE, "Done", "Sermon", setting, ""), text))
        .isEqualTo("Done Sermon " + setting);
    assertThat(
            ProgressLines.spoken(
                line(
                    ProgressViewModel.RowState.PROBLEM,
                    "Problem",
                    "Bible Passage",
                    "Jhon 3:16",
                    "We couldn't find 'Jhon 3:16'"),
                text))
        .isEqualTo("Problem Bible Passage Jhon 3:16: We couldn't find 'Jhon 3:16'");
  }
}
