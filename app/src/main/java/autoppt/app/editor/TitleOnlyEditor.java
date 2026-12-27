package autoppt.app.editor;

import autoppt.app.main.MainWindowViewModel;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

/**
 * The Chinese Monthly Scripture editor (M3d, frontend-components TitleOnlyEditor): the Title and
 * the note about the picture added in Google Slides (AC11.1.1). Added 2026-12-25,
 * u4-service-builder code-generation, Step 16. Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 2.
 */
final class TitleOnlyEditor implements Editor {

  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final StatusLine warning = new StatusLine("editor.warning");
  private final JTextField title;

  TitleOnlyEditor(MainWindowViewModel model, UiText text, EditorView view) {
    RowId id = view.row().id();
    title =
        EditorParts.titleField(
            "editor.title", view.titleMaxLength(), typed -> model.setTitle(id, typed));
    EditorParts.line(panel, heading);
    EditorParts.line(panel, warning);
    // The empty-field note: added 2026-12-26, u4-service-builder code-generation, Step 20 feedback
    // 13-14.
    EditorParts.group(
        panel,
        EditorParts.label(text.get("editor.title"), title),
        title,
        EditorParts.emptyNote(text, "title.emptyNote"));
    EditorParts.line(panel, EditorParts.note("titleOnly.note", text.get("titleOnly.note")));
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
  }

  @Override
  public JComponent firstField() {
    return title;
  }
}
