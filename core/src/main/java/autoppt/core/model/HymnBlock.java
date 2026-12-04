package autoppt.core.model;

import java.util.List;
import java.util.Objects;

/** One block of a hymn file: its header line, such as "[v1]", and its lines (contract C6). */
public record HymnBlock(String header, List<String> lines) {
  public HymnBlock {
    Objects.requireNonNull(header, "header");
    lines = List.copyOf(lines);
  }
}
