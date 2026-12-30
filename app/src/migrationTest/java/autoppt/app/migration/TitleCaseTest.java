package autoppt.app.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class TitleCaseTest {

  @Test
  void eachWordStartsWithACapitalAndTheRestIsLowerCase() {
    assertThat(TitleCase.of("HE WILL HOLD ME FAST")).isEqualTo("He Will Hold Me Fast");
    assertThat(TitleCase.of("  lord,   I LIFT your NAME on high "))
        .isEqualTo("Lord, I Lift Your Name on High");
  }

  @Test
  void smallWordsStayLowerCaseUnlessTheyComeFirst() {
    assertThat(TitleCase.of("WHAT A FRIEND WE HAVE IN JESUS"))
        .isEqualTo("What a Friend We Have in Jesus");
    assertThat(TitleCase.of("THE POWER OF THE CROSS")).isEqualTo("The Power of the Cross");
    assertThat(TitleCase.of("AND CAN IT BE")).isEqualTo("And Can It Be");
    assertThat(TitleCase.of("... a MIGHTY FORTRESS")).isEqualTo("... A Mighty Fortress");
  }

  @Test
  void theCounterIsRemoved() {
    assertThat(TitleCase.of("AMAZING GRACE (1/3)")).isEqualTo("Amazing Grace");
    assertThat(TitleCase.of("奇異恩典\uFF081/2\uFF09")).isEqualTo("奇異恩典");
  }

  @Test
  void aWordWithNoLatinLettersIsKeptAsWritten() {
    assertThat(TitleCase.of("奇異恩典 AMAZING GRACE")).isEqualTo("奇異恩典 Amazing Grace");
    assertThat(TitleCase.of("10,000 REASONS")).isEqualTo("10,000 Reasons");
  }

  @Test
  void punctuationBeforeAWordDoesNotStopItsCapital() {
    assertThat(TitleCase.of("\u201CHOLY\u201D (REPRISE) 1ST VERSE (THE) LORD\u2019S"))
        .isEqualTo("\u201CHoly\u201D (Reprise) 1st Verse (the) Lord\u2019s");
  }

  @Test
  void theSpellingsThatStillDifferAfterTitleCaseBecomeOtherTitles() {
    assertThat(
            TitleCase.otherTitles(
                "Amazing Grace",
                List.of("AMAZING GRACE", "Amazing Grace!", "amazing grace!", "AmazingGrace")))
        .containsExactly("Amazing Grace!", "Amazinggrace");
    assertThat(TitleCase.otherTitles("Amazing Grace", List.of("AMAZING GRACE"))).isEmpty();
  }
}
