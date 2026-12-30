package autoppt.core.hymns;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * A new hymn's id (functional-spec R7; security-design S3; AC7.4.2, AC7.4.3). Added 2026-12-29,
 * u5-hymns-and-sharing code-generation, Step 1. Written before the code.
 */
class HymnIdsTest {

  private static String make(String title, String... taken) {
    return HymnIds.make(title, Set.of(taken), new Random(7));
  }

  @Test
  void theTitleIsLowerCaseWithItsWordsJoinedByHyphens() {
    assertThat(make("Love Incarnate")).isEqualTo("love-incarnate");
  }

  @Test
  void accentsAreRemoved() {
    assertThat(make("\u00C9toile de No\u00EBl, Se\u00F1or")).isEqualTo("etoile-de-noel-senor");
  }

  @Test
  void eachRunOfOtherCharactersIsOneHyphenAndNoneIsLeftAtEitherEnd() {
    assertThat(make("  'Tis -- So Sweet! (No. 2) \u8DB3 ")).isEqualTo("tis-so-sweet-no-2");
  }

  @Test
  void aTakenIdGetsTheNextFreeNumber() {
    assertThat(make("Love Incarnate", "love-incarnate")).isEqualTo("love-incarnate-2");
    assertThat(make("Love Incarnate", "love-incarnate", "love-incarnate-2"))
        .isEqualTo("love-incarnate-3");
  }

  @Test
  void anIdThatDiffersOnlyByCaseIsTaken() {
    assertThat(make("LOVE INCARNATE", "Love-Incarnate")).isEqualTo("love-incarnate-2");
  }

  @Test
  void aTitleWithNoLatinLettersOrDigitsGetsARandomId() {
    assertThat(make("\u5947\u7570\u6069\u5178")).matches("hymn-[a-z0-9]{6}");
    assertThat(make("?! ... --")).matches("hymn-[a-z0-9]{6}");
  }

  @Test
  void aRandomIdThatIsTakenIsMadeAgain() {
    String first = make("\u5947\u7570\u6069\u5178");

    String second = make("\u5947\u7570\u6069\u5178", first);

    assertThat(second).matches("hymn-[a-z0-9]{6}").isNotEqualTo(first);
  }

  @ParameterizedTest
  @ValueSource(strings = {"love-incarnate", "hymn-a1b2c3", "a", "10000-reasons"})
  void anIdOfLowerCaseLettersDigitsAndSingleHyphensIsValid(String id) {
    assertThat(HymnIds.isValid(id)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"", "a/b", "../config", "a.b", "Love", "-a", "a-", "a--b", "a b", "\u5947", "a\n"})
  void anyOtherIdIsNotValid(String id) {
    assertThat(HymnIds.isValid(id)).isFalse();
  }
}
