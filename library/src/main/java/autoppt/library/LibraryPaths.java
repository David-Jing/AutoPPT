package autoppt.library;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * Which library paths the cache keeps, and the file service's version of a file (contract C11).
 * Only {@code hymns/<id>.md} and the YAML files under {@code config/} are kept; every path segment
 * starts with a letter, digit or underscore, so no kept path can hold {@code ..} or start with a
 * dot.
 */
final class LibraryPaths {

  private static final String SEGMENT = "[A-Za-z0-9_][A-Za-z0-9._-]*";
  private static final Pattern HYMN = Pattern.compile("hymns/" + SEGMENT + "\\.md");
  private static final Pattern CONFIG =
      Pattern.compile("config/(?:" + SEGMENT + "/)*" + SEGMENT + "\\.ya?ml");
  private static final Pattern SHA = Pattern.compile("[0-9a-f]{40}");

  private LibraryPaths() {}

  /** True for a path the cache keeps. */
  static boolean isKept(String path) {
    return isHymn(path) || CONFIG.matcher(path).matches();
  }

  static boolean isHymn(String path) {
    return HYMN.matcher(path).matches();
  }

  /** True for a 40-character lowercase hexadecimal SHA. */
  static boolean isSha(String value) {
    return value != null && SHA.matcher(value).matches();
  }

  /**
   * The file service's blob SHA of the content: SHA-1 of {@code "blob <length>\0"} and the bytes.
   */
  static String blobSha(byte[] content) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-1");
      digest.update(("blob " + content.length + "\0").getBytes(StandardCharsets.US_ASCII));
      return HexFormat.of().formatHex(digest.digest(content));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-1 is part of every Java runtime", e);
    }
  }
}
