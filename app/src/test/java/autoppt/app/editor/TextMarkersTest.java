package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.editor.TextMarkers.Edit;
import org.junit.jupiter.api.Test;

/**
 * The markers the text box's buttons write (frontend-components TextEditor, FR9.6). Added
 * 2026-12-25, u4-service-builder code-generation, Step 15. Written after the code.
 */
class TextMarkersTest {

  @Test
  void boldWrapsTheSelectedWordsAndKeepsThemSelected() {
    Edit edit = TextMarkers.bold(new Edit("Come and see", 5, 8));

    assertThat(edit).isEqualTo(new Edit("Come **and** see", 7, 10));
  }

  @Test
  void boldWithNothingSelectedWritesFourStarsWithTheCursorInTheMiddle() {
    assertThat(TextMarkers.bold(new Edit("Hi ", 3, 3))).isEqualTo(new Edit("Hi ****", 5, 5));
  }

  @Test
  void italicWritesOneStarEachSide() {
    assertThat(TextMarkers.italic(new Edit("grace", 0, 5))).isEqualTo(new Edit("*grace*", 1, 6));
    assertThat(TextMarkers.italic(new Edit("", 0, 0))).isEqualTo(new Edit("**", 1, 1));
  }

  @Test
  void bulletListMarksEverySelectedLineOrTheCursorsLine() {
    String text = "Tea\nPrayer\nChoir";

    assertThat(TextMarkers.bulletList(new Edit(text, 1, 6)).text())
        .isEqualTo("- Tea\n- Prayer\nChoir");
    assertThat(TextMarkers.bulletList(new Edit(text, 12, 12)).text())
        .isEqualTo("Tea\nPrayer\n- Choir");
  }

  @Test
  void aSelectionEndingJustAfterALineBreakLeavesTheNextLineAlone() {
    Edit edit = TextMarkers.bulletList(new Edit("Tea\nPrayer", 0, 4));

    assertThat(edit).isEqualTo(new Edit("- Tea\nPrayer", 0, 5));
  }

  @Test
  void numberedListCountsFromOneOverTheSelectedLines() {
    Edit edit = TextMarkers.numberedList(new Edit("Intro\nTea\nPrayer\nChoir", 6, 18));

    assertThat(edit.text()).isEqualTo("Intro\n1. Tea\n2. Prayer\n3. Choir");
    assertThat(edit.start()).isEqualTo(6);
    assertThat(edit.end()).isEqualTo(edit.text().length());
  }

  @Test
  void linkWritesTheSelectedWordsAndTheAddressWithTheCursorAfterIt() {
    // Added 2026-12-25, Step 16.
    Edit edit = TextMarkers.link(new Edit("Give online today", 0, 11), "https://example.org");

    assertThat(edit).isEqualTo(new Edit("[Give online](https://example.org) today", 34, 34));
  }

  @Test
  void numberedListRenumbersLinesThatAlreadyStartWithANumber() {
    String moved = "3. Choir\n1. Tea\n12. Prayer\n2024 was good";

    assertThat(TextMarkers.numberedList(new Edit(moved, 0, moved.length())).text())
        .isEqualTo("1. Choir\n2. Tea\n3. Prayer\n4. 2024 was good");
  }
}
