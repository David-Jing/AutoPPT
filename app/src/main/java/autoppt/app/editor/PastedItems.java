package autoppt.app.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * The items in text pasted into "Paste several…": the text is split at blank lines (one or more
 * lines that are empty or hold only whitespace), each part is trimmed and keeps its single line
 * breaks, and empty parts are dropped. Added 2026-12-25, u4-service-builder code-generation, Step
 * 20 feedback 10-11.
 */
public final class PastedItems {

  private PastedItems() {}

  /** The items in the order pasted; none when the text holds only whitespace. */
  public static List<String> split(String pasted) {
    String[] lines = pasted.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
    List<String> items = new ArrayList<>();
    StringBuilder part = new StringBuilder();
    for (String line : lines) {
      if (line.isBlank()) {
        end(items, part);
      } else {
        part.append(line).append('\n');
      }
    }
    end(items, part);
    return List.copyOf(items);
  }

  private static void end(List<String> items, StringBuilder part) {
    String item = part.toString().strip();
    if (!item.isEmpty()) {
      items.add(item);
    }
    part.setLength(0);
  }
}
