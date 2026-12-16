package autoppt.core.dates;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.Style;
import autoppt.core.model.StyledRange;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ServiceDatesTest {

  private static final ZoneId LOS_ANGELES = ZoneId.of("America/Los_Angeles");

  /** A clock fixed at the given local date and time in the given zone. */
  private static Clock clockAt(LocalDateTime local, ZoneId zone) {
    return Clock.fixed(local.atZone(zone).toInstant(), zone);
  }

  private static ServiceDate serviceDateOn(LocalDate day) {
    return new ServiceDates(clockAt(day.atTime(10, 0), LOS_ANGELES)).today();
  }

  @Test
  void sundayGivesItself() {
    LocalDate sunday = LocalDate.of(2026, 9, 27);
    assertThat(sunday.getDayOfWeek()).isEqualTo(DayOfWeek.SUNDAY);

    assertThat(serviceDateOn(sunday).serviceDate()).isEqualTo(sunday);
  }

  @Test
  void wednesdayGivesTheComingSunday() {
    LocalDate wednesday = LocalDate.of(2026, 9, 23);
    assertThat(wednesday.getDayOfWeek()).isEqualTo(DayOfWeek.WEDNESDAY);

    assertThat(serviceDateOn(wednesday).serviceDate()).isEqualTo(LocalDate.of(2026, 9, 27));
  }

  @Test
  void theClockZoneDecidesNearMidnight() {
    // Sunday 23:30 in Los Angeles is already Monday 06:30 in UTC.
    LocalDateTime lateSunday = LocalDateTime.of(2026, 9, 27, 23, 30);
    Clock losAngeles = clockAt(lateSunday, LOS_ANGELES);
    Clock utc = Clock.fixed(losAngeles.instant(), ZoneOffset.UTC);
    assertThat(LocalDate.now(utc).getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);

    assertThat(new ServiceDates(losAngeles).today().serviceDate())
        .isEqualTo(LocalDate.of(2026, 9, 27));
    assertThat(new ServiceDates(utc).today().serviceDate()).isEqualTo(LocalDate.of(2026, 10, 4));
  }

  @ParameterizedTest
  @CsvSource({"2026-08-31, 2026-09-06", "2026-12-28, 2027-01-03"})
  void aMondayAtAMonthOrYearEndGivesTheSundayAfterIt(LocalDate monday, LocalDate sunday) {
    assertThat(monday.getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
    assertThat(sunday.getDayOfWeek()).isEqualTo(DayOfWeek.SUNDAY);

    assertThat(serviceDateOn(monday).serviceDate()).isEqualTo(sunday);
  }

  @Test
  void nextWeekIsSevenDaysAfterTheServiceDate() {
    ServiceDate date = serviceDateOn(LocalDate.of(2026, 12, 28));

    assertThat(date.nextWeekDate()).isEqualTo(LocalDate.of(2027, 1, 10));
    assertThat(date.nextWeekDate()).isEqualTo(date.serviceDate().plusDays(7));
  }

  @Test
  void headerTextIsTheServiceDateWrittenOut() {
    ServiceDate date = serviceDateOn(LocalDate.of(2026, 9, 24));

    assertThat(date.headerText()).isEqualTo("September 27th, 2026");
    assertThat(ServiceDates.text(LocalDate.of(2026, 9, 27))).isEqualTo("September 27th, 2026");
  }

  @ParameterizedTest
  @CsvSource({
    "1, st", "2, nd", "3, rd", "4, th", "10, th", "11, th", "12, th", "13, th", "20, th", "21, st",
    "22, nd", "23, rd", "30, th", "31, st"
  })
  void ordinalEndings(int day, String ending) {
    LocalDate date = LocalDate.of(2026, 10, day);

    String text = ServiceDates.text(date);
    StyledRange range = ServiceDates.endingRange(date, "{Text}", 0);

    assertThat(text).isEqualTo("October " + day + ending + ", 2026");
    assertThat(text.substring(range.start(), range.end())).isEqualTo(ending);
  }

  @Test
  void endingRangeCoversExactlyTheEndingAsSuperscript() {
    LocalDate date = LocalDate.of(2026, 9, 27);

    assertThat(ServiceDates.endingRange(date, "{Text}", 0))
        .isEqualTo(new StyledRange("{Text}", 12, 14, new Style.Superscript()));
    assertThat(ServiceDates.endingRange(date, "{Text}", 5))
        .isEqualTo(new StyledRange("{Text}", 17, 19, new Style.Superscript()));
  }
}
