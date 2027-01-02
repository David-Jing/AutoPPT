package autoppt.app.ui;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * How the screens write a date: "Sunday 22 Nov 2026", the day name, the day, the short month and
 * the year.
 */
public final class Dates {

  /** The pattern, also used by the date picker's own editor. */
  public static final String PATTERN = "EEEE d MMM yyyy";

  /** English names, as every screen is in English. */
  public static final Locale LOCALE = Locale.US;

  private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern(PATTERN, LOCALE);

  private Dates() {}

  public static String display(LocalDate date) {
    return FORMAT.format(date);
  }

  /**
   * Every day of 28 years as written, which holds every day name with every day and month: what the
   * date picker measures to find its widest text.
   */
  public static List<String> everyDisplay() {
    LocalDate first = LocalDate.of(2024, 1, 1);
    return first.datesUntil(first.plusYears(28)).map(Dates::display).toList();
  }
}
