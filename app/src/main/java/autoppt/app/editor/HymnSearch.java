package autoppt.app.editor;

import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.core.service.HymnCopy;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The rules of the hymn drop-down's search (frontend-components HymnEditor, AC7.1.1), with no Swing
 * in it. Added 2026-12-25, u4-service-builder code-generation, Step 16.
 */
public final class HymnSearch {

  private HymnSearch() {}

  /**
   * The hymns whose title, other titles or first line hold the typed text, ignoring case and
   * surrounding spaces, in library order. Empty text matches every hymn.
   */
  public static List<Hymn> filter(List<Hymn> hymns, String typed) {
    String wanted = normal(typed);
    List<Hymn> found = new ArrayList<>();
    for (Hymn hymn : hymns) {
      if (wanted.isEmpty() || matches(hymn, wanted)) {
        found.add(hymn);
      }
    }
    return List.copyOf(found);
  }

  private static boolean matches(Hymn hymn, String wanted) {
    if (normal(hymn.title()).contains(wanted)) {
      return true;
    }
    for (String alias : hymn.aliases()) {
      if (normal(alias).contains(wanted)) {
        return true;
      }
    }
    return normal(firstLine(hymn)).contains(wanted);
  }

  private static String firstLine(Hymn hymn) {
    for (HymnBlock block : hymn.blocks()) {
      if (!block.lines().isEmpty()) {
        return block.lines().getFirst();
      }
    }
    return "";
  }

  private static String normal(String text) {
    return text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
  }

  /** The lyrics as shown: each line as written, a blank line between blocks. */
  public static String lyrics(HymnCopy copy) {
    List<String> blocks = new ArrayList<>();
    for (HymnBlock block : copy.blocks()) {
      blocks.add(String.join("\n", block.lines()));
    }
    return String.join("\n\n", blocks);
  }
}
