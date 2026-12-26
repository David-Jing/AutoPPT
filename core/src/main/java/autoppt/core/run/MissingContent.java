package autoppt.core.run;

import autoppt.core.Messages;
import autoppt.core.config.EditorKind;
import java.util.Optional;

/**
 * What a row still needs typed before it can be made: one rule for the slide list's warning and the
 * run's Problem, so both use the same words. Each rule is for one editor and reads what the row
 * hands the run; a blank value counts as none. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 9.
 */
public enum MissingContent {
  /** A catechism with a blank body. */
  CATECHISM_EMPTY("run.catechismEmpty"),
  /** A quote with a blank text; its source may be blank. */
  QUOTE_EMPTY("run.quoteEmpty"),
  /** A sermon with a blank title or speaker; its passage may be blank. */
  SERMON_INCOMPLETE("run.sermonIncomplete"),
  /** A text-blocks row with no item that has text. */
  ITEMS_EMPTY("run.itemsEmpty"),
  /** A schedule with every role name blank. */
  NAMES_EMPTY("run.namesEmpty");

  private final String messageKey;

  MissingContent(String messageKey) {
    this.messageKey = messageKey;
  }

  /** The plain words of the warning and of the Problem. */
  public String reason() {
    return Messages.get(messageKey);
  }

  /**
   * What this row of a type with this editor still needs, or empty. A text-blocks row's {@code
   * text} holds its items joined, so it is blank when no item has text. A schedule's names are
   * those the row holds; with none at all, none is typed.
   */
  public static Optional<MissingContent> of(EditorKind editor, RunRequest.Row row) {
    return switch (editor) {
      case CATECHISM -> when(row.text().isBlank(), CATECHISM_EMPTY);
      case QUOTE -> when(row.text().isBlank(), QUOTE_EMPTY);
      case SERMON -> when(row.title().isBlank() || row.speaker().isBlank(), SERMON_INCOMPLETE);
      case TEXT_BLOCKS -> when(row.text().isBlank(), ITEMS_EMPTY);
      case SCHEDULE -> when(row.roles().values().stream().allMatch(String::isBlank), NAMES_EMPTY);
      case PASSAGE, REFERENCE_PASSAGE, HYMN, HEADER, TITLE_ONLY, STATIC -> Optional.empty();
    };
  }

  private static Optional<MissingContent> when(boolean missing, MissingContent what) {
    return missing ? Optional.of(what) : Optional.empty();
  }
}
