package autoppt.core.model;

import java.util.List;

/**
 * One block of a hymn file: its lines, as written (contract C6). Blocks are separated by blank
 * lines in the file and have no header (U3 Q6).
 */
public record HymnBlock(List<String> lines) {
  public HymnBlock {
    lines = List.copyOf(lines);
  }
}
