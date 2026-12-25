package autoppt.app.editor;

import autoppt.app.main.MainWindowViewModel;
import autoppt.app.ui.Lines;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.core.config.EditorKind;
import autoppt.core.model.RowId;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

/**
 * The passage editor (M3a to M3c, frontend-components PassageEditor): a Title for a {@code passage}
 * row that has one (not the Opening Passage), the Passage field with its {@code ?} help button, the
 * note for the Opening Passage or a reference-titled passage, and the warning under the field. The
 * field is checked when it loses focus (W4). No passage text is shown (Q2 B). Added 2026-12-25,
 * u4-service-builder code-generation, Step 16. Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 2.
 */
final class PassageEditor implements Editor {

  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final JTextField title;
  private final JTextField passage;
  private final StatusLine warning = new StatusLine("editor.warning");
  private final boolean hasTitle;

  PassageEditor(MainWindowViewModel model, UiText text, EditorView view) {
    RowId id = view.row().id();
    hasTitle = view.titleField();
    title =
        EditorParts.titleField(
            "editor.title", view.titleMaxLength(), typed -> model.setTitle(id, typed));
    passage = EditorParts.field("editor.passage", typed -> model.setPassage(id, typed));
    passage.addFocusListener(
        new FocusAdapter() {
          @Override
          public void focusLost(FocusEvent event) {
            if (!event.isTemporary()) {
              model.passageFieldLeft(id);
            }
          }
        });
    JButton help = EditorParts.button("editor.passageHelp", text.get("editor.help"), () -> {});
    help.getAccessibleContext().setAccessibleName(text.get("editor.helpName"));
    help.setToolTipText(text.get("editor.helpName"));
    help.addActionListener(event -> showHelp(help, model.passageHelp()));

    EditorParts.add(panel, heading);
    if (hasTitle) {
      EditorParts.add(panel, EditorParts.label(text.get("editor.title"), title));
      EditorParts.add(panel, title);
    }
    EditorParts.add(panel, EditorParts.label(text.get("editor.passage"), passage));
    JPanel field = new JPanel(new BorderLayout(8, 0));
    field.add(passage, BorderLayout.CENTER);
    field.add(help, BorderLayout.EAST);
    field.setMaximumSize(new Dimension(Integer.MAX_VALUE, passage.getPreferredSize().height + 4));
    EditorParts.add(panel, field);
    EditorParts.add(panel, warning);
    Optional<String> note = note(view, text);
    note.ifPresent(line -> EditorParts.add(panel, EditorParts.note("editor.passageNote", line)));
    update(view);
  }

  private static Optional<String> note(EditorView view, UiText text) {
    if (view.openingPassage()) {
      return Optional.of(text.get("passage.openingNote"));
    }
    if (view.kind().equals(Optional.of(EditorKind.REFERENCE_PASSAGE))) {
      return Optional.of(text.get("passage.referenceNote"));
    }
    return Optional.empty();
  }

  /**
   * The help pop-up: reached by Tab, opened with Enter or Space, closed by Escape or a click away,
   * after which the focus goes back to the {@code ?} button (AC5.2.2).
   */
  private static void showHelp(JButton help, String helpText) {
    JTextArea body = Lines.line("editor.passageHelpText");
    body.setText(helpText);
    body.setColumns(32);
    body.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
    JPopupMenu popup = new JPopupMenu();
    popup.setName("editor.passageHelpPopup");
    popup.add(body);
    popup.addPopupMenuListener(
        new PopupMenuListener() {
          @Override
          public void popupMenuWillBecomeVisible(PopupMenuEvent event) {}

          @Override
          public void popupMenuWillBecomeInvisible(PopupMenuEvent event) {
            help.requestFocusInWindow();
          }

          @Override
          public void popupMenuCanceled(PopupMenuEvent event) {}
        });
    popup.show(help, 0, help.getHeight());
  }

  @Override
  public JComponent component() {
    return panel;
  }

  @Override
  public void update(EditorView view) {
    heading.setText(view.heading());
    if (hasTitle) {
      EditorParts.setQuietly(title, view.row().title());
    }
    EditorParts.setQuietly(passage, view.row().passage());
    warning.show(view.warningLine());
  }

  @Override
  public JComponent firstField() {
    return hasTitle ? title : passage;
  }
}
