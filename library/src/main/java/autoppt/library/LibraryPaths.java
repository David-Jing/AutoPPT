package autoppt.library;

import java.util.regex.Pattern;

/**
 * Which library paths the cache keeps (contract C11). Only {@code hymns/<id>.md} and the YAML files
 * under {@code config/} are kept; every path segment starts with a letter, digit or underscore, so
 * no kept path can hold {@code ..} or start with a dot.
 */
final class LibraryPaths {

  private static final String SEGMENT = "[A-Za-z0-9_][A-Za-z0-9._-]*";
  private static final Pattern HYMN = Pattern.compile("hymns/" + SEGMENT + "\\.md");
  private static final Pattern CONFIG =
      Pattern.compile("config/(?:" + SEGMENT + "/)*" + SEGMENT + "\\.ya?ml");

  private LibraryPaths() {}

  /** True for a path the cache keeps. */
  static boolean isKept(String path) {
    return isHymn(path) || CONFIG.matcher(path).matches();
  }

  static boolean isHymn(String path) {
    return HYMN.matcher(path).matches();
  }
}
