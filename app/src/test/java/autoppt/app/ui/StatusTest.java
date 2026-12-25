package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The status symbol at the start of a line, taken off so an icon can be shown instead. Added
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2.
 */
class StatusTest {

  private static Status.Split with(StatusIcon icon, String text) {
    return new Status.Split(Optional.of(icon), text);
  }

  private static Status.Split plain(String text) {
    return new Status.Split(Optional.empty(), text);
  }

  @Test
  void aLeadingSymbolAndItsSpaceBecomeTheIcon() {
    assertThat(Status.split("\u26a0 Changes not saved"))
        .isEqualTo(with(StatusIcon.WARNING, "Changes not saved"));
    assertThat(Status.split("\u2714 Signed in with Google"))
        .isEqualTo(with(StatusIcon.DONE, "Signed in with Google"));
    assertThat(Status.split("\u2716 Failed")).isEqualTo(with(StatusIcon.PROBLEM, "Failed"));
    assertThat(Status.split("\u274c Failed")).isEqualTo(with(StatusIcon.PROBLEM, "Failed"));
  }

  @Test
  void theEmojiVariationSelectorGoesWithItsSymbol() {
    assertThat(Status.split("\u26a0\ufe0f Changes not saved"))
        .isEqualTo(with(StatusIcon.WARNING, "Changes not saved"));
    assertThat(Status.split("\u2714\ufe0f Done")).isEqualTo(with(StatusIcon.DONE, "Done"));
  }

  @Test
  void anyOtherLineIsLeftAsItIs() {
    for (String line :
        new String[] {
          "Couldn't check for hymn updates",
          "\u27f3 In progress",
          "\u2013 Skipped",
          "\u26a0Changes",
          "Look \u26a0 here",
          "\u26a0",
          " Waiting",
          ""
        }) {
      assertThat(Status.split(line)).isEqualTo(plain(line));
    }
  }

  @Test
  void splitAsShowsTheIconAskedForInPlaceOfTheLinesOwnSymbol() {
    assertThat(Status.splitAs("\u26a0 Something went wrong.", StatusIcon.PROBLEM))
        .isEqualTo(with(StatusIcon.PROBLEM, "Something went wrong."));
    assertThat(Status.splitAs("\u26a0\ufe0f Problem", StatusIcon.PROBLEM))
        .isEqualTo(with(StatusIcon.PROBLEM, "Problem"));
    assertThat(Status.splitAs("No symbol", StatusIcon.PROBLEM))
        .isEqualTo(with(StatusIcon.PROBLEM, "No symbol"));
    assertThat(Status.splitAs("", StatusIcon.PROBLEM)).isEqualTo(with(StatusIcon.PROBLEM, ""));
  }
}
