package autoppt.app.editor;

import autoppt.app.main.MainWindowViewModel;
import autoppt.app.ui.FieldUndo;
import autoppt.app.ui.StatusDot;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.core.hymns.HymnLyrics;
import autoppt.core.hymns.ShareKind;
import autoppt.core.model.Hymn;
import autoppt.core.model.RowId;
import autoppt.core.service.HymnCopy;
import autoppt.core.service.HymnRowState;
import autoppt.core.service.LocalHymnEdit;
import autoppt.core.service.RowSnapshot;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.KeyboardFocusManager;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import javax.swing.DefaultComboBoxModel;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

/**
 * The hymn editor (U5 frontend-components HymnEditor; mockup M3e), in place of U4's read-only
 * picker: "Choose a hymn", an editable drop-down of the shared hymns that filters as the user types
 * ({@link HymnSearch}), with the "New hymn\u2026" button beside it; the lyrics box; the newer
 * shared version, read only, while there is one; Discard my changes, Save for everyone and Delete
 * for everyone; and under them every message about the hymn, each on its own line: what the last
 * action did, "Not saved for everyone yet", the newer-version badge, the note that the hymn is gone
 * from the library and why it cannot be deleted. It holds no rules: it shows the row's state and
 * tells the view model what was chosen, after the question each button asks. Changed 2026-12-30,
 * u5-hymns-and-sharing code-generation, Step 22: the messages moved under the buttons from beside
 * the Lyrics label, under the drop-down and under Use my text. Added 2026-12-30,
 * u5-hymns-and-sharing code-generation, Step 16; the drop-down is U4's (Added 2026-12-25,
 * u4-service-builder code-generation, Step 16, and its Step 20 changes). Changed 2026-12-30,
 * u5-hymns-and-sharing code-generation, Step 22 feedback 1: New hymn moved from the drop-down's
 * last entry to the button. Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22: the
 * button's small \u2295 text became a painted accent disc as high as the drop-down.
 */
final class HymnEditor implements Editor {

  /** One drop-down entry: the hymn, shown by its title. */
  private record Choice(Hymn hymn) {
    @Override
    public String toString() {
      return hymn.title();
    }
  }

  /** The drop-down with its button at the right: the drop-down takes the width that is left. */
  private static final class ChooseRow extends JPanel {
    private static final long serialVersionUID = 1L;

    ChooseRow(JComponent box, JComponent button) {
      super(new BorderLayout(BUTTON_GAP, 0));
      add(box, BorderLayout.CENTER);
      add(button, BorderLayout.EAST);
    }

    /** As wide as the column, and no taller than its parts. */
    @Override
    public Dimension getMaximumSize() {
      return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }
  }

  /**
   * New hymn: a square as high as the drop-down beside it, with {@link PlusDisc} on it. Added
   * 2026-12-30, u5-hymns-and-sharing code-generation, Step 22.
   */
  private static final class PlusButton extends JButton {
    private static final long serialVersionUID = 1L;

    private final JComboBox<?> beside;

    PlusButton(JComboBox<?> beside) {
      super(new PlusDisc(beside));
      this.beside = beside;
      setMargin(new Insets(0, 0, 0, 0));
    }

    @Override
    public Dimension getPreferredSize() {
      int side = beside.getPreferredSize().height;
      return new Dimension(side, side);
    }

    @Override
    public Dimension getMinimumSize() {
      return getPreferredSize();
    }
  }

  /**
   * A disc in the theme's accent colour with a white plus, painted, so no font is needed. Its size
   * and colour are read each time, so it follows a change of theme. Added 2026-12-30,
   * u5-hymns-and-sharing code-generation, Step 22.
   */
  private record PlusDisc(JComboBox<?> beside) implements Icon {

    /** The space left on each side for the button's border and focus ring. */
    private static final int ROOM = 2;

    /** The plus: how far an arm reaches and how thick it is, as shares of the disc's width. */
    private static final double ARM = 0.27;

