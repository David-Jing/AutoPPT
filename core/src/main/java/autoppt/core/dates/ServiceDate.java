package autoppt.core.dates;

import java.time.LocalDate;
import java.util.Objects;

/**
 * The coming Sunday and the dates derived from it (FR3.2, FR10.2; BR7.3, BR7.4).
 *
 * @param serviceDate today if it is Sunday, otherwise the next Sunday
 * @param nextWeekDate the Sunday after {@code serviceDate}
 * @param headerText {@code serviceDate} written out, as in "September 27th, 2026"
 */
public record ServiceDate(LocalDate serviceDate, LocalDate nextWeekDate, String headerText) {
  public ServiceDate {
    Objects.requireNonNull(serviceDate, "serviceDate");
    Objects.requireNonNull(nextWeekDate, "nextWeekDate");
    Objects.requireNonNull(headerText, "headerText");
  }
}
