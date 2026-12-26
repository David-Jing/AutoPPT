package autoppt.app.ui;

import java.awt.Insets;
import javax.swing.Icon;
import javax.swing.JLabel;

/**
 * A one-line label that cuts its text with "…" when it is narrower than the text, and has the whole
 * text in its tooltip and accessible name. It is cut again each time it is laid out, so a wider
 * window shows more of it. Added 2026-12-25, u4-service-builder code-generation, Step 20 review
 * fixes.
 */
public final class CutLabel extends JLabel {

  private static final long serialVersionUID = 1L;

  private String whole = "";

  /** Shows this line, cut to fit the label's width. */
  public void showWhole(String line) {
    whole = line;
    setToolTipText(line.isEmpty() ? null : line);
    getAccessibleContext().setAccessibleName(line);
    cut();
  }

  @Override
  public void setBounds(int x, int y, int width, int height) {
    super.setBounds(x, y, width, height);
    cut();
  }

  /** Sets the label's text to what fits; before it has a width, to the whole line. */
  private void cut() {
    // Null only while the superclass is being built.
    if (whole == null) {
      return;
    }
    if (getWidth() <= 0) {
      setText(whole);
      return;
    }
    Insets insets = getInsets();
    Icon icon = getIcon();
    int room =
        getWidth()
            - insets.left
            - insets.right
            - (icon == null ? 0 : icon.getIconWidth() + getIconTextGap());
    setText(Widths.cut(whole, room, getFontMetrics(getFont())::stringWidth));
  }
}
