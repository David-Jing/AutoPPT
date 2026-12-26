package autoppt.app.editor;

import autoppt.app.main.MainWindowViewModel;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

/**
 * The Spiritual Wisdom editor (M3h, frontend-components QuoteEditor): the Title, one Quote box with
 * the TextEditor's buttons and warning, and the Source, a one-line field. The layout writes "— "
 * before the source, so the user types the source only (AC9.4.2). Added 2026-12-25,
 * u4-service-builder code-generation, Step 16. Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 2.
 */
final class QuoteEditor implements Editor {

  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final StatusLine warning = new StatusLine("editor.warning");
  private final JTextField title;
  private final TextBox quote;
  private final JTextField source;

  QuoteEditor(
      MainWindowViewModel model,
      UiText text,
      TextWarning warnings,
      AddressAsker link,
      EditorView view) {
    RowId id = view.row().id();
    title =
        EditorParts.titleField(
            "editor.title", view.titleMaxLength(), typed -> model.setTitle(id, typed));
    quote =
        new TextBox(
            "quote.quote",
            text,
            warnings,
            link,
            true,
            List.of(),
            typed -> model.setText(id, typed));
    source = EditorParts.field("quote.source", typed -> model.setSource(id, typed));
    EditorParts.add(panel, heading);
    EditorParts.add(panel, warning);
    EditorParts.add(panel, EditorParts.label(text.get("editor.title"), title));
    EditorParts.add(panel, title);
    // The two empty-field notes: added 2026-12-26, u4-service-builder code-generation, Step 20
    // feedback 13-14.
    EditorParts.add(panel, EditorParts.emptyNote(text, "title.emptyNote"));
    EditorParts.add(panel, EditorParts.label(text.get("quote.quote"), quote.area()));
    EditorParts.add(panel, quote.component());
    EditorParts.add(panel, EditorParts.label(text.get("quote.source"), source));
    EditorParts.add(panel, source);
    EditorParts.add(panel, EditorParts.emptyNote(text, "source.emptyNote"));
    update(view);
  }

  @Override
  public JComponent component() {
    return panel;
  }

  @Override
  public void update(EditorView view) {
    heading.setText(view.heading());
    warning.show(view.warningLine());
    EditorParts.setQuietly(title, view.row().title());
    quote.show(view.row().text());
    EditorParts.setQuietly(source, view.row().source());
  }

  @Override
  public JComponent firstField() {
    return title;
  }
}
