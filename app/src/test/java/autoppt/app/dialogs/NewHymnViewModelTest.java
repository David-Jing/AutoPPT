package autoppt.app.dialogs;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * The New hymn dialog's rules. Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 15;
 * written after the code.
 */
class NewHymnViewModelTest {

  private static NewHymnViewModel with(String title, String lyrics) {
    NewHymnViewModel model = new NewHymnViewModel(OptionalInt.of(10));
    model.setTitle(title);
    model.setLyrics(lyrics);
    return model;
  }

  @Test
  void addIsOffUntilTheTitleAndTheLyricsBothShowSomething() {
    assertThat(new NewHymnViewModel(OptionalInt.empty()).canAdd()).isFalse();
    assertThat(with("Grace", "").canAdd()).isFalse();
    assertThat(with("", "Amazing grace").canAdd()).isFalse();
    assertThat(with("   ", "Amazing grace").canAdd()).isFalse();
    assertThat(with("Grace", " \n\n ").canAdd()).isFalse();
    assertThat(with("Grace", "Amazing grace").canAdd()).isTrue();
  }

  @Test
  void theTitleStopsAtTheLimitCountedInCodePoints() {
    assertThat(with("Love Incarnate", "x").hymn().title()).isEqualTo("Love Incar");

    String eleven = "\ud83c\udfb5".repeat(11);
    assertThat(with(eleven, "x").hymn().title()).isEqualTo("\ud83c\udfb5".repeat(10));
  }

  @Test
  void theHymnHasATrimmedTitleAndTheLyricsAsTyped() {
    assertThat(with("  Grace ", "Line one\n\n  Line two\n").hymn())
        .satisfies(
            hymn -> {
              assertThat(hymn.title()).isEqualTo("Grace");
              assertThat(hymn.lyrics()).isEqualTo("Line one\n\n  Line two\n");
            });
  }
}
