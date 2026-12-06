package autoppt.core.log;

import java.util.regex.Pattern;

/**
 * Turns text the user typed, such as a passage reference, into a value for a log line
 * (functional-spec R3, FR15.4 as changed 2026-12-05: the reference the user typed and a validated
 * canonical reference may be logged; the passage text the service returned never; secrets never).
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

  /** A range dash: a hyphen or an en dash. */
  private static final String DASH = "[-\u2013]";

  /**
   * One ESV canonical reference: an optional book number 1 to 3 and a space; a book name of letters
   * of any script with single spaces; a space and a chapter (ASCII digits); optionally {@code
   * :verse}; optionally a range to {@code verse} or {@code chapter:verse}; then any number of
   * {@code , verse} items. A whole book (no chapter) does not match.
   */
  private static final String ONE_REFERENCE =
      "(?:[1-3] )?\\p{L}+(?: \\p{L}+)* [0-9]+(?::[0-9]+)?"
          + "(?:"
          + DASH
          + "[0-9]+(?::[0-9]+)?)?"
          + "(?:, [0-9]+)*";

  /** One or more references joined by {@code "; "}, matched against the whole value. */
  private static final Pattern REFERENCE =
      Pattern.compile(ONE_REFERENCE + "(?:; " + ONE_REFERENCE + ")*");

  /**
   * The canonical reference a service returned as {@code canonical="..."}, or {@code
   * canonical=invalid} when it does not have the shape of a reference (changed 2026-12-05, RB-05).
   * A reference is at most {@value #MOST_CHARACTERS} characters (code points) and, as a whole, is
   * one or more references joined by {@code "; "}, each an optional book number 1 to 3, a book name
   * of letters and single spaces, a chapter, optionally {@code :verse}, optionally a range with
   * {@code -} or an en dash to a verse or {@code chapter:verse}, and any {@code , verse} items; for
   * example {@code John 3:16}, {@code Genesis 1:1–2:3} or {@code Psalm 23; Romans 8:28}. Anything
   * else, such as passage text, a whole book, a line break or an empty value, is invalid and none
   * of it is logged. A valid value still goes through {@link #quoted}, so the redactor runs on it.
   */
  public static String canonical(String returned) {
    return looksLikeReference(returned) ? "canonical=" + quoted(returned) : "canonical=invalid";
  }

  private static boolean looksLikeReference(String text) {
    if (text == null || text.codePointCount(0, text.length()) > MOST_CHARACTERS) {
      return false;
    }
    return REFERENCE.matcher(text).matches();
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
