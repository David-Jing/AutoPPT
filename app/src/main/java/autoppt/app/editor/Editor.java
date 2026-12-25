package autoppt.app.editor;

import javax.swing.JComponent;

/**
 * One editor in the main window's right panel, for one row (frontend-components EditorPanel). It
 * holds no rules: it shows an {@link EditorView} and tells the main window's view model what the
 * user changed. Added 2026-12-25, u4-service-builder code-generation, Step 16.
 */
public interface Editor {

  JComponent component();

  /** The row changed: show it, leaving alone what the user is typing. */
  void update(EditorView view);

  /** The first field, which gets the focus when the row is selected or Enter is pressed. */
  JComponent firstField();
}
