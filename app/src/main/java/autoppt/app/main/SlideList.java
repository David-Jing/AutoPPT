package autoppt.app.main;

import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import autoppt.core.service.AddSlideMenu;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.event.ActionEvent;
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
import javax.swing.ListSelectionModel;
import javax.swing.TransferHandler;

/**
 * The slide list on the left of the main window (frontend-components SlideList, M2, R30): the rows
 * in list order with {@link RowRenderer}, "(no rows)" when the service is empty, and under it "+
 * Add slide", Remove, Move up and Move down. Up and Down select; Alt+Up and Alt+Down move; Delete
 * removes; Enter moves the focus to the editor. A row is dragged by a {@link TransferHandler}, with
 * the list's own line where the row will drop. Every change goes to {@link MainWindowViewModel}.
 * Added 2026-12-25, u4-service-builder code-generation, Step 16.
 */
final class SlideList {

  private static final String LIST = "list";
  private static final String EMPTY = "empty";

  private final MainWindowViewModel model;
  private final UiText text;
  private final DefaultListModel<MainWindowViewModel.RowView> rows = new DefaultListModel<>();
  private final JList<MainWindowViewModel.RowView> list = new JList<>(rows);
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
    JScrollPane scroll = new JScrollPane(list);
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
    panel.setPreferredSize(new Dimension(320, 400));
    panel.add(shown, BorderLayout.CENTER);
    panel.add(buttons, BorderLayout.SOUTH);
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
      boolean any = index >= 0;
      remove.setEnabled(any);
      moveUp.setEnabled(any && index > 0);
      moveDown.setEnabled(any && index < shownRows.size() - 1);
    } finally {
      rendering = false;
    }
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
