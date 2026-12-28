package autoppt.core.check;

import autoppt.core.model.Anchor;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One thing the template or the configuration gets wrong; any one makes the check fail. It holds
 * only names from the two (tags, placeholders, fonts, keys), never text from a slide (BR5.5).
 *
 * @param slideNumbers the template slides it is about, counted from 1, lowest first; empty when it
 *     is about the configuration or the whole template
 * @param subject the tag, placeholder, font or setting it names, as written; for {@link
 *     Kind#FONT_UNMAPPED} the font key; for {@link Kind#MEASUREMENT_FONT_NOT_BUNDLED} the
 *     measurement font; for an unknown layout kind, the kind
 * @param tag for a placeholder problem, the tag of its slide
 * @param lack for {@link Kind#PLACEHOLDER_UNMEASURABLE}, what the template does not give
 * @param keys for {@link Kind#TAG_MISSING}, the keys of the slide types that name the tag; for
 *     {@link Kind#SETTING_MISSING}, the slide type's key, none for app.yaml's pptName; for {@link
 *     Kind#MEASUREMENT_FONT_NOT_BUNDLED}, the font keys that name the measurement font
 * @param file the configuration file, as {@code Configuration} names it, for {@link
 *     Kind#SETTING_MISSING} and {@link Kind#MEASUREMENT_FONT_NOT_BUNDLED}
 * @param unknownLayoutKind for {@link Kind#SETTING_MISSING}, true when the subject is a layout kind
 *     the app does not know rather than a missing setting
 * @param anchor for {@link Kind#HYMN_TITLE_NOT_TOP}, how the box is anchored instead of at the top
 */
public record Problem(
    Kind kind,
    List<Integer> slideNumbers,
    String subject,
    Optional<String> tag,
    Optional<Lack> lack,
    List<String> keys,
    Optional<String> file,
    boolean unknownLayoutKind,
    Optional<Anchor> anchor) {
  public Problem {
    Objects.requireNonNull(kind, "kind");
    slideNumbers = List.copyOf(slideNumbers);
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(tag, "tag");
    Objects.requireNonNull(lack, "lack");
    keys = List.copyOf(keys);
    Objects.requireNonNull(file, "file");
    Objects.requireNonNull(anchor, "anchor");
  }

  /** A problem that is not about a box's anchoring. */
  public Problem(
      Kind kind,
      List<Integer> slideNumbers,
      String subject,
      Optional<String> tag,
      Optional<Lack> lack,
      List<String> keys,
      Optional<String> file,
      boolean unknownLayoutKind) {
    this(kind, slideNumbers, subject, tag, lack, keys, file, unknownLayoutKind, Optional.empty());
  }

  /** A problem that names no configuration file. */
  public Problem(
      Kind kind,
      List<Integer> slideNumbers,
      String subject,
      Optional<String> tag,
      Optional<Lack> lack,
      List<String> keys) {
    this(kind, slideNumbers, subject, tag, lack, keys, Optional.empty(), false);
  }

  /**
   * The kinds, in the order their rules appear in the design, each with its group in the report.
   */
  public enum Kind {
    TAG_MISSING(Group.TAGS),
    TAG_NOT_UNIQUE(Group.TAGS),
    TAG_REPEATED(Group.TAGS),
    NO_HYMN_BACKGROUND(Group.TAGS),
    PLACEHOLDER_MISSING(Group.PLACEHOLDERS),
    PLACEHOLDER_UNMEASURABLE(Group.PLACEHOLDERS),
    HYMN_TITLE_NOT_TOP(Group.PLACEHOLDERS),
    FONT_UNMAPPED(Group.FONTS),
    MEASUREMENT_FONT_NOT_BUNDLED(Group.FONTS),
    SETTING_MISSING(Group.SETTINGS),
    VIEWERS_CANNOT_COPY(Group.SHARING);

    private final Group group;

    Kind(Group group) {
      this.group = group;
    }

    Group group() {
      return group;
    }
  }

  /** The report's groups, in the order it lists them (BR5.4). */
  enum Group {
    TAGS,
    PLACEHOLDERS,
    FONTS,
    SETTINGS,
    SHARING
  }

  /** What a measured placeholder can lack. */
  public enum Lack {
    BOX_SIZE,
    FONT
  }
}