    private static final float STROKE = 0.12f;

    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
      int size = getIconWidth();
      Graphics2D g = (Graphics2D) graphics.create();
      try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(accent());
        g.fill(new Ellipse2D.Double(x, y, size, size));
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(size * STROKE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        double acrossMiddle = x + size / 2.0;
        double downMiddle = y + size / 2.0;
        double arm = size * ARM;
        g.draw(new Line2D.Double(acrossMiddle - arm, downMiddle, acrossMiddle + arm, downMiddle));
        g.draw(new Line2D.Double(acrossMiddle, downMiddle - arm, acrossMiddle, downMiddle + arm));
      } finally {
        g.dispose();
      }
    }

    /** FlatLaf's accent colour; another look and feel has at least a selection colour. */
    private static Color accent() {
      Color accent = UIManager.getColor("Component.accentColor");
      return accent != null ? accent : UIManager.getColor("List.selectionBackground");
    }

    @Override
    public int getIconWidth() {
      return beside.getPreferredSize().height - 2 * ROOM;
    }

    @Override
    public int getIconHeight() {
      return getIconWidth();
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

  /** The space between the buttons, and between the drop-down and its button. */
  private static final int BUTTON_GAP = 8;

  private final MainWindowViewModel model;
  private final HymnAsker asker;
  private final RowId id;
  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final DefaultComboBoxModel<Object> choices = new DefaultComboBoxModel<>();
  private final SearchBox combo = new SearchBox(choices);
  private final JButton newHymn;

  /** The combo box editor's text field; a theme switch replaces it. */
  private JTextField typed;

  private final StatusLine warning = new StatusLine("editor.warning");
  private final JTextArea gone;
  private final StatusLine mark = new StatusLine("hymn.edited");
  private final StatusLine badge = new StatusLine("hymn.newer");
  private final JTextArea lyrics = new JTextArea(12, 40);
  private final JLabel newerLabel;
  private final JTextArea newerLyrics = new JTextArea(8, 40);
  private final JScrollPane newerScroll;
  private final JButton useMyText;
  private final JTextArea deleteHint;
  private final JButton discard;
  private final JButton save;
  private final JButton delete;
  private final StatusLine actionLine = new StatusLine("hymn.actionLine");
  private boolean filtering;

  /** "No hymns yet", hidden once there are hymns. */
  private final JTextArea noHymns;

  /** The hymns the drop-down was last filled from. */
  private List<Hymn> listed;

  /** The row's hymn title when it was last shown. */
  private String shownTitle = "";

  /** The row as last shown, for what the drop-down and the buttons do. */
  private EditorView shown;

  private final OptionalInt titleMost;

  HymnEditor(MainWindowViewModel model, UiText text, HymnAsker asker, EditorView view) {
    this.model = model;
    this.asker = asker;
    this.id = view.row().id();
    this.shown = view;
    this.titleMost = view.titleMaxLength();

    // In the open list the arrow and page keys only move the highlight; Enter or a click picks, so
    // a question is asked once. This is Swing's setting for every drop-down. The other way, the
    // box's JComboBox.isTableCellEditor, makes FlatLaf draw it as a table cell, with no focus ring.
    // Added 2026-12-30, u5-hymns-and-sharing code-generation, Steps 15-16 rulings.
    UIManager.put("ComboBox.noActionOnKeyNavigation", Boolean.TRUE);
    combo.setName("hymn.choose");
    combo.setEditable(true);
    setUpSearch();
    combo.updated = this::setUpSearch;
    combo.addActionListener(event -> chosen());
    combo.addPopupMenuListener(new FullListOnOpen());

    newHymn = new PlusButton(combo);
    newHymn.setName("hymn.new");
    newHymn.setToolTipText(text.get("hymn.new"));
    newHymn.getAccessibleContext().setAccessibleName(text.get("hymn.new"));
    newHymn.addActionListener(event -> newHymnPressed());
    // Space presses a focused button already; Enter does too.
    newHymn.getInputMap().put(KeyStroke.getKeyStroke("pressed ENTER"), "pressed");
    newHymn.getInputMap().put(KeyStroke.getKeyStroke("released ENTER"), "released");

    mark.showDot(text.get("hymn.onlyHere"), StatusDot.AMBER);
    badge.show(text.get("hymn.newer"));

    lyrics.setName("hymn.lyrics");
    wrapAndTab(lyrics);
    EditorParts.setQuietly(lyrics, shownLyrics(view.row()));
    EditorParts.onChange(lyrics, changed -> model.editHymnLyrics(id, changed));
    lyrics.setCaretPosition(0);

    newerLyrics.setName("hymn.newerLyrics");
    newerLyrics.setEditable(false);
    wrapAndTab(newerLyrics);
    newerLyrics.getAccessibleContext().setAccessibleName(text.get("hymn.newerLyrics"));
    newerLabel = EditorParts.label(text.get("hymn.newerLyrics"), newerLyrics);

    useMyText =
        EditorParts.button(
            "hymn.useMyTextOnNewer",
            text.get("hymn.useMyTextOnNewer"),
            () -> model.useMyTextOnNewer(id));
    deleteHint = EditorParts.emptyNote(text, "hymn.deleteHint");
    useMyText.getAccessibleContext().setAccessibleDescription(deleteHint.getText());
    discard = EditorParts.button("hymn.discard", text.get("hymn.discard"), this::discardAsked);
    save = EditorParts.button("hymn.save", text.get("hymn.save"), this::saveAsked);
    delete = EditorParts.button("hymn.delete", text.get("hymn.delete"), this::deleteAsked);

    gone = EditorParts.note("hymn.gone", "");
    noHymns = EditorParts.note("hymn.none", text.get("hymn.none"));
    // Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20.
    JScrollPane scroll = EditorParts.scrollBox(lyrics);
    scroll.setName("hymn.lyricsScroll");
    newerScroll = EditorParts.scrollBox(newerLyrics);
    newerScroll.setName("hymn.newerScroll");

    EditorParts.line(panel, heading);
    EditorParts.line(panel, warning);
    EditorParts.group(
        panel,
        EditorParts.label(text.get("hymn.choose"), combo),
        noHymns,
        new ChooseRow(combo, newHymn));
    EditorParts.group(
        panel,
        EditorParts.label(text.get("hymn.lyrics"), lyrics),
        scroll,
        EditorParts.emptyNote(text, "hymn.lyricsHint"));
    EditorParts.group(panel, newerLabel, newerScroll, useMyText);
    // Every message about the hymn is here, under the buttons, in this order (Changed 2026-12-30,
    // u5-hymns-and-sharing code-generation, Step 22).
    EditorParts.group(
        panel,
        new WrapRow(BUTTON_GAP, discard, save, delete),
        actionLine,
        mark,
        badge,
        gone,
        deleteHint);
    gone.setText(text.get("hymn.gone"));
    list(model.hymns(), model.hymns());
    update(view);
  }

  private static void wrapAndTab(JTextArea area) {
    area.setLineWrap(true);
    area.setWrapStyleWord(true);
    // Enter is a new line; Tab and Shift+Tab move the focus (R18).
    area.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null);
    area.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);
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
   * hymns yet" only while the library has none.
   */
  private void list(List<Hymn> hymns, List<Hymn> shownNow) {
    listed = hymns;
    noHymns.setVisible(hymns.isEmpty());
    fill(shownNow);
  }

