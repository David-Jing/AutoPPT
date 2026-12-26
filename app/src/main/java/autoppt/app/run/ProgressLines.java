package autoppt.app.run;

import autoppt.app.ui.UiText;

/**
 * How the progress dialog writes one row (mockups M4a to M4e, R17): the symbol and the word in the
 * left column, Waiting with no symbol, and the row's name in the right one, then an en space and
 * its main setting when it has one, with ": " and the reason or instruction for Problem and To do
 * in Google Slides. Added 2026-12-25, u4-service-builder code-generation, Step 17. Changed
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5.
 */
public final class ProgressLines {

  private ProgressLines() {}

  /** "✔ Done", "⟳ In progress", or " Waiting" lined up under the others. */
  public static String state(ProgressViewModel.RowLine line) {
    return (line.symbol().isEmpty() ? " " : line.symbol()) + " " + line.word();
  }

  /**
   * "Offering", "Hymn Love Incarnate" (an en space before the main setting), or "Bible Passage Jhon
   * 3:16: We couldn't find 'Jhon 3:16'". Changed 2026-12-25, u4-service-builder code-generation,
   * Step 20 feedback 5.
   */
  public static String row(ProgressViewModel.RowLine line, UiText text) {
    String name = line.summary().isEmpty() ? line.name() : line.name() + "\u2002" + line.summary();
    return line.detail().isEmpty() ? name : text.get("progress.rowDetail", name, line.detail());
  }
}
