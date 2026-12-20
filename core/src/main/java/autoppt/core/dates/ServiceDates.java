package autoppt.core.dates;

import autoppt.core.layout.SlideText;
import autoppt.core.model.Style;
import autoppt.core.model.StyledRange;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;
import java.util.Objects;

/**
 * Works out the service date and next week's date from the computer's clock, and writes dates as
 * "September 27th, 2026" with the ordinal ending raised (BR7.3, BR7.4).
 */
public final class ServiceDates {

  private final Clock clock;

  /**
   * @param clock the clock whose zone is the computer's time zone
   */
  public ServiceDates(Clock clock) {
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /**
   * The service date (today if it is Sunday, otherwise the next Sunday, in the clock's zone), the
   * Sunday after it, and the service date written out.
   */
  public ServiceDate today() {
    LocalDate serviceDate =
        LocalDate.now(clock).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
    return new ServiceDate(serviceDate, serviceDate.plusWeeks(1), text(serviceDate));
  }

  /** The date written out in English, as in "September 27th, 2026" (BR7.3). */
  public static String text(LocalDate date) {
    return monthAndDay(date) + ending(date.getDayOfMonth()) + ", " + date.getYear();
  }

  /**
   * The superscript range over the ordinal ending of {@link #text(LocalDate)}, for a placeholder
   * whose text holds the date text starting at character {@code offset}.
   */
  public static StyledRange endingRange(LocalDate date, String placeholder, int offset) {
    int start = offset + monthAndDay(date).length();
    return new StyledRange(
        placeholder, start, start + ending(date.getDayOfMonth()).length(), new Style.Superscript());
  }

  private static String monthAndDay(LocalDate date) {
    return date.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        + " "
        + date.getDayOfMonth();
  }

  private static String ending(int day) {
    if (day >= 11 && day <= 13) {
      return SlideText.TH;
    }
    return switch (day % 10) {
      case 1 -> SlideText.ST;
      case 2 -> SlideText.ND;
      case 3 -> SlideText.RD;
      default -> SlideText.TH;
    };
  }
}
