package autoppt.core.hymns;

import autoppt.core.model.HymnBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Typed lyrics and their blocks, split as a hymn file's are (functional-spec R1, R5; FR7.6;
 * contract C6): one or more blank lines (empty or only white space) end a block, and every other
 * line is kept as written, without trailing white space. Added 2026-12-29, u5-hymns-and-sharing
 * code-generation, Step 2.
 */
public final class HymnLyrics {

  private HymnLyrics() {}

  /** The blocks of the typed text, in order. A CRLF line end reads as LF. */
  public static List<HymnBlock> blocks(String typed) {
    List<HymnBlock> blocks = new ArrayList<>();
    List<String> block = new ArrayList<>();
    for (String line : typed.split("\n", -1)) {
      if (!line.isBlank()) {
        // Also drops the CR of a CRLF line end.
        block.add(line.stripTrailing());
      } else if (!block.isEmpty()) {
        blocks.add(new HymnBlock(block));
        block = new ArrayList<>();
      }
    }
    if (!block.isEmpty()) {
      blocks.add(new HymnBlock(block));
    }
    return List.copyOf(blocks);
  }

  /** The blocks as typed text, with one blank line between them. */
  public static String text(List<HymnBlock> blocks) {
    return blocks.stream()
        .map(block -> String.join("\n", block.lines()))
        .collect(Collectors.joining("\n\n"));
  }

  /** Whether the typed text holds exactly these blocks. */
  public static boolean sameBlocks(String typed, List<HymnBlock> blocks) {
    return blocks(typed).equals(blocks);
  }

  /** Whether the text is more than white space (R5). */
  public static boolean showsSomething(String typed) {
    return !typed.isBlank();
  }
}
