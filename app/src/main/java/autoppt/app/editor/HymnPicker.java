package autoppt.app.editor;

import autoppt.app.main.MainWindowViewModel;
import autoppt.app.ui.FieldUndo;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.core.model.Hymn;
import autoppt.core.model.RowId;
import java.awt.Dimension;
import java.util.List;
import java.util.Objects;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * The read-only hymn picker (M3e, frontend-components HymnPicker): "Choose a hymn", an editable
 * drop-down of the shared hymns that filters as the user types ({@link HymnSearch}), and the chosen
 * hymn's lyrics, which cannot be typed in. It shows "No hymns yet. Open Settings and choose Check
 * for updates." when the library has none, and the gone note when the chosen hymn left the library
 * (R12). U5 adds the editing beside it. Added 2026-12-25, u4-service-builder code-generation, Step
 * 16. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5.
 */
final class HymnPicker implements Editor {

  /** One drop-down entry: the hymn, shown by its title. */
  private record Choice(Hymn hymn) {
    @Override
    public String toString() {
      return hymn.title();
    }
  }

  private final MainWindowViewModel model;
  private final RowId id;
  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final DefaultComboBoxModel<Object> choices = new DefaultComboBoxModel<>();
  private final JComboBox<Object> combo = new JComboBox<>(choices);
  private final JTextField typed;
  private final StatusLine warning = new StatusLine("editor.warning");
  private final JTextArea gone;
  private final JTextArea lyrics = new JTextArea(12, 40);
  private boolean filtering;

  /**
   * The row's hymn title when it was last shown. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 2.
   */
  private String shownTitle = "";

  HymnPicker(MainWindowViewModel model, UiText text, EditorView view) {
    this.model = model;
    this.id = view.row().id();
    combo.setName("hymn.choose");
    combo.setEditable(true);
    combo.setMaximumSize(new Dimension(Integer.MAX_VALUE, combo.getPreferredSize().height));
    typed = (JTextField) combo.getEditor().getEditorComponent();
    typed.setName("hymn.search");
    EditorParts.onSearch(typed, this::filterLater);
    combo.addActionListener(event -> chosen());
    lyrics.setName("hymn.lyrics");
    lyrics.setEditable(false);
    lyrics.setLineWrap(true);
    lyrics.setWrapStyleWord(true);
    gone = EditorParts.note("hymn.gone", "");

    EditorParts.add(panel, heading);
    EditorParts.add(panel, warning);
    EditorParts.add(panel, EditorParts.label(text.get("hymn.choose"), combo));
    if (model.hymns().isEmpty()) {
      EditorParts.add(panel, EditorParts.note("hymn.none", text.get("hymn.none")));
    }
    EditorParts.add(panel, combo);
    EditorParts.add(panel, gone);
    EditorParts.add(panel, EditorParts.label(text.get("hymn.lyrics"), lyrics));
    JScrollPane scroll = new JScrollPane(lyrics);
    scroll.setName("hymn.lyricsScroll");
    EditorParts.add(panel, scroll);
    gone.setText(text.get("hymn.gone"));
    fill(model.hymns());
    update(view);
  }

  /** The list is changed after the typing event, never inside it, as Swing requires. */
  private void filterLater(String text) {
    if (filtering) {
      return;
    }
    SwingUtilities.invokeLater(
        () -> {
          fill(HymnSearch.filter(model.hymns(), text));
          if (combo.isShowing() && typed.hasFocus()) {
            combo.showPopup();
          }
        });
  }

  /**
   * Puts the hymns in the drop-down and keeps what is typed, so the search field's undo history
   * stays. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
   */
  private void fill(List<Hymn> hymns) {
    filtering = true;
    try {
      FieldUndo.unrecorded(
          typed,
          () -> {
            String text = typed.getText();
            int caret = typed.getCaretPosition();
            choices.removeAllElements();
            for (Hymn hymn : hymns) {
              choices.addElement(new Choice(hymn));
            }
            choices.setSelectedItem(null);
            EditorParts.setQuietly(typed, text);
            typed.setCaretPosition(Math.min(caret, text.length()));
          });
    } finally {
      filtering = false;
    }
  }

  private void chosen() {
    if (filtering) {
      return;
    }
    if (combo.getSelectedItem() instanceof Choice choice) {
      // The field now shows the chosen title: the search typed before it is done with.
      FieldUndo.forget(typed);
      model.chooseHymn(id, choice.hymn());
    }
  }

  @Override
  public JComponent component() {
    return panel;
  }

  /**
   * A focused search field keeps what is typed, unless the row's hymn changed under it, as an undo
   * of a pick does: then it shows the row's title again. Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 2.
   */
  @Override
  public void update(EditorView view) {
    heading.setText(view.heading());
    warning.show(view.warningLine());
    gone.setVisible(view.hymnGone());
    String title = view.row().hymnCopy().map(copy -> copy.title()).orElse("");
    boolean otherHymn = !title.equals(shownTitle);
    shownTitle = title;
    if ((otherHymn || !typed.hasFocus()) && !Objects.equals(typed.getText(), title)) {
      filtering = true;
      try {
        EditorParts.setQuietly(typed, title);
      } finally {
        filtering = false;
      }
    }
    lyrics.setText(view.row().hymnCopy().map(HymnSearch::lyrics).orElse(""));
    lyrics.setCaretPosition(0);
  }

  @Override
  public JComponent firstField() {
    return combo;
  }
}
