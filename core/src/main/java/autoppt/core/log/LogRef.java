package autoppt.core.log;

/**
 * Turns text the user typed, such as a passage reference, into a value for a log line
 * (functional-spec R3, FR15.4 as changed 2026-12-06, S9: the reference the user typed and the
 * canonical reference ESV returned may be logged, each cleaned to one line of at most 100
 * characters; exception messages and reply bodies never; secrets never).
 *
 * <p>The text is cleaned in this order: control characters ({@link Character#isISOControl}) and the
 * line and paragraph separators are removed, so a typed value cannot start a new log line; the ends
 * are trimmed; the {@link Redactor} in {@link RedactorHolder} removes secrets; and the result is
 * cut to {@value #MOST_CHARACTERS} characters (code points), the last three being {@code ...} when
 * it was cut. The redactor runs before the cut, so a secret across the cut is removed whole rather
 * than left half visible. {@link #quoted} then escapes {@code \} and {@code "}, so the escaped
 * value can be a little longer than the limit.
 */
public final class LogRef {

  /** The most characters a cleaned value keeps, including the {@code ...} of a cut. */
  public static final int MOST_CHARACTERS = 100;

  private static final String CUT = "...";

  private LogRef() {}

  /** The typed reference as {@code ref="..."}. */
  public static String of(String typed) {
    return "ref=" + quoted(typed);
  }

  /**
   * The canonical reference a service returned as {@code canonical="..."}, cleaned like a typed
   * one.
   */
  public static String canonical(String returned) {
    return "canonical=" + quoted(returned);
  }

  /** The cleaned text in double quotes, with {@code \} and {@code "} escaped. */
  public static String quoted(String text) {
    return '"' + clean(text).replace("\\", "\\\\").replace("\"", "\\\"") + '"';
  }

  /** The cleaned text: no control characters, trimmed, secrets removed, at most 100 characters. */
  public static String clean(String text) {
    if (text == null) {
      return "";
    }
    StringBuilder kept = new StringBuilder(text.length());
    text.codePoints().filter(c -> !isLineBreaking(c)).forEach(kept::appendCodePoint);
    String redacted = RedactorHolder.get().redact(kept.toString().strip());
    return cut(redacted);
  }

  private static boolean isLineBreaking(int codePoint) {
    return Character.isISOControl(codePoint) || codePoint == '\u2028' || codePoint == '\u2029';
  }

  private static String cut(String text) {
    if (text.codePointCount(0, text.length()) <= MOST_CHARACTERS) {
      return text;
    }
    int end = text.offsetByCodePoints(0, MOST_CHARACTERS - CUT.length());
    return text.substring(0, end) + CUT;
  }
}
