package autoppt.app.editor;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.LayoutManager;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * Parts side by side that go on to the next line when the editor is too narrow for them, so the
 * editor never needs a sideways scroll. A hidden part takes no room. Added 2026-12-30,
 * u5-hymns-and-sharing code-generation, Step 16.
 */
final class WrapRow extends JPanel {

  private static final long serialVersionUID = 1L;

  /** {@code across} is the space between two parts on a line; lines are 4 px apart. */
  WrapRow(int across, JComponent... parts) {
    super(null);
    setOpaque(false);
    setLayout(new Wrapping(across));
    for (JComponent part : parts) {
      add(part);
    }
  }

  @Override
  public Dimension getMaximumSize() {
    return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
  }

  /** The height depends on the width, so a new width is laid out again. */
  @Override
  public void setBounds(int x, int y, int width, int height) {
    boolean wider = width != getWidth();
    super.setBounds(x, y, width, height);
    if (wider) {
      revalidate();
    }
  }

  private record Wrapping(int across) implements LayoutManager {

    /** Places the parts in {@code width} pixels, and returns the room they take. */
    private Dimension flow(Container row, int width, boolean place) {
      int x = 0;
      int y = 0;
      int line = 0;
      int widest = 0;
      for (Component part : row.getComponents()) {
        if (!part.isVisible()) {
          continue;
        }
        Dimension size = part.getPreferredSize();
        int wide = Math.min(size.width, width);
        if (x > 0 && x + wide > width) {
          y += line + EditorParts.PART_GAP;
          x = 0;
          line = 0;
        }
        if (place) {
          part.setBounds(x, y, wide, size.height);
        }
        widest = Math.max(widest, x + wide);
        x += wide + across;
        line = Math.max(line, size.height);
      }
      return new Dimension(widest, y + line);
    }

    @Override
    public Dimension preferredLayoutSize(Container row) {
      return flow(row, row.getWidth() > 0 ? row.getWidth() : Integer.MAX_VALUE / 2, false);
    }

    @Override
    public Dimension minimumLayoutSize(Container row) {
      return new Dimension(0, preferredLayoutSize(row).height);
    }

    @Override
    public void layoutContainer(Container row) {
      flow(row, row.getWidth(), true);
    }

    @Override
    public void addLayoutComponent(String name, Component part) {}

    @Override
    public void removeLayoutComponent(Component part) {}
  }
}
