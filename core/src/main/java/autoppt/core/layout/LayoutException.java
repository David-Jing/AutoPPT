package autoppt.core.layout;

/** A row that cannot be laid out; the message is the plain reason shown on the row. */
public final class LayoutException extends Exception {

  private static final long serialVersionUID = 1L;

  /** The reason when the box size or the font cannot be measured (R20). */
  public static final String CANNOT_MEASURE = autoppt.core.Messages.get("layout.cannotMeasure");

  /** A layout failure whose message is the plain line shown beside the row. */
  public LayoutException(String plainReason) {
    super(plainReason);
  }
}
