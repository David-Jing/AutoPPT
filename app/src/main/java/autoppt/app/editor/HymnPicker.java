package autoppt.app.editor;

import autoppt.app.main.MainWindowViewModel;
import autoppt.app.ui.FieldUndo;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.core.model.Hymn;
import autoppt.core.model.RowId;
import java.awt.Component;
import java.awt.Dimension;
import java.util.List;
import java.util.Objects;
import javax.swing.BoxLayout;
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
 * 16. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5. The search field
 * keeps its search and undo across a theme switch, and the list follows the library (Changed
 * 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
 */
final class HymnPicker implements Editor {

  /** One drop-down entry: the hymn, shown by its title. */
  private record Choice(Hymn hymn) {
    @Override
    public String toString() {
      return hymn.title();
    }
  }

  /**
   * The combo box, which a new look and feel gives a new editor: {@code updated} then sets up its
   * search field. Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  private static final class SearchBox extends JComboBox<Object> {
    private static final long serialVersionUID = 1L;

    /** Null while the combo box is being built. */
    private transient Runnable updated;

    SearchBox(DefaultComboBoxModel<Object> choices) {
      super(choices);
    }

    @Override
    public void updateUI() {
      super.updateUI();
      if (updated != null) {
        updated.run();
      }
    }
  }

  private final MainWindowViewModel model;
  private final RowId id;
  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final DefaultComboBoxModel<Object> choices = new DefaultComboBoxModel<>();
  private final SearchBox combo = new SearchBox(choices);

  /** The combo box editor's text field; a theme switch replaces it. */
  private JTextField typed;

  private final StatusLine warning = new StatusLine("editor.warning");
  private final JTextArea gone;
  private final JTextArea lyrics = new JTextArea(12, 40);
  private boolean filtering;

  /**
   * "No hymns yet" and the gap under it, hidden together once there are hymns. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 review fixes.
   */
  private final JPanel noHymns = new JPanel();

  /**
   * The hymns the drop-down was last filled from. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes.
   */
  private List<Hymn> listed;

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
    setUpSearch();
    combo.updated = this::setUpSearch;
    combo.addActionListener(event -> chosen());
    lyrics.setName("hymn.lyrics");
    lyrics.setEditable(false);
    lyrics.setLineWrap(true);
    lyrics.setWrapStyleWord(true);
    gone = EditorParts.note("hymn.gone", "");

    EditorParts.add(panel, heading);
    EditorParts.add(panel, warning);
    EditorParts.add(panel, EditorParts.label(text.get("hymn.choose"), combo));
    noHymns.setLayout(new BoxLayout(noHymns, BoxLayout.Y_AXIS));
    noHymns.setAlignmentX(Component.LEFT_ALIGNMENT);
    EditorParts.add(noHymns, EditorParts.note("hymn.none", text.get("hymn.none")));
    panel.add(noHymns);
    EditorParts.add(panel, combo);
    EditorParts.add(panel, gone);
    EditorParts.add(panel, EditorParts.label(text.get("hymn.lyrics"), lyrics));
    // Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20.
    JScrollPane scroll = EditorParts.scrollBox(lyrics);
    scroll.setName("hymn.lyricsScroll");
    EditorParts.add(panel, scroll);
    gone.setText(text.get("hymn.gone"));
    list(model.hymns(), model.hymns());
    update(view);
  }

  /**
   * Names the combo box editor's text field and gives it the search and its undo, keeping the text
   * the field before it showed. Added 2026-12-25, u4-service-builder code-generation, Step 20
   * review fixes.
   */
  private void setUpSearch() {
    JTextField field = (JTextField) combo.getEditor().getEditorComponent();
    if (field == typed) {
      return;
    }
    // Set before the search listens, so it is not typing.
    if (typed != null) {
      field.setText(typed.getText());
    }
    typed = field;
    typed.setName("hymn.search");
    EditorParts.onSearch(typed, this::filterLater);
  }

  /**
   * Fills the drop-down with {@code shownNow}, from the library's {@code hymns}, and shows "No
   * hymns yet" only while the library has none. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes.
   */
  private void list(List<Hymn> hymns, List<Hymn> shownNow) {
    listed = hymns;
    noHymns.setVisible(hymns.isEmpty());
    fill(shownNow);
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
   * code-generation, Step 20 feedback 2. Hymns that arrived since the last fill, as after Check for
   * updates, are listed (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review
   * fixes).
   */
  @Override
  public void update(EditorView view) {
    heading.setText(view.heading());
    warning.show(view.warningLine());
    gone.setVisible(view.hymnGone());
    List<Hymn> hymns = model.hymns();
    if (!hymns.equals(listed)) {
      // The row's own title in the field is no search.
      String search = typed.getText();
      list(hymns, search.equals(shownTitle) ? hymns : HymnSearch.filter(hymns, search));
    }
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
