package autoppt.core.service;

import autoppt.core.model.RowId;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One row of the service, unchangeable (functional-spec "Data the Unit keeps"; performance-design
 * D2). A field the row's editor does not use is empty. Added 2026-12-25, u4-service-builder
 * code-generation, Step 9.
 *
 * @param id the row's id, stable for its life
 * @param type the slide-type key in slide-types.yaml (contract C7)
 * @param title the title as typed (types with a Title field, R10)
 * @param passage the passage field as typed (passage and reference-passage editors)
 * @param hymnId the chosen hymn's id (hymn editor)
 * @param hymnCopy the chosen hymn's title and blocks as last seen (R12)
 * @param hymnEdit the hymn row's local edit or new hymn, not yet saved for everyone (U5 R1; added
 *     2026-12-29, u5-hymns-and-sharing code-generation, Step 3)
 * @param items one Markdown text per item (text-blocks editor)
 * @param text one Markdown text (catechism body, quote)
 * @param source a quote's source
 * @param names a schedule row's names by role placeholder key
 * @param speaker the sermon's speaker (Changed 2026-12-25, u4-service-builder code-generation, Step
 *     20 feedback 3)
 * @param unknownKeys every key of the row in service.json this app does not know, as read, so a
 *     save writes it back (contract C9). A value may be null
 */
public record RowSnapshot(
    RowId id,
    String type,
    String title,
    String passage,
    Optional<String> hymnId,
    Optional<HymnCopy> hymnCopy,
    Optional<LocalHymnEdit> hymnEdit,
    List<String> items,
    String text,
    String source,
    Map<String, String> names,
    String speaker,
    Map<String, Object> unknownKeys) {

  public RowSnapshot {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(passage, "passage");
    Objects.requireNonNull(hymnId, "hymnId");
    Objects.requireNonNull(hymnCopy, "hymnCopy");
    Objects.requireNonNull(hymnEdit, "hymnEdit");
    items = List.copyOf(items);
    Objects.requireNonNull(text, "text");
    Objects.requireNonNull(source, "source");
    names = Collections.unmodifiableMap(new LinkedHashMap<>(names));
    Objects.requireNonNull(speaker, "speaker");
    unknownKeys = Collections.unmodifiableMap(new LinkedHashMap<>(unknownKeys));
  }

  /** A new row of this type with only its title set. */
  public static RowSnapshot empty(RowId id, String type, String title) {
    return new RowSnapshot(
        id,
        type,
        title,
        "",
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        List.of(),
        "",
        "",
        Map.of(),
        "",
        Map.of());
  }

  public RowSnapshot withTitle(String newTitle) {
    return new RowSnapshot(
        id,
        type,
        newTitle,
        passage,
        hymnId,
        hymnCopy,
        hymnEdit,
        items,
        text,
        source,
        names,
        speaker,
        unknownKeys);
  }

  public RowSnapshot withPassage(String newPassage) {
    return new RowSnapshot(
        id,
        type,
        title,
        newPassage,
        hymnId,
        hymnCopy,
        hymnEdit,
        items,
        text,
        source,
        names,
        speaker,
        unknownKeys);
  }

  /** The chosen hymn's id and its copy as last seen (R12; added 2026-12-25, Step 10). */
  public RowSnapshot withHymn(String newHymnId, HymnCopy newCopy) {
    return new RowSnapshot(
        id,
        type,
        title,
        passage,
        Optional.of(newHymnId),
        Optional.of(newCopy),
        hymnEdit,
        items,
        text,
        source,
        names,
        speaker,
        unknownKeys);
  }

  /** The row with no hymn, copy or edit (U5 W4, W8 step 5; added 2026-12-29, Step 5). */
  public RowSnapshot withoutHymn() {
    return new RowSnapshot(
        id,
        type,
        title,
        passage,
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        items,
        text,
        source,
        names,
        speaker,
        unknownKeys);
  }

  /** The row's local edit, or none (U5 R1; added 2026-12-29, Step 3). */
  public RowSnapshot withHymnEdit(Optional<LocalHymnEdit> newEdit) {
    return new RowSnapshot(
        id,
        type,
        title,
        passage,
        hymnId,
        hymnCopy,
        newEdit,
        items,
        text,
        source,
        names,
        speaker,
        unknownKeys);
  }

  public RowSnapshot withItems(List<String> newItems) {
    return new RowSnapshot(
        id,
        type,
        title,
        passage,
        hymnId,
        hymnCopy,
        hymnEdit,
        newItems,
        text,
        source,
        names,
        speaker,
        unknownKeys);
  }

  public RowSnapshot withText(String newText) {
    return new RowSnapshot(
        id,
        type,
        title,
        passage,
        hymnId,
        hymnCopy,
        hymnEdit,
        items,
        newText,
        source,
        names,
        speaker,
        unknownKeys);
  }

  public RowSnapshot withSource(String newSource) {
    return new RowSnapshot(
        id,
        type,
        title,
        passage,
        hymnId,
        hymnCopy,
        hymnEdit,
        items,
        text,
        newSource,
        names,
        speaker,
        unknownKeys);
  }

  public RowSnapshot withNames(Map<String, String> newNames) {
    return new RowSnapshot(
        id,
        type,
        title,
        passage,
        hymnId,
        hymnCopy,
        hymnEdit,
        items,
        text,
        source,
        newNames,
        speaker,
        unknownKeys);
  }

  public RowSnapshot withSpeaker(String newSpeaker) {
    return new RowSnapshot(
        id,
        type,
        title,
        passage,
        hymnId,
        hymnCopy,
        hymnEdit,
        items,
        text,
        source,
        names,
        newSpeaker,
        unknownKeys);
  }
}
