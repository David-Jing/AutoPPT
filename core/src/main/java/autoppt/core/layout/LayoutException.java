package autoppt.core.layout;

/** A row that cannot be laid out; the message is the plain reason shown on the row. */
public final class LayoutException extends Exception {

  private static final long serialVersionUID = 1L;

  /** The reason when the box size or the font cannot be measured (R20). */
  public static final String CANNOT_MEASURE = autoppt.core.Messages.get("layout.cannotMeasure");

  public LayoutException(String plainReason) {
    super(plainReason);
  }
}
