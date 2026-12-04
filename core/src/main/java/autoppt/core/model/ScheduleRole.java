package autoppt.core.model;

import java.util.Objects;

/**
 * One role of the template's schedule table (contract C5, C10).
 *
 * @param label the left-column text
 * @param placeholderKey the key used in {@code PlannedSlide.replacements}
 */
public record ScheduleRole(String label, String placeholderKey) {
  public ScheduleRole {
    Objects.requireNonNull(label, "label");
    Objects.requireNonNull(placeholderKey, "placeholderKey");
  }
}
