package autoppt.core.startup;

import java.time.Duration;
import java.util.Objects;

/** How long one start-up step took, and whether it went over its budget (performance-design D6). */
public record StepTiming(String step, Duration took, Duration budget) {
  public StepTiming {
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(took, "took");
    Objects.requireNonNull(budget, "budget");
  }

  public boolean overBudget() {
    return took.compareTo(budget) > 0;
  }
}
