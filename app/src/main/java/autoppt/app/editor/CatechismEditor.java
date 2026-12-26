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
 * The Catechism editor (M3g, frontend-components CatechismEditor): the Title and one Body box with
 * the TextEditor's buttons and warning, and no items, because a Catechism row has exactly one
 * catechism (Q13). Added 2026-12-25, u4-service-builder code-generation, Step 16. Changed
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2.
 */
final class CatechismEditor implements Editor {

  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final StatusLine warning = new StatusLine("editor.warning");
  private final JTextField title;
  private final TextBox body;

  CatechismEditor(
      MainWindowViewModel model,
      UiText text,
      TextWarning warnings,
      AddressAsker link,
      EditorView view) {
    RowId id = view.row().id();
    title =
        EditorParts.titleField(
            "editor.title", view.titleMaxLength(), typed -> model.setTitle(id, typed));
    body =
        new TextBox(
            "catechism.body",
            text,
            warnings,
            link,
            true,
            List.of(),
            typed -> model.setText(id, typed));
    EditorParts.add(panel, heading);
    EditorParts.add(panel, warning);
    EditorParts.add(panel, EditorParts.label(text.get("editor.title"), title));
    EditorParts.add(panel, title);
    // Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 13-14.
    EditorParts.add(panel, EditorParts.emptyNote(text, "title.emptyNote"));
    EditorParts.add(panel, EditorParts.label(text.get("catechism.body"), body.area()));
    EditorParts.add(panel, body.component());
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
    body.show(view.row().text());
  }

  @Override
  public JComponent firstField() {
    return title;
  }
}
