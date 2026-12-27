package autoppt.app.editor;

import autoppt.app.editor.TextMarkers.Edit;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.KeyboardFocusManager;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.UIManager;

/**
 * One text box of the TextEditor table (frontend-components TextEditor, M3f to M3h): the Bold,
 * Italic, Bullet list, Numbered list and Link buttons, a plain text area that shows the Markdown
 * markers as typed, and the plain-text warning under it. The buttons write markers through {@link
 * TextMarkers}; the warning comes from {@link TextWarning}. Added 2026-12-25, u4-service-builder
 * code-generation, Step 16. Changed 2026-12-25, u4-service-builder code-generation, Step 20
 * feedback 2.
 */
final class TextBox {

  // The box to its warning line, as any field's (Changed 2026-12-26, u4-service-builder
  // code-generation, Step 20 feedback 29).
  private final JPanel panel = new JPanel(new BorderLayout(0, EditorParts.PART_GAP));
  private final JTextArea area = new JTextArea(5, 40);
  private final StatusLine warning;
  private final TextWarning warnings;

  /**
   * @param name the box's stable name; each button's name adds its own part
   * @param numberedList whether the box offers Numbered list (not when the app numbers the items)
   * @param extra buttons at the right of the toolbar, for example an item's Up, Down and Remove
   * @param typed told each change the user makes
   */
  TextBox(
      String name,
      UiText text,
      TextWarning warnings,
      AddressAsker link,
      boolean numberedList,
      List<JButton> extra,
      Consumer<String> typed) {
    this.warnings = warnings;
    area.setName(name);
    area.setLineWrap(true);
    area.setWrapStyleWord(true);
    // Every Enter is a new line on the slide (U3 Q9); Tab moves to the next control.
    area.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null);
    area.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);
    area.getAccessibleContext().setAccessibleName(name);
    warning = new StatusLine(name + ".warning");
    EditorParts.onChange(
        area,
        changed -> {
          showWarning();
          typed.accept(changed);
        });

    JPanel tools = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
    // "B" is drawn bold and "I" italic (Changed 2026-12-26, u4-service-builder code-generation,
    // Step 20 feedback 28).
    tools.add(
        styled(
            marker(
                name + ".bold",
                text.get("text.bold"),
                text.get("text.boldName"),
                TextMarkers::bold),
            Font.BOLD));
    tools.add(
        styled(
            marker(
                name + ".italic",
                text.get("text.italic"),
                text.get("text.italicName"),
                TextMarkers::italic),
            Font.ITALIC));
    tools.add(
        marker(
            name + ".bullet",
            text.get("text.bullet"),
            text.get("text.bulletName"),
            TextMarkers::bulletList));
    if (numberedList) {
      tools.add(
          marker(
              name + ".numbered",
              text.get("text.numbered"),
              text.get("text.numberedName"),
              TextMarkers::numberedList));
    }
    tools.add(
        EditorParts.button(
            name + ".link",
            text.get("text.link"),
            () -> link.ask(area).ifPresent(address -> apply(e -> TextMarkers.link(e, address)))));
    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
    extra.forEach(right::add);
    JPanel bar = new JPanel(new BorderLayout());
    bar.add(tools, BorderLayout.WEST);
    bar.add(right, BorderLayout.EAST);

    panel.add(bar, BorderLayout.NORTH);
    // A swipe over a box with nothing to scroll scrolls the editor (Changed 2026-12-26,
    // u4-service-builder code-generation, Step 20 feedback 15-20).
    panel.add(EditorParts.scrollBox(area), BorderLayout.CENTER);
    panel.add(warning, BorderLayout.SOUTH);
  }

  private JButton marker(String name, String symbol, String plainName, UnaryOperator<Edit> change) {
    return EditorParts.symbolButton(name, symbol, plainName, () -> apply(change));
  }

  /**
   * The button, with its label in the look and feel's button font in the given style, also after a
   * theme switch. Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 28.
   */
  private static JButton styled(JButton button, int style) {
    restyle(button, style);
    button.addPropertyChangeListener("UI", event -> restyle(button, style));
    return button;
  }

  /** Always from the look and feel's font, so a style is never added to a styled one. */
  private static void restyle(JButton button, int style) {
    button.setFont(UIManager.getFont("Button.font").deriveFont(style));
  }

  /**
   * Writes a button's markers into the box as a user change, and keeps the selection. It is the
   * operator's own change, so the box keeps its history and one undo takes the markers out again.
   * Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
   */
  private void apply(UnaryOperator<Edit> change) {
    int start = Math.min(area.getSelectionStart(), area.getSelectionEnd());
    int end = Math.max(area.getSelectionStart(), area.getSelectionEnd());
    Edit edit = change.apply(new Edit(area.getText(), start, end));
    area.setText(edit.text());
    area.select(edit.start(), edit.end());
    area.requestFocusInWindow();
  }

  JPanel component() {
    return panel;
  }

  JTextArea area() {
    return area;
  }

  /** The model's text, shown without telling it back. */
  void show(String text) {
    EditorParts.setQuietly(area, text);
    showWarning();
  }

  private void showWarning() {
    warning.show(warnings.warning(area.getText()));
  }
}
