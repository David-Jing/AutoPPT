package autoppt.core.model;

/** Where a placeholder box anchors its text vertically, once the template's inheritance applies. */
public enum Anchor {
  TOP,
  MIDDLE,
  BOTTOM,
  /** The template names an anchoring that the Slides API cannot describe. */
  UNSUPPORTED
}
