package autoppt.app.main;

import autoppt.app.ui.UiText;
import autoppt.app.ui.Widths;
import autoppt.core.model.RowId;
import autoppt.core.service.AddSlideMenu;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.event.ActionEvent;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.DropMode;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ListModel;
import javax.swing.ListSelectionModel;
import javax.swing.TransferHandler;

/**
 * The slide list on the left of the main window (frontend-components SlideList, M2, R30): the rows
 * in list order with {@link RowRenderer}, "(no rows)" when the service is empty, and under it "+
 * Add slide", Remove, Move up and Move down. Up and Down select; Alt+Up and Alt+Down move; Delete
 * removes; Enter moves the focus to the editor. A row is dragged by a {@link TransferHandler}, with
 * the list's own line where the row will drop. Every change goes to {@link MainWindowViewModel}.
 * Added 2026-12-25, u4-service-builder code-generation, Step 16.
 *
 * <p>The list is as wide as its widest row, between its least width ({@link #fitWidth}) and {@link
 * #MOST_WIDTH}, and never scrolls sideways; a row wider than that keeps its name whole and has its
 * summary cut with "…". Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
 * Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8.
 */
final class SlideList {

  private static final String LIST = "list";
  private static final String EMPTY = "empty";

  /**
   * The design's width, which fits the buttons under the list. Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback.
   */
  private static final int LEAST_WIDTH = 320;

  /**
   * Half of the smallest window ({@link WindowPlace#MIN_WIDTH}): the other half still holds the
   * editor's heading and its one-line fields. Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback.
   */
  private static final int MOST_WIDTH = WindowPlace.MIN_WIDTH / 2;

  private static final int HEIGHT = 400;

  /**
   * A 20-character setting, the most the list draws, that the least width holds beside the longest
   * type name. Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20.
   */
  private static final String SAMPLE_SETTING = "1 Corinthians 13:4-7";

  private final MainWindowViewModel model;
  private final UiText text;
  private final DefaultListModel<MainWindowViewModel.RowView> rows = new DefaultListModel<>();

  private final JList<MainWindowViewModel.RowView> list = rowList(rows);
  private final JScrollPane scroll = rowScroll(list);
  private final CardLayout cards = new CardLayout();
  private final JPanel shown = new JPanel(cards);
  private final JPanel panel = new JPanel(new BorderLayout(0, 8));
  private final JButton addSlide;
  private final JButton remove;
  private final JButton moveUp;
  private final JButton moveDown;
  private boolean rendering;

  SlideList(MainWindowViewModel model, UiText text, Runnable focusEditor) {
    this.model = model;
    this.text = text;
    list.setName("main.slideList");
    list.getAccessibleContext().setAccessibleName(text.get("main.slideList"));
    list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    list.setCellRenderer(new RowRenderer(text));
    list.addListSelectionListener(
        event -> {
          MainWindowViewModel.RowView row = list.getSelectedValue();
          if (!rendering && !event.getValueIsAdjusting() && row != null) {
            model.select(row.id());
          }
        });
    bind("alt UP", "autoppt.moveUp", () -> selected().ifPresent(model::moveUp));
    bind("alt DOWN", "autoppt.moveDown", () -> selected().ifPresent(model::moveDown));
    bind("DELETE", "autoppt.remove", () -> selected().ifPresent(model::remove));
    bind("ENTER", "autoppt.toEditor", focusEditor);
    list.setDragEnabled(true);
    list.setDropMode(DropMode.INSERT);
    list.setTransferHandler(new MoveHandler());

    JLabel noRows = new JLabel(text.get("main.noRows"));
    noRows.setName("main.noRows");
    noRows.setVerticalAlignment(JLabel.TOP);
    noRows.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
    shown.add(scroll, LIST);
    shown.add(noRows, EMPTY);

    addSlide = button("main.addSlide", "main.addSlide", () -> {});
    addSlide.addActionListener(event -> showAddSlideMenu());
    remove = button("main.remove", "main.remove", () -> selected().ifPresent(model::remove));
    moveUp = button("main.moveUp", "main.moveUp", () -> selected().ifPresent(model::moveUp));
    moveDown =
        button("main.moveDown", "main.moveDown", () -> selected().ifPresent(model::moveDown));
    JPanel first = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    first.add(addSlide);
    first.add(remove);
    JPanel second = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    second.add(moveUp);
    second.add(moveDown);
    JPanel buttons = new JPanel(new BorderLayout(0, 6));
    buttons.add(first, BorderLayout.NORTH);
    buttons.add(second, BorderLayout.SOUTH);

    panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
    panel.setPreferredSize(new Dimension(LEAST_WIDTH, HEIGHT));
    panel.add(shown, BorderLayout.CENTER);
    panel.add(buttons, BorderLayout.SOUTH);
  }

