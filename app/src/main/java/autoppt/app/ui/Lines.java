package autoppt.app.ui;

import javax.swing.BorderFactory;
import javax.swing.JTextArea;
import javax.swing.UIManager;

/**
 * A read-only text line that wraps, takes no focus and uses the theme's text colour, so it keeps
 * the theme's contrast.
 */
public final class Lines {

  private Lines() {}

  /** A wrapping line with a stable component id. */
  public static JTextArea line(String id) {
    JTextArea area = new JTextArea();
    area.setName(id);
    area.setEditable(false);
    area.setFocusable(false);
    area.setLineWrap(true);
    area.setWrapStyleWord(true);
    area.setOpaque(false);
    area.setBorder(BorderFactory.createEmptyBorder());
    area.setFont(UIManager.getFont("Label.font"));
    area.setForeground(UIManager.getColor("Label.foreground"));
    return area;
  }

  /** Sets the text and hides the line when it is empty. */
  public static void show(JTextArea area, String text) {
    area.setText(text);
    area.setVisible(!text.isEmpty());
  }
}
