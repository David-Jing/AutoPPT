package autoppt.app.editor;

import autoppt.app.ui.Contrast;
import autoppt.app.ui.FieldUndo;
import autoppt.app.ui.Lines;
import autoppt.app.ui.UiText;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.util.OptionalInt;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import javax.swing.text.JTextComponent;

/**
 * The small Swing parts every editor is built from: a heading, labelled fields that tell the view
 * model each change, notes and warning lines (mockups M3, frontend-components). Only FlatLaf's own
 * fonts and colours are used. Added 2026-12-25, u4-service-builder code-generation, Step 16.
 */
final class EditorParts {

  /** Set while the view writes the model's text into a field, so the write is not a change. */
  private static final String QUIET = "autoppt.quiet";

  /**
   * The least contrast of an empty-field note on the editor (WCAG 1.4.3), as the slide list's
   * setting has. Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 13-14.
   */
  private static final double LEAST_CONTRAST = 4.5;

  private EditorParts() {}

  /** A column of parts, one under the other, each at the left. */
  static JPanel column() {
    JPanel panel = new JPanel();
    panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
    panel.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
    return panel;
  }

  /** Adds the part with a gap under it. */
  static void add(JPanel column, JComponent part) {
    part.setAlignmentX(Component.LEFT_ALIGNMENT);
    column.add(part);
    column.add(Box.createVerticalStrut(8));
  }

  /** The panel's heading, in FlatLaf's own heading style. */
  static JLabel heading(String name) {
    JLabel heading = new JLabel();
    heading.setName(name);
    heading.putClientProperty("FlatLaf.styleClass", "h3");
    return heading;
  }

  /** A visible label above the field it names (M3: "Every field has a visible label above it"). */
  static JLabel label(String text, JComponent field) {
    JLabel label = new JLabel(text);
    label.setLabelFor(field);
    return label;
  }

  /** A one-line field that tells {@code typed} every change the user makes. */
  static JTextField field(String name, Consumer<String> typed) {
    JTextField field = new JTextField(30);
    field.setName(name);
    onChange(field, typed);
    field.setMaximumSize(new Dimension(Integer.MAX_VALUE, field.getPreferredSize().height));
    return field;
  }

  /** A field whose length is limited to the type's most characters, counted as code points. */
  static JTextField titleField(String name, OptionalInt most, Consumer<String> typed) {
    JTextField field = field(name, typed);
    if (most.isPresent()) {
      ((AbstractDocument) field.getDocument()).setDocumentFilter(new Limit(most.getAsInt()));
    }
    return field;
  }

  /** A wrapping read-only line; hidden while empty. */
  static JTextArea note(String name, String text) {
    JTextArea note = Lines.line(name);
    Lines.show(note, text);
    return note;
  }

  /**
   * The note under a field that may be left empty, saying what an empty field does on the slides:
   * the {@code key}'s text, with the key for its name, in the slide list's muted grey. Added
   * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 13-14.
   */
  static JTextArea emptyNote(UiText text, String key, Object... arguments) {
    JTextArea note = note(key, text.get(key, arguments));
    mute(note);
    // A theme switch gives the note a new UI, and with it the theme's plain text colour.
    note.addPropertyChangeListener("UI", event -> mute(note));
    return note;
  }

  /**
   * The slide list's setting grey, made to read on the editor's own background: the theme's
   * disabled-text grey, moved toward the text colour as far as it needs.
   */
  private static void mute(JTextArea note) {
    note.setForeground(
        Contrast.muted(
            UIManager.getColor("Label.disabledForeground"),
            UIManager.getColor("Label.foreground"),
            UIManager.getColor("Panel.background"),
            LEAST_CONTRAST));
  }

  /**
   * The scroll pane of a text box inside the editor's own scroll pane. A wheel turn or swipe over
   * it goes on to the editor while the box shows no vertical scroll bar; a box that shows one
   * scrolls itself. Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20.
   * The boxes wrap their lines, and the pane never shows a horizontal scroll bar (Changed
   * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 21).
   */
  static JScrollPane scrollBox(JComponent box) {
    JScrollPane scroll = new JScrollPane(box);
    scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    scroll.addMouseWheelListener(
        event -> {
          Container editor = SwingUtilities.getAncestorOfClass(JScrollPane.class, scroll);
          if (editor != null && !scroll.getVerticalScrollBar().isVisible()) {
            editor.dispatchEvent(SwingUtilities.convertMouseEvent(scroll, event, editor));
          }
        });
    return scroll;
  }

  static JButton button(String name, String label, Runnable action) {
    JButton button = new JButton(label);
    button.setName(name);
    button.addActionListener(event -> action.run());
    return button;
  }

  /** A small button with a symbol for its label and a plain name for its tooltip and reader. */
  static JButton symbolButton(String name, String symbol, String plainName, Runnable action) {
    JButton button = button(name, symbol, action);
    button.setToolTipText(plainName);
    button.getAccessibleContext().setAccessibleName(plainName);
    return button;
  }

  /**
   * Tells {@code typed} each change the user makes; writes by {@link #setQuietly} are not told.
   * Every editable field of the editors comes through here, so here it also gets its own undo and
   * redo ({@link FieldUndo}). Changed 2026-12-25, u4-service-builder code-generation, Step 20
   * feedback.
   */
  static void onChange(JTextComponent field, Consumer<String> typed) {
    FieldUndo.install(field);
    tell(field, typed);
  }

  /**
   * As {@link #onChange}, for a search field: with nothing of its own to undo or redo, its keys go
   * on to the window ({@link FieldUndo#installPassingOn}). Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 2.
   */
  static void onSearch(JTextComponent field, Consumer<String> typed) {
    FieldUndo.installPassingOn(field);
    tell(field, typed);
  }

  private static void tell(JTextComponent field, Consumer<String> typed) {
    field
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
                if (field.getClientProperty(QUIET) == null) {
                  typed.accept(field.getText());
                }
              }
            });
  }

  /**
   * Shows the model's text without telling it back, and only when it differs, so the caret stays.
   * The field's undo history is then dropped, since it belonged to the text before. Changed
   * 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
   */
  static void setQuietly(JTextComponent field, String text) {
    if (field.getText().equals(text)) {
      return;
    }
    field.putClientProperty(QUIET, Boolean.TRUE);
    try {
      field.setText(text);
    } finally {
      field.putClientProperty(QUIET, null);
    }
    FieldUndo.forget(field);
  }

  /** Refuses typing past the most characters, counted as code points (R10). */
  private static final class Limit extends DocumentFilter {
    private final int most;

    Limit(int most) {
      this.most = most;
    }

    @Override
    public void insertString(FilterBypass bypass, int offset, String added, AttributeSet attributes)
        throws BadLocationException {
      replace(bypass, offset, 0, added, attributes);
    }

    @Override
    public void replace(
        FilterBypass bypass, int offset, int length, String added, AttributeSet attributes)
        throws BadLocationException {
      String now = bypass.getDocument().getText(0, bypass.getDocument().getLength());
      String kept = now.substring(0, offset) + now.substring(offset + length);
      String text = added == null ? "" : added;
      int room = most - kept.codePointCount(0, kept.length());
      if (room <= 0) {
        if (length > 0) {
          bypass.remove(offset, length);
        }
        return;
      }
      if (text.codePointCount(0, text.length()) > room) {
        text = text.substring(0, text.offsetByCodePoints(0, room));
      }
      bypass.replace(offset, length, text, attributes);
    }
  }
}
