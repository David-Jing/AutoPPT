package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * How the screens write a date (frontend-components MainWindow, ScheduleEditor). Added 2026-12-25,
 * u4-service-builder code-generation, Step 16. Written after the code.
 */
class DatesTest {

  @Test
  void aDateIsTheDayNameTheDayTheShortMonthAndTheYearInEnglish() {
    assertThat(Dates.display(LocalDate.of(2026, 11, 22))).isEqualTo("Sunday 22 Nov 2026");
    assertThat(Dates.display(LocalDate.of(2026, 9, 6))).isEqualTo("Sunday 6 Sep 2026");
  }

  /** Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback. */
  @Test
  void everyDisplayHoldsTheLongestDayNameWithATwoDigitDayOfEveryMonth() {
    assertThat(Dates.everyDisplay())
        .contains("Sunday 22 Nov 2026", "Wednesday 30 Sep 2026", "Wednesday 29 Feb 2040");
    assertThat(Dates.everyDisplay()).allMatch(text -> text.length() <= 21);
  }
}