  /**
   * A list whose rows are always as wide as its view, so there is nothing to scroll sideways. Built
   * apart from the panel so it can be tested with no window. Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback and Step 20 review fixes.
   */
  static <E> JList<E> rowList(ListModel<E> rows) {
    return new JList<>(rows) {
      private static final long serialVersionUID = 1L;

      @Override
      public boolean getScrollableTracksViewportWidth() {
        return true;
      }
    };
  }

  /**
   * The list's scroll pane, which scrolls up and down only. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes.
   */
  static JScrollPane rowScroll(JList<?> list) {
    JScrollPane scroll = new JScrollPane(list);
    scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    return scroll;
  }

  private JButton button(String name, String key, Runnable action) {
    JButton button = new JButton(text.get(key));
    button.setName(name);
    button.addActionListener(event -> action.run());
    return button;
  }

  private void bind(String key, String name, Runnable action) {
    list.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key), name);
    list.getActionMap()
        .put(
            name,
            new AbstractAction() {
              private static final long serialVersionUID = 1L;

              @Override
              public void actionPerformed(ActionEvent event) {
                action.run();
              }
            });
  }

  private Optional<RowId> selected() {
    return Optional.ofNullable(list.getSelectedValue()).map(MainWindowViewModel.RowView::id);
  }

  /** "+ Add slide": the named types by name, the static types in the "Static slide" submenu. */
  private void showAddSlideMenu() {
    AddSlideMenu menu = model.addSlideMenu();
    JPopupMenu popup = new JPopupMenu();
    popup.setName("main.addSlideMenu");
    for (AddSlideMenu.Choice choice : menu.slides()) {
      popup.add(item(choice));
    }
    if (!menu.statics().isEmpty()) {
      JMenu statics = new JMenu(text.get("main.staticSlide"));
      statics.setName("main.addSlide.static");
      for (AddSlideMenu.Choice choice : menu.statics()) {
        statics.add(item(choice));
      }
      popup.add(statics);
    }
    popup.show(addSlide, 0, addSlide.getHeight());
  }

  private JMenuItem item(AddSlideMenu.Choice choice) {
    JMenuItem item = new JMenuItem(choice.name());
    item.setName("main.addSlide." + choice.key());
    item.addActionListener(event -> model.add(choice.key()));
    return item;
  }

  JComponent component() {
    return panel;
  }

  JList<MainWindowViewModel.RowView> list() {
    return list;
  }

  /** Shows the rows and the selection, changing only what differs so a drag or a scroll stays. */
  void show(List<MainWindowViewModel.RowView> shownRows, Optional<RowId> selection) {
    rendering = true;
    try {
      if (rows.size() != shownRows.size()) {
        rows.clear();
        shownRows.forEach(rows::addElement);
      } else {
        for (int i = 0; i < shownRows.size(); i++) {
          if (!rows.get(i).equals(shownRows.get(i))) {
            rows.set(i, shownRows.get(i));
          }
        }
      }
      int index = -1;
      for (int i = 0; i < shownRows.size(); i++) {
        if (selection.equals(Optional.of(shownRows.get(i).id()))) {
          index = i;
        }
      }
      if (index < 0) {
        list.clearSelection();
      } else if (list.getSelectedIndex() != index) {
        list.setSelectedIndex(index);
        list.ensureIndexIsVisible(index);
      }
      cards.show(shown, shownRows.isEmpty() ? EMPTY : LIST);
      fitWidth(panel, scroll, list, model.slideTypeNames());
      boolean any = index >= 0;
      remove.setEnabled(any);
      moveUp.setEnabled(any && index > 0);
      moveDown.setEnabled(any && index < shownRows.size() - 1);
    } finally {
      rendering = false;
    }
  }

  /**
   * Widens or narrows the panel to the widest row, drawn as it is widest (selected and focused),
   * with room for the vertical scroll bar and the borders. The window is laid out again only when
   * the width changes. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
   * Static, so it can be tested with no window (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes).
   *
   * <p>The least width also holds a row of the longest slide type name with a setting of {@value
   * #SAMPLE_SETTING}, so a long passage seldom widens the list; when that is wider than {@link
   * #MOST_WIDTH}, it wins. Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback
   * 15-20.
   */
  static void fitWidth(
      JComponent panel,
      JScrollPane scroll,
      JList<MainWindowViewModel.RowView> list,
      Collection<String> typeNames) {
    int widest = 0;
    ListModel<MainWindowViewModel.RowView> rows = list.getModel();
    for (int i = 0; i < rows.getSize(); i++) {
      widest = Math.max(widest, rowWidth(list, rows.getElementAt(i)));
    }
    int sample =
        Widths.widest(
            typeNames,
            name ->
                rowWidth(
                    list,
                    new MainWindowViewModel.RowView(
                        new RowId("sample"), name, SAMPLE_SETTING, Optional.empty())));
    int around = scroll.getVerticalScrollBar().getPreferredSize().width;
    for (JComponent part : List.of(panel, scroll, list)) {
      Insets insets = part.getInsets();
      around += insets.left + insets.right;
    }
    int least = Math.max(LEAST_WIDTH, sample + around);
    int width = Widths.clamp(widest + around, least, Math.max(MOST_WIDTH, least));
    if (panel.getPreferredSize().width != width) {
      panel.setPreferredSize(new Dimension(width, HEIGHT));
      panel.revalidate();
    }
  }

  /** The row's own width, selected and focused: its marks, name, gap, setting and padding. */
  private static int rowWidth(
      JList<MainWindowViewModel.RowView> list, MainWindowViewModel.RowView row) {
    return list.getCellRenderer()
        .getListCellRendererComponent(list, row, 0, true, true)
        .getPreferredSize()
        .width;
  }

  /** Drag and drop inside the list: the dragged row's id goes to {@code moveTo} (W3, FR3.4). */
  private final class MoveHandler extends TransferHandler {
    private static final long serialVersionUID = 1L;

    @Override
    public int getSourceActions(JComponent component) {
      return MOVE;
    }

    @Override
    protected Transferable createTransferable(JComponent component) {
      MainWindowViewModel.RowView row = list.getSelectedValue();
      return row == null ? null : new StringSelection(row.id().value());
    }

    @Override
    public boolean canImport(TransferSupport support) {
      return support.isDrop()
          && support.getComponent() == list
          && support.isDataFlavorSupported(DataFlavor.stringFlavor);
    }

    @Override
    public boolean importData(TransferSupport support) {
      if (!canImport(support)) {
        return false;
      }
      try {
        String id = (String) support.getTransferable().getTransferData(DataFlavor.stringFlavor);
        JList.DropLocation drop = (JList.DropLocation) support.getDropLocation();
        model.moveTo(new RowId(id), drop.getIndex());
        return true;
      } catch (java.awt.datatransfer.UnsupportedFlavorException | java.io.IOException e) {
        return false;
      }
    }
  }
}
