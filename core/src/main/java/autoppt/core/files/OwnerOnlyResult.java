package autoppt.core.files;

/**
 * Whether a folder was limited to the current user (security-design S1; added 2026-12-05, review
 * S-08). Kept for U4's support details; the WARN line is written as well.
 */
public enum OwnerOnlyResult {
  /** Only the current user has access. */
  LIMITED,
  /** The folder could not be limited and keeps the access it inherited from its parent. */
  INHERITED_ACCESS;

  /** The worse of the two results. */
  public OwnerOnlyResult worst(OwnerOnlyResult other) {
    return this == INHERITED_ACCESS || other == INHERITED_ACCESS ? INHERITED_ACCESS : LIMITED;
  }
}
