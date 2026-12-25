package autoppt.app.ui;

import java.util.Objects;
import java.util.Optional;

/**
 * The status symbol at the start of a line of text ({@code ⚠}, {@code ✔}, {@code ✖} or {@code ❌},
 * then a space), taken off so a screen can show a {@link StatusIcon} in its place. The text in the
 * resource files, the log and anything copied keep the symbol. No Swing is used here. Added
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2.
 */
public final class Status {

  /** After a symbol, asks for its emoji form; it goes with the symbol. */
  private static final char VARIATION_SELECTOR = '\ufe0f';

  private Status() {}

  /**
   * A line as a screen shows it.
   *
   * @param icon the icon in place of the symbol; empty for none
   * @param text the line without the symbol and its space
   */
  public record Split(Optional<StatusIcon> icon, String text) {
    public Split {
      Objects.requireNonNull(icon, "icon");
      Objects.requireNonNull(text, "text");
    }
  }

  /** The line's own icon and the rest of it; a line with no symbol is unchanged. */
  public static Split split(String line) {
    if (line.isEmpty()) {
      return new Split(Optional.empty(), line);
    }
    StatusIcon icon =
        switch (line.charAt(0)) {
          case '\u26a0' -> StatusIcon.WARNING;
          case '\u2714' -> StatusIcon.DONE;
          case '\u2716', '\u274c' -> StatusIcon.PROBLEM;
          default -> null;
        };
    int space = line.length() > 1 && line.charAt(1) == VARIATION_SELECTOR ? 2 : 1;
    if (icon == null || line.length() <= space || line.charAt(space) != ' ') {
      return new Split(Optional.empty(), line);
    }
    return new Split(Optional.of(icon), line.substring(space + 1));
  }

  /** The line without its own symbol, to be shown with the icon asked for. */
  public static Split splitAs(String line, StatusIcon icon) {
    return new Split(Optional.of(icon), split(line).text());
  }
}
