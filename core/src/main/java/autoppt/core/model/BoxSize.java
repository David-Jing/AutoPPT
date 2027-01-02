package autoppt.core.model;

/**
 * The size of a placeholder box and the font size of its text, in points, which the layout needs to
 * decide what fits.
 */
public record BoxSize(double widthPt, double heightPt, double fontSizePt) {
  public BoxSize {
    if (!(widthPt > 0) || !(heightPt > 0) || !(fontSizePt > 0)) {
      throw new IllegalArgumentException("box width, height and font size must be positive");
    }
  }
}
