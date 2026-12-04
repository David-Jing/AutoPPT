package autoppt.core.model;

import java.util.List;
import java.util.Objects;

/** The slides of one row, in order (contract C4). */
public record PlannedRow(RowId row, List<PlannedSlide> slides) {
  public PlannedRow {
    Objects.requireNonNull(row, "row");
    slides = List.copyOf(slides);
  }
}
