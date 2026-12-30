package autoppt.app.editor;

import autoppt.app.main.MainWindowViewModel;
import autoppt.app.ui.Lines;
import autoppt.app.ui.Panels;
import autoppt.app.ui.UiText;
import autoppt.app.ui.WidthFollowingPanel;
import autoppt.core.config.EditorKind;
import autoppt.core.hymns.ShareKind;
import autoppt.core.model.RowId;
import java.awt.BorderLayout;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * The main window's right panel (frontend-components EditorPanel): one editor at a time, for the
 * selected row, chosen by the row's {@link EditorKind}, or the empty-service text. It is always as
 * wide as the window leaves it and scrolls only up and down (Changed 2026-12-26, u4-service-builder
 * code-generation, Step 20 feedback 21). An editor is built when another row is selected and only
 * updated while the same row changes, so typing keeps its place. Added 2026-12-25,
 * u4-service-builder code-generation, Step 16. Parts kept across a theme switch take the new theme
 * before they show (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
 */
public final class EditorPanel {

  private final MainWindowViewModel model;
  private final UiText text;
  private final ScheduleRolesViewModel roles;
  private final AddressAsker link;
  private final PasteAsker paste;
  private final HymnAsker hymns;
  private final TextWarning warnings;
  private final JPanel holder = new WidthFollowingPanel(new BorderLayout());
  private final JScrollPane scroll = new JScrollPane(holder);
  private final JTextArea empty = Lines.line("main.emptyService");
  private Editor editor;
  private RowId shownRow;
  private Optional<EditorKind> shownKind = Optional.empty();
  private boolean shownGone;

  /**
   * The look and feel the panel's parts have. Added 2026-12-25, u4-service-builder code-generation,
   * Step 20 review fixes.
   */
  private LookAndFeel themed = UIManager.getLookAndFeel();

  /**
   * Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: {@code paste}
   * asks for the text of "Edit all…" (Changed 2026-12-26, u4-service-builder code-generation, Step
   * 20 feedback 15-20: it was "Paste several…"). {@code hymns} asks the hymn editor's questions
   * (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 16).
   */
  public EditorPanel(
      MainWindowViewModel model,
      UiText text,
      ScheduleRolesViewModel roles,
      AddressAsker link,
      PasteAsker paste,
      HymnAsker hymns) {
    this.model = model;
    this.text = text;
    this.roles = roles;
    this.link = link;
    this.paste = paste;
    this.hymns = hymns;
    this.warnings = new TextWarning(text);
    scroll.setName("main.editorPanel");
    scroll.setBorder(BorderFactory.createEmptyBorder());
    // Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 21.
    scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    scroll.getVerticalScrollBar().setUnitIncrement(16);
    empty.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
  }

  public JScrollPane component() {
    return scroll;
  }

  /** Shows the selected row's editor, or the empty-service text when it is not empty. */
  public void show(Optional<EditorView> view, String emptyService) {
    retheme();
    if (!emptyService.isEmpty()) {
      clear();
      empty.setText(emptyService);
      holder.add(Panels.top(empty), BorderLayout.CENTER);
      refresh();
      return;
    }
    if (view.isEmpty()) {
      clear();
      refresh();
      return;
    }
    EditorView shown = view.get();
    boolean same =
        editor != null
            && shown.row().id().equals(shownRow)
            && shown.kind().equals(shownKind)
            && shown.typeGone() == shownGone;
    if (same) {
      editor.update(shown);
      return;
    }
    clear();
    editor = build(shown);
    shownRow = shown.row().id();
    shownKind = shown.kind();
    shownGone = shown.typeGone();
    holder.add(Panels.top(editor.component()), BorderLayout.CENTER);
    refresh();
  }

  /** Enter in the slide list: the focus moves to the editor's first field. */
  public void focusEditor() {
    if (editor != null) {
      editor.firstField().requestFocusInWindow();
    }
  }

  /**
   * After the "Hymn not saved" or "Hymn not deleted" dialog: the focus goes back to the button that
   * started the action in this row, or to the lyrics box; nothing when another row is shown (U5
   * R18). Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 16.
   */
  public void focusAfterHymnProblem(RowId row, ShareKind kind) {
    if (editor instanceof HymnEditor hymn && row.equals(shownRow)) {
      hymn.afterProblem(kind).requestFocusInWindow();
    }
  }

  private Editor build(EditorView view) {
    if (view.typeGone()) {
      return new GoneTypeNote(model, text, view);
    }
    if (view.kind().isEmpty()) {
      return new StaticNote(text, view);
    }
    return switch (view.kind().get()) {
      case PASSAGE, REFERENCE_PASSAGE -> new PassageEditor(model, text, view);
      case HYMN -> new HymnEditor(model, text, hymns, view);
      case TEXT_BLOCKS -> new TextEditor(model, text, warnings, link, paste, view);
      case CATECHISM -> new CatechismEditor(model, text, warnings, link, view);
      case QUOTE -> new QuoteEditor(model, text, warnings, link, view);
      case SCHEDULE -> new ScheduleEditor(model, text, roles, view);
      case HEADER -> new HeaderEditor(model, text, view);
      // Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3.
      case SERMON -> new SermonEditor(model, text, view);
      case TITLE_ONLY -> new TitleOnlyEditor(model, text, view);
      case STATIC -> new StaticNote(text, view);
    };
  }

  private void clear() {
    holder.removeAll();
    editor = null;
    shownRow = null;
    shownKind = Optional.empty();
    shownGone = false;
  }

  private void refresh() {
    holder.revalidate();
    holder.repaint();
  }

  /**
   * Gives the parts the theme now in use before they show: a theme switch only reaches parts in a
   * window, so not the empty-service text while it is away. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes.
   */
  private void retheme() {
    if (UIManager.getLookAndFeel() != themed) {
      themed = UIManager.getLookAndFeel();
      SwingUtilities.updateComponentTreeUI(scroll);
      SwingUtilities.updateComponentTreeUI(empty);
    }
  }
}
