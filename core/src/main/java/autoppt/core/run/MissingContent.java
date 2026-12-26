package autoppt.core.run;

import autoppt.core.Messages;
import autoppt.core.config.EditorKind;
import autoppt.core.layout.TextBlockLayout;
import java.util.Optional;
import java.util.Set;

/**
 * What a row still needs typed before it can be made: one rule for the slide list's warning and the
 * run's Problem, so both use the same words. Each rule is for one editor and reads what the row
 * hands the run; a blank value counts as none. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 9. The catechism body and the quote are Markdown, so one that
 * shows nothing on a slide counts as none too ({@link TextBlockLayout#hasVisibleText}; Changed
 * 2026-12-26, u4-service-builder code-generation, Step 20 review answers).
 */
public enum MissingContent {
  /** A catechism whose body shows nothing. */
  CATECHISM_EMPTY("run.catechismEmpty"),
  /** A quote whose text shows nothing; its source may be blank. */
  QUOTE_EMPTY("run.quoteEmpty"),
  /** A sermon with a blank title or speaker; its passage may be blank. */
  SERMON_INCOMPLETE("run.sermonIncomplete"),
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
   * What this row of a type with this editor still needs, or empty. A text-blocks row needs
   * nothing: with no item that has text it makes no slides (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 10-11). A schedule needs a name under one of the template's
   * roles; with no name at all, none is typed (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes).
   *
   * @param roleKeys the placeholder keys of the template's schedule roles; empty when they are not
   *     known, and then every name the row holds counts
   */
  public static Optional<MissingContent> of(
      EditorKind editor, RunRequest.Row row, Optional<Set<String>> roleKeys) {
    return switch (editor) {
      case CATECHISM -> when(!TextBlockLayout.hasVisibleText(row.text()), CATECHISM_EMPTY);
      case QUOTE -> when(!TextBlockLayout.hasVisibleText(row.text()), QUOTE_EMPTY);
      case SERMON -> when(row.title().isBlank() || row.speaker().isBlank(), SERMON_INCOMPLETE);
      case SCHEDULE -> when(noName(row, roleKeys), NAMES_EMPTY);
      case PASSAGE, REFERENCE_PASSAGE, HYMN, TEXT_BLOCKS, HEADER, TITLE_ONLY, STATIC ->
          Optional.empty();
    };
  }

  private static boolean noName(RunRequest.Row row, Optional<Set<String>> roleKeys) {
    return row.roles().entrySet().stream()
        .filter(role -> roleKeys.map(keys -> keys.contains(role.getKey())).orElse(true))
        .allMatch(role -> role.getValue().isBlank());
  }

  private static Optional<MissingContent> when(boolean missing, MissingContent what) {
    return missing ? Optional.of(what) : Optional.empty();
  }
}
