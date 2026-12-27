package autoppt.app.editor;

import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;

/**
 * A static slide (M3k, frontend-components StaticNote): the type's name and "This slide is copied
 * as it is and has no settings." Added 2026-12-25, u4-service-builder code-generation, Step 16.
 * Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2.
 */
final class StaticNote implements Editor {

  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final StatusLine warning = new StatusLine("editor.warning");
  private final JTextArea note;

  StaticNote(UiText text, EditorView view) {
    note = EditorParts.note("static.note", text.get("static.note"));
    EditorParts.line(panel, heading);
    EditorParts.line(panel, warning);
    EditorParts.line(panel, note);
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
  }

  @Override
  public JComponent firstField() {
    return panel;
  }
}
