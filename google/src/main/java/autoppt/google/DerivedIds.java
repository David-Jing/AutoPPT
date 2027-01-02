package autoppt.google;

import autoppt.core.model.RowId;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * The object id of each new element of a row: derived from the source element id, the row id and
 * the slide's position in the row. {@code duplicateObject} is given these ids so the later requests
 * in the same batch can name the new slide and shapes. The same row always gets the same ids, so a
 * retry of a batch that already went through fails with {@code _400_ID_NOT_UNIQUE} rather than
 * making the slides twice. Every id is 5 to 50 characters and matches {@code
 * [a-zA-Z0-9_][a-zA-Z0-9_-:]*}. The row id is always written as a stable hash, because it may hold
 * any character; a source id that is long or holds other characters is shortened by a stable hash
 * too.
 */
final class DerivedIds {

  static final int LONGEST = 50;
  static final Pattern ALLOWED = Pattern.compile("[a-zA-Z0-9_][a-zA-Z0-9_\\-:]*");

  /** Longest source id kept as written: "ap" + 12 + "_" + up to 4 digits + "_" + 30 = 50. */
  private static final int LONGEST_SOURCE = 30;

  private DerivedIds() {}

  static String derive(String sourceId, RowId row, int slideIndex) {
    if (slideIndex < 0 || slideIndex > 9_999) {
      throw new IllegalArgumentException("slide index out of range");
    }
    String rowPart = hash(row.value(), 12);
    String sourcePart =
        sourceId.length() <= LONGEST_SOURCE && ALLOWED.matcher(sourceId).matches()
            ? sourceId
            : "h" + hash(sourceId, 16);
    return "ap" + rowPart + "_" + slideIndex + "_" + sourcePart;
  }

  private static String hash(String value, int hexChars) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest).substring(0, hexChars);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