  /**
   * Opening the list without a search shows every hymn: the field then holds the row's title (or
   * nothing), which would otherwise narrow the list to that one hymn. Typing opens it filtered.
   */
  private final class FullListOnOpen implements PopupMenuListener {
    @Override
    public void popupMenuWillBecomeVisible(PopupMenuEvent event) {
      String text = typed.getText().strip();
      if ((text.isEmpty() || text.equals(shownTitle))
          && choices.getSize() != model.hymns().size()) {
        fill(model.hymns());
      }
    }

    @Override
    public void popupMenuWillBecomeInvisible(PopupMenuEvent event) {}

    @Override
    public void popupMenuCanceled(PopupMenuEvent event) {}
  }

  /** The list is changed after the typing event, never inside it, as Swing requires. */
  private void filterLater(String changed) {
    if (filtering) {
      return;
    }
    SwingUtilities.invokeLater(
        () -> {
          // The field as it is now: a pick replaces its text in two steps (empty, then the
          // title), and the empty step alone would open the whole list again.
          String text = typed.getText();
          // A pick writes the chosen title into the field: that is no search, so the whole list
          // stays and the list stays closed.
          if (text.strip().equals(shownTitle)) {
            fill(model.hymns());
            return;
          }
          fill(HymnSearch.filter(model.hymns(), text));
          if (combo.isShowing() && typed.hasFocus()) {
            // With nothing found the list closes: Swing would show an empty box.
            combo.setPopupVisible(choices.getSize() > 0);
          }
        });
  }

