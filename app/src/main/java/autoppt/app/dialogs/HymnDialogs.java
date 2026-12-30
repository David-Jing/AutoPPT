package autoppt.app.dialogs;

import autoppt.app.editor.HymnAsker;
import autoppt.app.ui.UiText;
import java.awt.Component;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The hymn editor's questions, asked in {@link HymnConfirmDialog} and {@link NewHymnDialog}. Added
 * 2026-12-30, u5-hymns-and-sharing code-generation, Step 16.
 */
public final class HymnDialogs implements HymnAsker {

  private final UiText text;

  public HymnDialogs(UiText text) {
    this.text = text;
  }

  @Override
  public boolean confirm(Component opener, Question question, String title) {
    return HymnConfirmDialog.ask(opener, text, question, title);
  }

  @Override
  public Optional<NewHymn> newHymn(Component opener, OptionalInt titleMost) {
    return NewHymnDialog.ask(opener, text, titleMost);
  }
}
