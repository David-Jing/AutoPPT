package autoppt.core.service;

import autoppt.core.model.HymnBlock;
import java.util.List;
import java.util.Objects;

/**
 * A hymn row's copy of the hymn as last seen: its title and blocks. The row uses it when the hymn
 * is no longer in the shared library.
 */
public record HymnCopy(String title, List<HymnBlock> blocks) {
  public HymnCopy {
    Objects.requireNonNull(title, "title");
    blocks = List.copyOf(blocks);
  }
}
