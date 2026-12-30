package autoppt.core.hymns;

/**
 * What a hymn action does in the shared library: Save for everyone ({@code SAVE} a shared hymn,
 * {@code ADD} a new one) or Delete for everyone (U5 performance-design D2). Added 2026-12-29,
 * u5-hymns-and-sharing code-generation, Step 5.
 */
public enum ShareKind {
  SAVE,
  ADD,
  DELETE
}
