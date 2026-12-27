package autoppt.app.editor;

import autoppt.app.main.MainWindowViewModel;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

/**
 * The editor of a {@code text-blocks} row, Announcements and Supplications (M3f,
 * frontend-components TextEditor): the Title and one box per item, each labelled "Item 1", "Item 2"
 * with its Up, Down and Remove, and "+ Add item" under the last. When the app numbers the items
 * (numberedItems), the boxes have no Numbered list button. Added 2026-12-25, u4-service-builder
 * code-generation, Step 16. Changed 2026-12-25, u4-service-builder code-generation, Step 20
 * feedback 2. "Edit all…" beside "+ Add item" edits all the items in one box. Changed 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 10-11, and 2026-12-26, u4-service-builder
 * code-generation, Step 20 feedback 15-20.
 */
final class TextEditor implements Editor {

  private final MainWindowViewModel model;
  private final UiText text;
  private final TextWarning warnings;
  private final AddressAsker link;
  private final PasteAsker paste;
  private final RowId id;
  private final boolean numbered;
  private final boolean hasTitle;
  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final StatusLine warning = new StatusLine("editor.warning");
  private final JTextField title;
  private final JPanel itemsPanel = new JPanel();
  private final JButton addItem;

  /**
   * "Edit all…", kept so the focus can go back to it after its dialog. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 12. Changed 2026-12-26, u4-service-builder
   * code-generation, Step 20 feedback 15-20: it was "Paste several…".
   */
  private final JButton pasteButton;

  private final List<TextBox> boxes = new ArrayList<>();
  private List<String> items;

  TextEditor(
      MainWindowViewModel model,
      UiText text,
      TextWarning warnings,
      AddressAsker link,
      PasteAsker paste,
      EditorView view) {
    this.model = model;
    this.text = text;
    this.warnings = warnings;
    this.link = link;
    this.paste = paste;
    this.id = view.row().id();
    this.numbered = view.numberedItems();
    this.hasTitle = view.titleField();
    this.items = view.row().items();
    title =
        EditorParts.titleField(
            "editor.title", view.titleMaxLength(), typed -> model.setTitle(id, typed));
    itemsPanel.setLayout(new BoxLayout(itemsPanel, BoxLayout.Y_AXIS));
    addItem = EditorParts.button("text.addItem", text.get("text.addItem"), this::addItem);
    pasteButton =
        EditorParts.button("text.pasteSeveral", text.get("text.pasteSeveral"), this::editAll);

    EditorParts.line(panel, heading);
    EditorParts.line(panel, warning);
    if (hasTitle) {
      // The empty-field note: added 2026-12-26, u4-service-builder code-generation, Step 20
      // feedback 13-14.
      EditorParts.group(
          panel,
          EditorParts.label(text.get("editor.title"), title),
          title,
          EditorParts.emptyNote(text, "title.emptyNote"));
    }
    EditorParts.line(panel, itemsPanel);
    // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11.
    JPanel adding = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    adding.add(addItem);
    adding.add(Box.createHorizontalStrut(8));
    adding.add(pasteButton);
    // The empty-items note: added 2026-12-26, u4-service-builder code-generation, Step 20 feedback
    // 13-14.
    EditorParts.group(panel, adding, EditorParts.emptyNote(text, "items.emptyNote"));
    buildBoxes();
    update(view);
  }

  private void buildBoxes() {
    itemsPanel.removeAll();
    boxes.clear();
    for (int i = 0; i < items.size(); i++) {
      int index = i;
      String name = "text.item" + (i + 1);
      List<JButton> moves =
          List.of(
              EditorParts.symbolButton(
                  name + ".up",
                  text.get("text.up"),
                  text.get("text.upName"),
                  () -> move(Items.moveUp(items, index))),
              EditorParts.symbolButton(
                  name + ".down",
                  text.get("text.down"),
                  text.get("text.downName"),
                  () -> move(Items.moveDown(items, index))),
              EditorParts.button(
                  name + ".remove",
                  text.get("text.remove"),
                  () -> move(Items.remove(items, index))));
      TextBox box =
          new TextBox(
              name,
              text,
              warnings,
              link,
              !numbered,
              moves,
              typed -> {
                items = Items.set(items, index, typed);
                model.setItems(id, items);
              });
      JPanel framed = box.component();
      framed.setBorder(BorderFactory.createTitledBorder(text.get("text.item", i + 1)));
      box.show(items.get(i));
      EditorParts.line(itemsPanel, framed);
      boxes.add(box);
    }
    // With no items the panel adds no space (Added 2026-12-26, u4-service-builder code-generation,
    // Step 20 feedback 29).
    itemsPanel.setVisible(!boxes.isEmpty());
    itemsPanel.revalidate();
    itemsPanel.repaint();
  }

  private void addItem() {
    move(Items.add(items));
    // "+ Add item" gives the new box the focus.
    boxes.getLast().area().requestFocusInWindow();
  }

  /**
   * "Edit all…": shows all the items in one box and puts what comes back in their place, as one
   * undo step. The window then shows the new boxes through {@link #update}. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 10-11. However the dialog closes, the
   * focus then goes back to the button (R36; Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 12). A box left as it was filled changes nothing, so an item
   * with a blank line inside is not split by Done alone (Changed 2026-12-26, u4-service-builder
   * code-generation, Step 20 feedback 15-20). That rule is {@link PastedItems#edited} (Changed
   * 2026-12-26, u4-service-builder code-generation, review-03 answers).
   */
  private void editAll() {
    String opened = PastedItems.join(items);
    paste
        .ask(panel, opened)
        .flatMap(done -> PastedItems.edited(opened, done))
        .ifPresent(changed -> model.setAllItems(id, changed));
    pasteButton.requestFocusInWindow();
  }

  /** An item was added, moved or removed: the boxes are built again in the new order. */
  private void move(List<String> changed) {
    if (changed.equals(items)) {
      return;
    }
    items = changed;
    model.setItems(id, items);
    buildBoxes();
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
    if (!view.row().items().equals(items)) {
      items = view.row().items();
      buildBoxes();
    }
  }

  @Override
  public JComponent firstField() {
    if (hasTitle) {
      return title;
    }
    return boxes.isEmpty() ? addItem : boxes.getFirst().area();
  }
}
