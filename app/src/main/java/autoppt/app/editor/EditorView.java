package autoppt.app.editor;

import autoppt.core.config.EditorKind;
import autoppt.core.service.RowSnapshot;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * What the editor panel shows for the selected row (frontend-components EditorPanel, R6, R10, R12),
 * worked out by the main window's view model so the Swing editors hold no rules. Added 2026-12-25,
 * u4-service-builder code-generation, Step 16.
 *
 * @param heading the panel's heading: the type's name, as in the slide list (Changed 2026-12-25,
 *     u4-service-builder code-generation, Step 20 feedback 3)
 * @param kind the type's editor; empty when the type is gone or has no editor the app knows
 * @param typeGone the row's slide type is no longer in the shared library (R6)
 * @param titleField the row has a Title field (R10)
 * @param titleMaxLength the most characters of the title, when the type sets one
 * @param openingPassage the row is the Opening Passage, which has its own note under the field
 * @param numberedItems the app numbers the items, so the boxes have no Numbered list button
 * @param hymnGone the chosen hymn is no longer in the shared library; its copy is shown (R12)
 * @param warningLine "⚠ " and the row's warning (R9); empty when it has none
 * @param scheduleDateLine the schedule editor's date line, the Sunday after the service date
 * @param templateId the presentation id of the template in use, for the schedule's roles; empty
 *     when app.yaml has none
 */
public record EditorView(
    RowSnapshot row,
    String heading,
    Optional<EditorKind> kind,
    boolean typeGone,
    boolean titleField,
    OptionalInt titleMaxLength,
    boolean openingPassage,
    boolean numberedItems,
    boolean hymnGone,
    String warningLine,
    String scheduleDateLine,
    Optional<String> templateId) {
  public EditorView {
    Objects.requireNonNull(row, "row");
    Objects.requireNonNull(heading, "heading");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(titleMaxLength, "titleMaxLength");
    Objects.requireNonNull(warningLine, "warningLine");
    Objects.requireNonNull(scheduleDateLine, "scheduleDateLine");
    Objects.requireNonNull(templateId, "templateId");
  }
}
