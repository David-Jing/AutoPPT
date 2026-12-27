package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * How "Edit all…" (first "Paste several…") splits the box's text into items and fills the box.
 * Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11; written before the
 * code. Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20.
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

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. */
  @Test
  void joinedItemsSplitBackIntoTheSameItems() {
    List<String> items =
        List.of("Choir", "Practice\nSunday at 9\n  Bring music", "- one\n- two", "**Tea**");

    assertThat(PastedItems.join(items))
        .isEqualTo("Choir\n\nPractice\nSunday at 9\n  Bring music\n\n- one\n- two\n\n**Tea**");
    assertThat(PastedItems.split(PastedItems.join(items))).isEqualTo(items);
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. */
  @Test
  void blankItemsAreLeftOutOfTheBox() {
    assertThat(PastedItems.join(List.of("Choir", "", "  \n\u00a0", "Tea")))
        .isEqualTo("Choir\n\nTea");
    assertThat(PastedItems.join(List.of())).isEmpty();
    assertThat(PastedItems.join(List.of(""))).isEmpty();
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. */
  @Test
  void anItemWithABlankLineInsideOrSpacesAtItsEndsDoesNotComeBackAsItWas() {
    assertThat(PastedItems.split(PastedItems.join(List.of("Choir\n\nat 9", "  Tea  "))))
        .containsExactly("Choir", "at 9", "Tea");
  }

  // Done in the "Edit all…" box (Changed 2026-12-26, u4-service-builder code-generation, review-03
  // answers; written before the code).

  @Test
  void doneWithTheBoxExactlyAsItOpenedChangesNothing() {
    String opened = PastedItems.join(List.of("Choir\n\nat 9", "Tea"));

    assertThat(PastedItems.edited(opened, opened)).isEmpty();
  }

  @Test
  void doneWithOneCharacterEditedSplitsTheBoxAgain() {
    String opened = PastedItems.join(List.of("Choir\n\nat 9"));

    assertThat(PastedItems.edited(opened, "Choir\n\nat 8")).contains(List.of("Choir", "at 8"));
  }

  @Test
  void doneWithAnEmptiedBoxGivesNoItems() {
    assertThat(PastedItems.edited("Choir", "")).contains(List.of());
  }

  @Test
  void aSpaceAddedAtAnItemsEndIsAnEditThatSplitsIntoTheSameItems() {
    List<String> items = List.of("Choir", "Tea");
    String opened = PastedItems.join(items);

    assertThat(PastedItems.edited(opened, opened + " ")).contains(items);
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
