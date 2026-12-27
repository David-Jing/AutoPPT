package autoppt.app.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The items in the text of "Edit all…" (first "Paste several…"): the text is split at blank lines
 * (one or more lines that are empty or hold only whitespace), each part is trimmed and keeps its
 * single line breaks, and empty parts are dropped. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 10-11. Whitespace here includes no-break and other Unicode
 * spaces and invisible format characters such as a zero-width space, as in the slide layout's rule
 * for whether an item has text (Changed 2026-12-25, u4-service-builder code-generation, Step 20
 * review fixes).
 */
public final class PastedItems {

  private PastedItems() {}

  /**
   * The items as the "Edit all…" box shows them: one blank line between items, items that hold only
   * spaces left out. {@link #split} gives the same items back for items with no blank line inside
   * and no spaces at their ends. Added 2026-12-26, u4-service-builder code-generation, Step 20
   * feedback 15-20.
   */
  public static String join(List<String> items) {
    return items.stream()
        .filter(item -> !stripped(item).isEmpty())
        .collect(Collectors.joining("\n\n"));
  }

  /**
   * What "Done" in the box asks for: empty when the box is exactly as it opened, so the items stay
   * as they are, an item with a blank line inside among them; otherwise the box's text as {@link
   * #split} gives it, which is no items for an emptied box. Changed 2026-12-26, u4-service-builder
   * code-generation, review-03 answers.
   */
  public static Optional<List<String>> edited(String opened, String done) {
    return done.equals(opened) ? Optional.empty() : Optional.of(split(done));
  }

  /** The items in the order pasted; none when the text holds only spaces. */
  public static List<String> split(String pasted) {
    String[] lines = pasted.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
    List<String> items = new ArrayList<>();
    StringBuilder part = new StringBuilder();
    for (String line : lines) {
      if (line.codePoints().allMatch(PastedItems::isSpace)) {
        end(items, part);
      } else {
        part.append(line).append('\n');
      }
    }
    end(items, part);
    return List.copyOf(items);
  }

  private static void end(List<String> items, StringBuilder part) {
    String item = stripped(part.toString());
    if (!item.isEmpty()) {
      items.add(item);
    }
    part.setLength(0);
  }

  /** The text without the spaces at its ends. */
  private static String stripped(String text) {
    int start = 0;
    int end = text.length();
    while (start < end && isSpace(text.codePointAt(start))) {
      start += Character.charCount(text.codePointAt(start));
    }
    while (end > start && isSpace(text.codePointBefore(end))) {
      end -= Character.charCount(text.codePointBefore(end));
    }
    return text.substring(start, end);
  }

  /**
   * Whether the character shows nothing: whitespace, a no-break or other Unicode space, or an
   * invisible format character. The tag characters that end a flag emoji such as Scotland's are
   * format characters too, and are kept.
   */
  private static boolean isSpace(int c) {
    return Character.isWhitespace(c)
        || Character.isSpaceChar(c)
        || (Character.getType(c) == Character.FORMAT && (c < 0xE0000 || c > 0xE007F));
  }
}
