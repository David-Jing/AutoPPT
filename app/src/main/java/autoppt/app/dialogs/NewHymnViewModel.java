package autoppt.app.dialogs;

import autoppt.app.editor.HymnAsker;
import autoppt.core.hymns.HymnLyrics;
import java.util.OptionalInt;

/**
 * The New hymn dialog's rules (U5 frontend-components NewHymnDialog): Add hymn is on once the title
 * and the lyrics both have something that shows, and the title stops at the hymn slide type's most
 * characters, counted as code points. Added 2026-12-30, u5-hymns-and-sharing code-generation, Step
 * 15.
 */
final class NewHymnViewModel {

  private final OptionalInt titleMost;
  private String title = "";
  private String lyrics = "";

  NewHymnViewModel(OptionalInt titleMost) {
    this.titleMost = titleMost;
  }

  void setTitle(String typed) {
    boolean over =
        titleMost.isPresent() && typed.codePointCount(0, typed.length()) > titleMost.getAsInt();
    title = over ? typed.substring(0, typed.offsetByCodePoints(0, titleMost.getAsInt())) : typed;
  }

  void setLyrics(String typed) {
    lyrics = typed;
  }

  boolean canAdd() {
    return !title.isBlank() && HymnLyrics.showsSomething(lyrics);
  }

  /** The new hymn as typed, the title without spaces at its ends. */
  HymnAsker.NewHymn hymn() {
    return new HymnAsker.NewHymn(title.strip(), lyrics);
  }
}
