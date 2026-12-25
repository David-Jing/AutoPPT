package autoppt.app.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The Markdown markers the text box's buttons write (frontend-components TextEditor, U3 Q1 A,
 * FR9.6). Added 2026-12-25, u4-service-builder code-generation, Step 15.
 *
 * <p>Each method takes the box's text and its selection and returns the new text and selection. The
 * box shows the markers as typed. Nothing here knows Swing: the view reads the text area and writes
 * the result back.
 */
public final class TextMarkers {

  /**
   * A text box's text and its selection, {@code start <= end}. With nothing selected, {@code start
   * == end} is the cursor.
   */
  public record Edit(String text, int start, int end) {
    public Edit {
      Objects.requireNonNull(text, "text");
      if (start < 0 || end < start || end > text.length()) {
        throw new IllegalArgumentException("selection outside the text");
      }
    }
  }

  private TextMarkers() {}

  /**
   * Bold: {@code **} before and after the selection; with none, {@code ****} with the cursor in the
   * middle.
   */
  public static Edit bold(Edit edit) {
    return wrap(edit, "**");
  }

  /** Italic: {@code *} before and after the selection, the same way as Bold. */
  public static Edit italic(Edit edit) {
    return wrap(edit, "*");
  }

  /** Bullet list: {@code - } at the start of each selected line, or of the cursor's line. */
  public static Edit bulletList(Edit edit) {
    return eachLine(edit, (line, index) -> "- " + line);
  }

  /**
   * Numbered list: {@code 1. }, {@code 2. }, ... at the start of the selected lines, counting from
   * 1. A line that already starts with a number and a dot is renumbered, so pressing it again after
   * moving lines puts the numbers back in order (FR9.6).
   */
  public static Edit numberedList(Edit edit) {
    return eachLine(edit, (line, index) -> (index + 1) + ". " + withoutNumber(line));
  }

  /**
   * Link: {@code [selected words](address)} in place of the selection, with the cursor after it
   * (frontend-components TextEditor). The address is the one {@link LinkAddress} accepted. Added
   * 2026-12-25, Step 16.
   */
  public static Edit link(Edit edit, String address) {
    String text = edit.text();
    String link = "[" + text.substring(edit.start(), edit.end()) + "](" + address + ")";
    String linked = text.substring(0, edit.start()) + link + text.substring(edit.end());
    int after = edit.start() + link.length();
    return new Edit(linked, after, after);
  }

  private static Edit wrap(Edit edit, String marker) {
    String text = edit.text();
    String wrapped =
        text.substring(0, edit.start())
            + marker
            + text.substring(edit.start(), edit.end())
            + marker
            + text.substring(edit.end());
    // The selected words stay selected inside the markers; with none, the cursor is in the middle.
    return new Edit(wrapped, edit.start() + marker.length(), edit.end() + marker.length());
  }

  /** The line with its leading "N. " removed, when it has one. */
  private static String withoutNumber(String line) {
    int digits = 0;
    while (digits < line.length() && Character.isDigit(line.charAt(digits))) {
      digits++;
    }
    if (digits > 0 && line.startsWith(". ", digits)) {
      return line.substring(digits + 2);
    }
    return line;
  }

  @FunctionalInterface
  private interface LineChange {
    String apply(String line, int index);
  }

  /**
   * Changes every line the selection touches, the cursor's line when nothing is selected, and
   * selects the changed lines.
   */
  private static Edit eachLine(Edit edit, LineChange change) {
    String text = edit.text();
    int first = text.lastIndexOf('\n', edit.start() - 1) + 1;
    // A selection that ends just after a line break does not take in the next line.
    int lastSelected = edit.end() > edit.start() ? edit.end() - 1 : edit.end();
    int afterLast = text.indexOf('\n', Math.max(lastSelected, first));
    int last = afterLast < 0 ? text.length() : afterLast;
    List<String> changed = new ArrayList<>();
    String[] lines = text.substring(first, last).split("\n", -1);
    for (int i = 0; i < lines.length; i++) {
      changed.add(change.apply(lines[i], i));
    }
    String middle = String.join("\n", changed);
    String result = text.substring(0, first) + middle + text.substring(last);
    return new Edit(result, first, first + middle.length());
  }
}
