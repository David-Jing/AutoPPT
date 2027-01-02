package autoppt.app.run;

import autoppt.app.ui.UiText;

/**
 * What the progress dialog writes and says for one row: the symbol and the word in the left column,
 * Waiting with no symbol, and the whole row as a screen reader hears it. The dialog draws the name,
 * the setting and the reason apart. Only a Problem row has a reason.
 */
public final class ProgressLines {

  private ProgressLines() {}

  /** "✔ Done", "⟳ In progress", or " Waiting" lined up under the others. */
  public static String state(ProgressViewModel.RowLine line) {
    return (line.symbol().isEmpty() ? " " : line.symbol()) + " " + line.word();
  }

  /**
   * The state's word, the name and the whole main setting, such as "Done Hymn Love Incarnate", then
   * ": " and the reason for Problem.
   */
  public static String spoken(ProgressViewModel.RowLine line, UiText text) {
    String setting = line.summary().isEmpty() ? "" : " " + line.summary();
    String row = line.word() + " " + line.name() + setting;
    return line.detail().isEmpty() ? row : text.get("progress.rowDetail", row, line.detail());
  }
}
