package autoppt.core.hymns;

/**
 * What a hymn action does in the shared library: Save for everyone ({@code SAVE} a shared hymn,
 * {@code ADD} a new one) or Delete for everyone.
 */
public enum ShareKind {
  SAVE,
  ADD,
  DELETE
}
