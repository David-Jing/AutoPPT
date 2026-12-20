package autoppt.core.layout;

import java.util.Objects;

/**
 * A row that cannot be laid out. The message is the plain reason shown on the row; {@link
 * #reason()} and {@link #detail()} say why, for the log only. The detail never holds passage text,
 * the reference or a secret: only template facts such as a font name or box sizes.
 */
public final class LayoutException extends Exception {

  private static final long serialVersionUID = 1L;

  /** The reason when the box size or the font cannot be measured (R20). */
  public static final String CANNOT_MEASURE = autoppt.core.Messages.get("layout.cannotMeasure");

  /** Why the slide could not be measured, as a stable code for the log. */
  public enum Reason {
    /** No template slide has the row's tag. */
    TAG_MISSING,
    /** The tagged slide has no {@code {Text}} placeholder. */
    TEXT_PLACEHOLDER_MISSING,
    /** A title is planned but the tagged slide has no {@code {Title}} placeholder. */
    TITLE_PLACEHOLDER_MISSING,
    /** A hymn row is laid out but the template has no hymn background slide (BR4.6, BR8.2). */
    HYMN_BACKGROUND_MISSING,
    /**
     * The {@code {Text}} placeholder has no box size or no font size, or layout.yaml has no value
     * the box's size needs (the detail names it as {@code missing=<key>}).
     */
    BOX_SIZE_MISSING,
    /** The {@code {Text}} placeholder's font family is not set anywhere in the template. */
    FONT_FAMILY_MISSING,
    /**
     * fonts.yaml has no measurement font for the placeholder's font, or no lineHeight or widthScale
     * for it (the detail names it as {@code missing=<key>}).
     */
    FONT_FAMILY_UNKNOWN,
    /** fonts.yaml names a measurement font that is not bundled. */
    MEASUREMENT_FONT_MISSING,
    /** The box is lower than one line, or narrower than the side insets and the verse start. */
    BOX_TOO_SMALL,
    /** Every verse ESV returned for a piece lies outside the range it parsed (BR2.8). */
    ESV_OMITS,
    /** A piece's parsed ranges run from one book into another (BR2.9, U3 Q22). */
    CROSSES_BOOKS
  }

  private final Reason reason;
  private final String detail;

  /**
   * A "Couldn't measure the slide" failure with its reason and a detail for the log.
   *
   * @param detail template facts only, never passage text; empty when there is nothing to add
   */
  public LayoutException(Reason reason, String detail) {
    this(reason, CANNOT_MEASURE, detail);
  }

  private LayoutException(Reason reason, String message, String detail) {
    super(message);
    this.reason = Objects.requireNonNull(reason, "reason");
    this.detail = Objects.requireNonNull(detail, "detail");
  }

  /**
   * BR2.8: "The ESV leaves out '<reference>'. Choose another verse." The reference is the piece as
   * typed, shown on the row as a reference not found is; the detail is empty.
   */
  public static LayoutException esvOmits(String reference) {
    return new LayoutException(
        Reason.ESV_OMITS, autoppt.core.Messages.get("layout.esvOmits", reference), "");
  }

  /**
   * BR2.9 (U3 Q22): "A passage can't run from one book into the next. Split it with ';' (for
   * example 'Genesis 50; Exodus 1')." The detail is empty.
   */
  public static LayoutException crossesBooks() {
    return new LayoutException(
        Reason.CROSSES_BOOKS, autoppt.core.Messages.get("layout.crossesBooks"), "");
  }

  /** Why the slide could not be measured. */
  public Reason reason() {
    return reason;
  }

  /** Template facts for the log, such as {@code family=Arial}; empty when there are none. */
  public String detail() {
    return detail;
  }
}
