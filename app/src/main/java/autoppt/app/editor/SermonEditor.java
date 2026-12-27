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
 * The sermon editor: the warning under the heading, the Title, the Speaker, and the Passage field
 * with its {@code ?} help button. The field is checked when it loses focus, as a passage row's is;
 * it may stay empty, and then no passage slides are made. There is no date note, since the Sermon
 * Header has no date. Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3.
 * Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31.
 */
final class SermonEditor implements Editor {

  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final JTextField title;
  private final JTextField speaker;
  private final JTextField passage;
  private final StatusLine warning = new StatusLine("editor.warning");

  SermonEditor(MainWindowViewModel model, UiText text, EditorView view) {
    RowId id = view.row().id();
    title =
        EditorParts.titleField(
            "editor.title", view.titleMaxLength(), typed -> model.setTitle(id, typed));
    speaker = EditorParts.field("header.speaker", typed -> model.setSpeaker(id, typed));
    passage = PassageEditor.passageField(model, id);

    EditorParts.line(panel, heading);
    // Directly under the heading, as in every editor (Changed 2026-12-26, u4-service-builder
    // code-generation, Step 20 feedback 31).
    EditorParts.line(panel, warning);
    EditorParts.group(panel, EditorParts.label(text.get("editor.title"), title), title);
    EditorParts.group(panel, EditorParts.label(text.get("header.speaker"), speaker), speaker);
    // The empty-field note: added 2026-12-26, u4-service-builder code-generation, Step 20 feedback
    // 13-14.
    EditorParts.group(
        panel,
        EditorParts.label(text.get("editor.passage"), passage),
        PassageEditor.withHelp(model, text, passage),
        EditorParts.emptyNote(text, "passage.emptyNote"));
    update(view);
  }

  @Override
  public JComponent component() {
    return panel;
  }

  @Override
  public void update(EditorView view) {
    heading.setText(view.heading());
    EditorParts.setQuietly(title, view.row().title());
    EditorParts.setQuietly(speaker, view.row().speaker());
    EditorParts.setQuietly(passage, view.row().passage());
    warning.show(view.warningLine());
  }

  @Override
  public JComponent firstField() {
    return title;
  }
}
