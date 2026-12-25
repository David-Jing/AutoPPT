package autoppt.app.editor;

import autoppt.app.main.MainWindowViewModel;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.core.config.EditorKind;
import autoppt.core.model.RowId;
import java.util.Optional;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

/**
 * The header editor (M3i, frontend-components HeaderEditor): the Title, and for the Sermon Header
 * (editor {@code sermon-header}) the Speaker with no date; the other headers have the note "The
 * date is filled in from the service date." (AC4.2.3, Q12 A). Added 2026-12-25, u4-service-builder
 * code-generation, Step 16. Changed 2026-12-25, u4-service-builder code-generation, Step 20
 * feedback 2.
 */
final class HeaderEditor implements Editor {

  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final StatusLine warning = new StatusLine("editor.warning");
  private final JTextField title;
  private final JTextField speaker;
  private final boolean sermon;

  HeaderEditor(MainWindowViewModel model, UiText text, EditorView view) {
    RowId id = view.row().id();
    sermon = view.kind().equals(Optional.of(EditorKind.SERMON_HEADER));
    title =
        EditorParts.titleField(
            "editor.title", view.titleMaxLength(), typed -> model.setTitle(id, typed));
    speaker = EditorParts.field("header.speaker", typed -> model.setSpeaker(id, typed));
    EditorParts.add(panel, heading);
    EditorParts.add(panel, warning);
    EditorParts.add(panel, EditorParts.label(text.get("editor.title"), title));
    EditorParts.add(panel, title);
    if (sermon) {
      EditorParts.add(panel, EditorParts.label(text.get("header.speaker"), speaker));
      EditorParts.add(panel, speaker);
    } else {
      EditorParts.add(panel, EditorParts.note("header.dateNote", text.get("header.dateNote")));
    }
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
    if (sermon) {
      EditorParts.setQuietly(speaker, view.row().speaker());
    }
  }

  @Override
  public JComponent firstField() {
    return title;
  }
}