  /** Puts the hymns in the drop-down and keeps what is typed, so the field's undo history stays. */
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
    Object picked = combo.getSelectedItem();
    if (picked instanceof Choice choice) {
      // The field now shows the chosen title: the search typed before it is done with.
      FieldUndo.forget(typed);
      Optional<String> unsaved = model.chooseHymn(id, choice.hymn());
      unsaved.ifPresent(
          title -> {
            showRowTitle();
            later(
                () -> {
                  if (asker.confirm(combo, HymnAsker.Question.CHOOSE_ANOTHER, title)) {
                    model.chooseHymnConfirmed(id, choice.hymn());
                  }
                });
          });
    }
  }

  /** A dialog opens once the drop-down is done with the pick, and closed. */
  private void later(Runnable question) {
    SwingUtilities.invokeLater(
        () -> {
          combo.setPopupVisible(false);
          question.run();
        });
  }

  /**
   * Puts the row's title back in the field, and drops the pick that did not happen. The drop-down
   * wrote the picked entry into the field, which searched for it, so the whole list is filled again
   * after that search.
   */
  private void showRowTitle() {
    filtering = true;
    try {
      choices.setSelectedItem(null);
      // So that leaving the field does not pick the dropped entry again.
      combo.getEditor().setItem(shownTitle);
      FieldUndo.forget(typed);
    } finally {
      filtering = false;
    }
    SwingUtilities.invokeLater(() -> fill(model.hymns()));
  }

  /**
   * "New hymn\u2026": a search typed in the field is dropped, then the question about unsaved
   * changes (R13), then the dialog. The focus comes back to the button (R18).
   */
  private void newHymnPressed() {
    showRowTitle();
    Optional<String> unsaved = model.askNewHymn(id);
    if (unsaved.isPresent()
        && !asker.confirm(newHymn, HymnAsker.Question.CHOOSE_ANOTHER, unsaved.get())) {
      return;
    }
    asker
        .newHymn(newHymn, titleMost)
        .ifPresent(added -> model.addNewHymn(id, added.title(), added.lyrics()));
  }

  private boolean isNewHymn() {
    return shown.hymnState().map(HymnRowState::isNewHymn).orElse(false);
  }

  private void discardAsked() {
    HymnAsker.Question question =
        isNewHymn() ? HymnAsker.Question.DISCARD_NEW : HymnAsker.Question.DISCARD_EDIT;
    if (asker.confirm(discard, question, realTitle())) {
      model.discardHymnEdit(id);
    }
  }

  private void saveAsked() {
    ShareKind kind = isNewHymn() ? ShareKind.ADD : ShareKind.SAVE;
    if (asker.confirm(save, HymnAsker.Question.SAVE, realTitle())) {
      model.shareHymn(id, kind);
    }
  }

  private void deleteAsked() {
    if (asker.confirm(delete, HymnAsker.Question.DELETE, realTitle())) {
      model.shareHymn(id, ShareKind.DELETE);
    }
  }

  /** The hymn's title in the questions: a new hymn's typed one, else the shared one. */
  private String realTitle() {
    RowSnapshot row = shown.row();
    return row.hymnEdit()
        .flatMap(LocalHymnEdit::title)
        .or(
            () ->
                model.hymns().stream()
                    .filter(hymn -> row.hymnId().equals(Optional.of(hymn.hymnId())))
                    .map(Hymn::title)
                    .findFirst())
        .or(() -> row.hymnCopy().map(HymnCopy::title))
        .orElse("");
  }

  /** The lyrics the row holds: as typed while it has an edit, else its hymn's. */
  private static String shownLyrics(RowSnapshot row) {
    return row.hymnEdit()
        .map(LocalHymnEdit::lyrics)
        .or(() -> row.hymnCopy().map(HymnSearch::lyrics))
        .orElse("");
  }

  @Override
  public JComponent component() {
    return panel;
  }

  /**
   * A focused search field keeps what is typed, unless the row's hymn changed under it, as an undo
   * of a pick does: then it shows the row's title again. Hymns that arrived since the last fill, as
   * after Check for updates, are listed. The lyrics box is written only when the row's blocks
   * differ from the box's: an edit that is dropped because the text was typed back leaves the text,
   * the caret and the scroll as typed.
   */
  @Override
  public void update(EditorView view) {
    shown = view;
    heading.setText(view.heading());
    warning.show(view.warningLine());
    gone.setVisible(view.hymnGone());
    showTitle(view.row());
    showLyrics(view);
    showState(view);
    actionLine.show(view.actionLine());
    panel.revalidate();
    panel.repaint();
  }

  private void showTitle(RowSnapshot row) {
    List<Hymn> hymns = model.hymns();
    if (!hymns.equals(listed)) {
      // The row's own title in the field is no search.
      String search = typed.getText();
      list(hymns, search.equals(shownTitle) ? hymns : HymnSearch.filter(hymns, search));
    }
    String title =
        row.hymnEdit()
            .flatMap(LocalHymnEdit::title)
            .or(() -> row.hymnCopy().map(HymnCopy::title))
            .orElse("");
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
  }

  private void showLyrics(EditorView view) {
    String text = shownLyrics(view.row());
    if (!HymnLyrics.blocks(lyrics.getText()).equals(HymnLyrics.blocks(text))) {
      EditorParts.setQuietly(lyrics, text);
      lyrics.setCaretPosition(0);
    }
    lyrics.setEnabled(view.lyricsEditable());
  }

  /** The mark, the badge, the newer version and the buttons, from the row's state. */
  private void showState(EditorView view) {
    Optional<HymnRowState> state = view.hymnState();
    mark.setVisible(state.map(s -> s.hasChanges() || s.isNewHymn()).orElse(false));
    Optional<Hymn> newer = state.flatMap(HymnRowState::newerVersion);
    badge.setVisible(newer.isPresent());
    newerLabel.setVisible(newer.isPresent());
    newerScroll.setVisible(newer.isPresent());
    useMyText.setVisible(newer.isPresent());
    deleteHint.setVisible(newer.isPresent());
    String text = newer.map(hymn -> HymnLyrics.text(hymn.blocks())).orElse("");
    if (!newerLyrics.getText().equals(text)) {
      newerLyrics.setText(text);
      newerLyrics.setCaretPosition(0);
    }
    useMyText.setEnabled(view.lyricsEditable());
    discard.setEnabled(state.map(HymnRowState::canDiscard).orElse(false));
    save.setEnabled(state.map(HymnRowState::canSave).orElse(false));
    delete.setEnabled(state.map(HymnRowState::canDelete).orElse(false));
  }

  /**
   * Where the focus goes when the "Hymn not saved" or "Hymn not deleted" dialog closes: the button
   * that started the action, or the lyrics box when that button is off.
   */
  JComponent afterProblem(ShareKind kind) {
    JButton started = kind == ShareKind.DELETE ? delete : save;
    return started.isEnabled() ? started : lyrics;
  }

  @Override
  public JComponent firstField() {
    return combo;
  }
}
