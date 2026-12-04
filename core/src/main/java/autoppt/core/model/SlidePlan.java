package autoppt.core.model;

import java.util.List;
import java.util.Objects;

/**
 * The seam between layout and Google (contract C4). U2 freezes this shape; a change to its fields
 * is a U2 change.
 */
public record SlidePlan(String planId, String templateId, List<PlannedRow> rows) {
  public SlidePlan {
    Objects.requireNonNull(planId, "planId");
    Objects.requireNonNull(templateId, "templateId");
    rows = List.copyOf(rows);
  }
}
