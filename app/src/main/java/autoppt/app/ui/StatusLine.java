package autoppt.app.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;

/**
 * A wrapping status line ({@link Lines}) with the colour icon of its status at its left, in place
 * of the text symbol ({@link Status}). It is hidden while empty. A screen reader hears the icon's
 * meaning with the text, except after {@link #showDecorated} (Changed 2026-12-26,
 * u4-service-builder code-generation, Step 20 feedback 23) and {@link #showDot}. {@link #label}
 * does the same for a one-line {@link JLabel}. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 2.
 */
public final class StatusLine extends JPanel {

  private static final long serialVersionUID = 1L;

  /**
   * The icons' words (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3).
   */
  private static final UiText TEXT = new UiText();

  private final JLabel mark = new JLabel();
  private final JTextArea line;

  /** A status line whose text has this stable component id. */
  public StatusLine(String id) {
    super(new BorderLayout(6, 0));
    setOpaque(false);
    line = Lines.line(id);
    mark.setVerticalAlignment(SwingConstants.TOP);
    mark.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));
    add(mark, BorderLayout.WEST);
    add(line, BorderLayout.CENTER);
    show("");
  }

  /** Shows the text, with the icon of its leading symbol if it has one; hidden when empty. */
  public void show(String text) {
    display(Status.split(text));
  }

  /** Shows the text with this icon, whatever symbol it starts with; hidden when empty. */
  public void show(String text, StatusIcon icon) {
    display(Status.splitAs(text, icon));
  }

  /**
   * As {@link #show(String, StatusIcon)}, with an icon for the eye only: a screen reader hears the
   * text alone. Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 23.
   */
  public void showDecorated(String text, StatusIcon icon) {
    Status.Split split = Status.splitAs(text, icon);
    display(split);
    getAccessibleContext().setAccessibleName(split.text());
  }

  /**
   * Shows the text with this dot at its left, for the eye only: a screen reader hears the text
   * alone, not what the dot means on the sign-in status. Added 2026-12-30, u5-hymns-and-sharing
   * code-generation, Step 22.
   */
  public void showDot(String text, StatusDot dot) {
    mark.setIcon(dot.sized(line.getFont()));
    mark.setVisible(true);
    line.setText(text);
    getAccessibleContext().setAccessibleName(text);
    setVisible(!text.isEmpty());
  }

  private void display(Status.Split split) {
    mark.setIcon(split.icon().map(icon -> icon.sized(line.getFont())).orElse(null));
    mark.setVisible(split.icon().isPresent());
    line.setText(split.text());
    getAccessibleContext()
        .setAccessibleName(split.icon().map(icon -> word(icon) + " ").orElse("") + split.text());
    setVisible(!split.text().isEmpty());
  }

  /** As tall as the text alone would be, so a column lays the line out as it did the text. */
  @Override
  public Dimension getMaximumSize() {
    return new Dimension(Integer.MAX_VALUE, line.getMaximumSize().height);
  }

  /** Sets the label's text, with the icon of its leading symbol if it has one. */
  public static void label(JLabel label, String text) {
    label(label, Status.split(text));
  }

  /** Sets the label's text with this icon, whatever symbol it starts with. */
  public static void label(JLabel label, String text, StatusIcon icon) {
    label(label, Status.splitAs(text, icon));
  }

  private static void label(JLabel label, Status.Split split) {
    label.setIcon(split.icon().map(icon -> icon.sized(label.getFont())).orElse(null));
    label.setText(split.text());
    label
        .getAccessibleContext()
        .setAccessibleDescription(split.icon().map(StatusLine::word).orElse(null));
  }

  private static String word(StatusIcon icon) {
    return TEXT.get(icon.key());
  }
}
