package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * How "Paste several…" splits the pasted text into items. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 10-11; written before the code.
 */
class PastedItemsTest {

  @Test
  void aBlankLineSplitsTwoItems() {
    assertThat(PastedItems.split("Choir at 9\n\nBring a friend"))
        .containsExactly("Choir at 9", "Bring a friend");
  }

  @Test
  void severalBlankLinesSplitAsOneDoes() {
    assertThat(PastedItems.split("Tea\n\n\n\nPrayer\n\n\nChoir"))
        .containsExactly("Tea", "Prayer", "Choir");
  }

  @Test
  void aLineOfSpacesAndTabsCountsAsBlank() {
    assertThat(PastedItems.split("Tea\n  \t \nPrayer")).containsExactly("Tea", "Prayer");
  }

  @Test
  void aSingleLineBreakStaysInsideAnItemAndEachItemIsTrimmed() {
    assertThat(PastedItems.split("  Choir practice\n  Sunday at 9  \n\n\tTea\t"))
        .containsExactly("Choir practice\n  Sunday at 9", "Tea");
  }

  @Test
  void blankLinesBeforeAndAfterTheTextMakeNoItems() {
    assertThat(PastedItems.split("\n\n  \nTea\n\nPrayer\n\n \n")).containsExactly("Tea", "Prayer");
  }

  @Test
  void windowsAndOldMacLineEndsSplitTheSameWay() {
    assertThat(PastedItems.split("Choir\r\nat 9\r\n\r\nTea\r\rPrayer"))
        .containsExactly("Choir\nat 9", "Tea", "Prayer");
  }

  @Test
  void textOfOnlyWhitespaceMakesNoItems() {
    assertThat(PastedItems.split("")).isEmpty();
    assertThat(PastedItems.split("  \n\n\t\r\n ")).isEmpty();
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes. */
  @Test
  void aLineOfNoBreakOtherUnicodeOrZeroWidthSpacesCountsAsBlank() {
    assertThat(
            PastedItems.split(
                "Tea\n\u00a0\nPrayer\n\u2003\u3000\u202f\nChoir\n\u200b\ufeff\u2060\nLunch"))
        .containsExactly("Tea", "Prayer", "Choir", "Lunch");
    assertThat(PastedItems.split("\u00a0\n\n\u200b\n")).isEmpty();
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes. */
  @Test
  void thoseSpacesAreStrippedFromEachItemsEndsButKeptInsideIt() {
    assertThat(
            PastedItems.split("\ufeff\u00a0Tea\u00a0\u200b\n\n\u3000Prayer\u00a0at\u00a09\u2060"))
        .containsExactly("Tea", "Prayer\u00a0at\u00a09");
  }
}
