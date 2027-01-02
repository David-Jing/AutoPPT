package autoppt.core.model;

import java.util.List;

/**
 * One block of a hymn file: its lines, as written. Blocks are separated by blank lines in the file
 * and have no header.
 */
public record HymnBlock(List<String> lines) {
  public HymnBlock {
    lines = List.copyOf(lines);
  }
}
