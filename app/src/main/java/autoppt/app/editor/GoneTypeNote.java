package autoppt.app.editor;

import autoppt.app.main.MainWindowViewModel;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * A row whose slide type is no longer in the shared library (R6, frontend-components GoneTypeNote):
 * "⚠ This slide type is no longer available. Remove this row." and a Remove button. The row keeps
 * its settings until it is removed. The ⚠ shows as the warning icon. Added 2026-12-25,
 * u4-service-builder code-generation, Step 16. Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 2.
 */
final class GoneTypeNote implements Editor {

  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final JButton remove;

  GoneTypeNote(MainWindowViewModel model, UiText text, EditorView view) {
    RowId id = view.row().id();
    remove = EditorParts.button("gone.remove", text.get("gone.remove"), () -> model.remove(id));
    EditorParts.line(panel, heading);
    StatusLine note = new StatusLine("gone.note");
    note.show(text.get("gone.note"));
    EditorParts.line(panel, note);
    EditorParts.line(panel, remove);
    update(view);
  }

  @Override
  public JComponent component() {
    return panel;
  }

  @Override
  public void update(EditorView view) {
    heading.setText(view.heading());
  }

  @Override
  public JComponent firstField() {
    return remove;
  }
}
