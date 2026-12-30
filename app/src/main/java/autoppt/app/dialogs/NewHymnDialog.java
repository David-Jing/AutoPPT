package autoppt.app.dialogs;

import autoppt.app.editor.EditorParts;
import autoppt.app.editor.HymnAsker;
import autoppt.app.ui.Contrast;
import autoppt.app.ui.FieldUndo;
import autoppt.app.ui.OrderedFocus;
import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.KeyboardFocusManager;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * "New hymn" (U5 frontend-components NewHymnDialog; mockup M3e): Title and Lyrics, then Cancel and
 * Add hymn. Add hymn is off until both show something, and is the default button. Enter in the
 * lyrics is a new line, Tab moves the focus, and Escape and Cancel change nothing. Added
 * 2026-12-30, u5-hymns-and-sharing code-generation, Step 15.
 */
final class NewHymnDialog {

  /** The dialog's fields and buttons, built apart from it so they can be tested with no window. */
  record Parts(JTextField title, JTextArea lyrics, JButton cancel, JButton add) {}

  /** The lyrics box, which shows the hint while it is empty. */
  private static final class HintArea extends JTextArea {
    private static final long serialVersionUID = 1L;

    private final String hint;

    HintArea(String hint) {
      super(10, 40);
      this.hint = hint;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      super.paintComponent(graphics);
      if (getDocument().getLength() == 0) {
        Insets insets = getInsets();
        graphics.setFont(getFont());
        graphics.setColor(
            Contrast.muted(
                UIManager.getColor("Label.disabledForeground"),
                UIManager.getColor("Label.foreground"),
                getBackground(),
                4.5));
        graphics.drawString(hint, insets.left, insets.top + graphics.getFontMetrics().getAscent());
      }
    }
  }

  private NewHymnDialog() {}

  /** Asks and waits; nothing when cancelled. Swing thread only. */
  static Optional<HymnAsker.NewHymn> ask(Component opener, UiText text, OptionalInt titleMost) {
    @SuppressWarnings("unchecked")
    Optional<HymnAsker.NewHymn>[] result = new Optional[] {Optional.empty()};
    JDialog[] holder = new JDialog[1];
    Runnable cancel = () -> holder[0].dispose();
    JDialog dialog =
        Dialogs.modal(
            SwingUtilities.getWindowAncestor(opener), "newHymn", text.get("hymn.newTitle"), cancel);
    holder[0] = dialog;
    NewHymnViewModel model = new NewHymnViewModel(titleMost);
    Parts parts =
        fill(
            dialog.getRootPane(),
            text,
            model,
            titleMost,
            cancel,
            () -> {
              result[0] = Optional.of(model.hymn());
              dialog.dispose();
            });
    Dialogs.place(dialog, parts.title(), new Dimension(520, 420));
    dialog.setFocusTraversalPolicy(
        new OrderedFocus(List.of(parts.title(), parts.lyrics(), parts.cancel(), parts.add())));
    dialog.setVisible(true);
    opener.requestFocusInWindow();
    return result[0];
  }

  /** Builds the dialog's content, its default button and Escape in the root pane. */
  static Parts fill(
      JRootPane root,
      UiText text,
      NewHymnViewModel model,
      OptionalInt titleMost,
      Runnable cancel,
      Runnable add) {
    JButton no = Dialogs.button("newHymn.cancel", text.get("confirm.cancel"), cancel);
    JButton yes = Dialogs.button("newHymn.add", text.get("hymn.addHymn"), add);
    yes.setEnabled(false);

    JTextField title =
        EditorParts.titleField(
            "newHymn.title",
            titleMost,
            typed -> {
              model.setTitle(typed);
              yes.setEnabled(model.canAdd());
            });

    String hint = text.get("hymn.pasteHint");
    JTextArea lyrics = new HintArea(hint);
    lyrics.setName("newHymn.lyrics");
    lyrics.getAccessibleContext().setAccessibleDescription(hint);
    lyrics.setLineWrap(true);
    lyrics.setWrapStyleWord(true);
    // Tab moves to the next control; Enter is a new line (R18).
    lyrics.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null);
    lyrics.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);
    FieldUndo.install(lyrics);
    lyrics
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent event) {
                changed();
              }

              @Override
              public void removeUpdate(DocumentEvent event) {
                changed();
              }

              @Override
              public void changedUpdate(DocumentEvent event) {
                changed();
              }

              private void changed() {
                model.setLyrics(lyrics.getText());
                yes.setEnabled(model.canAdd());
              }
            });

    JPanel head = new JPanel();
    head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
    add(head, label(text.get("editor.title"), title));
    head.add(Box.createVerticalStrut(4));
    add(head, title);
    head.add(Box.createVerticalStrut(12));
    add(head, label(text.get("hymn.lyrics"), lyrics));
    JScrollPane scroll = new JScrollPane(lyrics);
    scroll.setName("newHymn.scroll");
    scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    JPanel content = new JPanel(new BorderLayout(0, 4));
    content.add(head, BorderLayout.NORTH);
    content.add(scroll, BorderLayout.CENTER);

    Dialogs.fill(root, content, Dialogs.buttons(no, yes), yes, cancel);
    return new Parts(title, lyrics, no, yes);
  }

  private static JLabel label(String text, JComponent field) {
    JLabel label = new JLabel(text);
    label.setLabelFor(field);
    return label;
  }

  private static void add(JPanel column, JComponent part) {
    part.setAlignmentX(Component.LEFT_ALIGNMENT);
    column.add(part);
  }
}
