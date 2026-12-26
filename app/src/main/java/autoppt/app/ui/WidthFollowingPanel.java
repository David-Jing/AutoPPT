package autoppt.app.ui;

import java.awt.Dimension;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import javax.swing.JPanel;
import javax.swing.Scrollable;

/**
 * A scroll pane's content that is always as wide as the part that shows, so it scrolls only up and
 * down, and its wrapped texts wrap again as the window narrows. A plain panel there is never
 * narrower than its preferred width, which wrapped texts keep from a wider window. Added
 * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 21.
 */
public final class WidthFollowingPanel extends JPanel implements Scrollable {

  private static final long serialVersionUID = 1L;

  /** One notch of the wheel, or one press of a scroll bar arrow. */
  private static final int STEP = 16;

  public WidthFollowingPanel(LayoutManager layout) {
    super(layout);
  }

  @Override
  public Dimension getPreferredScrollableViewportSize() {
    return getPreferredSize();
  }

  @Override
  public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
    return STEP;
  }

  /** A page is the height that shows. */
  @Override
  public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
    return visible.height;
  }

  @Override
  public boolean getScrollableTracksViewportWidth() {
    return true;
  }

  @Override
  public boolean getScrollableTracksViewportHeight() {
    return false;
  }
}
