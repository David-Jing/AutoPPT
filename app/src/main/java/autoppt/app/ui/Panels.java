package autoppt.app.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * Layout helpers that keep controls at their own size. A {@code BoxLayout} column given more height
 * than it needs hands the extra to rows whose maximum height is unbounded, and a button in a {@code
 * BorderLayout} side then grows to the row's height; these helpers prevent both.
 */
public final class Panels {

  private Panels() {}

  /** The content at the top of a panel, at its preferred height; the space below stays empty. */
  public static JPanel top(JComponent content) {
    JPanel panel = new JPanel(new BorderLayout());
    panel.add(content, BorderLayout.NORTH);
    return panel;
  }

  /**
   * The component at its preferred size, for a {@code BorderLayout} side: the side may be taller
   * than the component, which then sits at its top instead of stretching.
   */
  public static JPanel natural(JComponent component) {
    JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    panel.add(component);
    return panel;
  }
}
