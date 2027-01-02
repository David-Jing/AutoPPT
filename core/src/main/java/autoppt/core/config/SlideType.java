package autoppt.core.config;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * One entry of slide-types.yaml. The key is the identity of the type; the tags are a property of
 * it: one {@code tag}, or an ordered {@code tags} list for a static type that spans several
 * template slides. The layout kind stays the string as written ({@link LayoutKind#of} maps it).
 *
 * @param name what the app shows for the type in the slide list and in "+ Add slide". Optional when
 *     read; {@link SettingsCheck} reports it missing for every type of the service
 * @param titleMaxLength the most characters a title of this type may have, the hymn counter not
 *     counted; at least 1. Optional when read; {@link SettingsCheck} reports it missing for a type
 *     with a {Title}
 * @param titleSmallScale the scale of a title too wide for one line: it is written at its {Title}
 *     box's template size times this, rounded down to a whole point; above 0 and at most 1.
 *     Optional when read; {@link SettingsCheck} reports it missing for a type whose title is
 *     measured
 * @param numberedItems for a type whose editor is text-blocks: true when the app numbers the items
 *     1, 2, 3 (Supplications), false otherwise. Optional when read; {@link SettingsCheck} reports
 *     it missing for such a type
 * @param passageTag for the sermon type: the tag of its passage slides, after its {@code tag}
 *     slide. Optional when read; {@link SettingsCheck} reports it missing for a type whose editor
 *     or layout kind is sermon
 * @param hasTitle true when the type's slide has a {Title} (and, for an editor with one, the row a
 *     Title field); false only for a passage type without one (the Opening Passage). Optional when
 *     read; {@link SettingsCheck} reports it, for a known layout kind other than static or
 *     schedule, when it is missing or when it is false on a kind other than passage, which always
 *     writes a title
 */
public record SlideType(
    String key,
    Optional<String> name,
    List<String> tags,
    String layoutKind,
    Optional<String> editor,
    Optional<String> defaultTitle,
    OptionalInt titleMaxLength,
    OptionalDouble titleSmallScale,
    Optional<Boolean> numberedItems,
    Optional<String> passageTag,
    Optional<Boolean> hasTitle) {

  public SlideType {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(name, "name");
    tags = List.copyOf(tags);
    if (tags.isEmpty()) {
      throw new IllegalArgumentException("a slide type needs a tag");
    }
    Objects.requireNonNull(layoutKind, "layoutKind");
    Objects.requireNonNull(editor, "editor");
    Objects.requireNonNull(defaultTitle, "defaultTitle");
    Objects.requireNonNull(titleMaxLength, "titleMaxLength");
    if (titleMaxLength.isPresent() && titleMaxLength.getAsInt() < 1) {
      throw new IllegalArgumentException("titleMaxLength must be at least 1");
    }
    Objects.requireNonNull(titleSmallScale, "titleSmallScale");
    if (titleSmallScale.isPresent()
        && !(titleSmallScale.getAsDouble() > 0 && titleSmallScale.getAsDouble() <= 1)) {
      throw new IllegalArgumentException("titleSmallScale must be above 0 and at most 1");
    }
    Objects.requireNonNull(numberedItems, "numberedItems");
    Objects.requireNonNull(passageTag, "passageTag");
    Objects.requireNonNull(hasTitle, "hasTitle");
  }

  /** The type's editor kind; empty when it has no editor or one the app does not know. */
  public Optional<EditorKind> editorKind() {
    return editor.flatMap(EditorKind::of);
  }

  /** Whether the type's layout kind is known and not static or schedule, so it needs hasTitle. */
  public boolean needsHasTitle() {
    return LayoutKind.of(layoutKind)
        .filter(kind -> kind != LayoutKind.STATIC && kind != LayoutKind.SCHEDULE)
        .isPresent();
  }

  /**
   * Whether hasTitle is missing where the type needs it, or false on a layout kind other than
   * passage: every other kind writes a {Title}, so false there would skip the title's settings.
   */
  public boolean hasTitleProblem() {
    if (!needsHasTitle()) {
      return false;
    }
    boolean passage = LayoutKind.of(layoutKind).filter(LayoutKind.PASSAGE::equals).isPresent();
    return hasTitle.map(titled -> !titled && !passage).orElse(true);
  }

  /** Whether the type's editor is text-blocks, so it needs {@code numberedItems}. */
  public boolean hasTextBlocksEditor() {
    return editorKind().filter(EditorKind.TEXT_BLOCKS::equals).isPresent();
  }

  /** Whether the type's editor is sermon, so it needs {@code passageTag}. */
  public boolean hasSermonEditor() {
    return editorKind().filter(EditorKind.SERMON::equals).isPresent();
  }
}
