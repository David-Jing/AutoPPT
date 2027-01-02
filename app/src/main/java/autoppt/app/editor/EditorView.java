package autoppt.app.editor;

import autoppt.core.config.EditorKind;
import autoppt.core.service.HymnRowState;
import autoppt.core.service.RowSnapshot;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * What the editor panel shows for the selected row, worked out by the main window's view model so
 * the Swing editors hold no rules.
 *
 * @param heading the panel's heading: the type's name, as in the slide list
 * @param kind the type's editor; empty when the type is gone or has no editor the app knows
 * @param typeGone the row's slide type is no longer in the shared library
 * @param titleField the row has a Title field
 * @param titleMaxLength the most characters of the title, when the type sets one
 * @param untitledPassage the row's editor is passage and its type has no title (the Opening
 *     Passage), so it has its own note under the field
 * @param numberedItems the app numbers the items, so the boxes have no Numbered list button
 * @param hymnGone the chosen hymn is no longer in the shared library; its copy is shown
 * @param warningLine "⚠ " and the row's warning; empty when it has none
 * @param scheduleDateLine the schedule editor's date line, the Sunday after the service date
 * @param templateId the presentation id of the template in use, for the schedule's roles; empty
 *     when app.yaml has none
 * @param hymnState a hymn row's mark, badge and buttons; empty for any other row
 * @param lyricsEditable a hymn row's lyrics box can be typed in: the row has a hymn and no action
 *     of its own runs
 * @param actionLine the line under the hymn buttons; empty for none
 */
public record EditorView(
    RowSnapshot row,
    String heading,
    Optional<EditorKind> kind,
    boolean typeGone,
    boolean titleField,
    OptionalInt titleMaxLength,
    boolean untitledPassage,
    boolean numberedItems,
    boolean hymnGone,
    String warningLine,
    String scheduleDateLine,
    Optional<String> templateId,
    Optional<HymnRowState> hymnState,
    boolean lyricsEditable,
    String actionLine) {
  public EditorView {
    Objects.requireNonNull(hymnState, "hymnState");
    Objects.requireNonNull(actionLine, "actionLine");
    Objects.requireNonNull(row, "row");
    Objects.requireNonNull(heading, "heading");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(titleMaxLength, "titleMaxLength");
    Objects.requireNonNull(warningLine, "warningLine");
    Objects.requireNonNull(scheduleDateLine, "scheduleDateLine");
    Objects.requireNonNull(templateId, "templateId");
  }
}
