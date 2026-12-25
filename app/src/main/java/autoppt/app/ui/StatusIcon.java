package autoppt.app.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.Icon;

/**
 * The colour icons of the status lines: an amber triangle for a warning, a green circle with a tick
 * for done, a red circle with a cross for a problem. They are drawn as shapes each time they are
 * painted, so they stay sharp on a high-density screen, and their colours are fixed, so they look
 * the same in both themes and on every platform. An icon is {@value #DEFAULT_SIZE} pixels unless
 * {@link #sized(Font)} gives it a font's size. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 2. The words for what each means are in messages.properties,
 * read through {@link UiText} by their {@link #key()} (Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 3).
 */
public enum StatusIcon implements Icon {
  WARNING("status.warning"),
  DONE("status.done"),
  PROBLEM("status.problem");

  static final int DEFAULT_SIZE = 14;

  /** The shapes are drawn in a square of this side and scaled to the icon's size. */
  private static final double DRAWING = 16;

  private static final Color AMBER = new Color(0xF5A623);
  private static final Color DARK = new Color(0x1F1F1F);
  private static final Color GREEN = new Color(0x2E9E44);
  private static final Color RED = new Color(0xD93025);

  private final String key;

  StatusIcon(String key) {
    this.key = key;
  }

  /** The message key of what the icon means, for a screen reader. */
  public String key() {
    return key;
  }

  /** This icon as large as the font's size in points. */
  public Icon sized(Font font) {
    return sized(Math.round(font.getSize2D()));
  }

  Icon sized(int size) {
    return new Sized(this, size);
  }

  @Override
  public void paintIcon(Component component, Graphics graphics, int x, int y) {
    paint(graphics, x, y, DEFAULT_SIZE);
  }

  @Override
  public int getIconWidth() {
    return DEFAULT_SIZE;
  }

  @Override
  public int getIconHeight() {
    return DEFAULT_SIZE;
  }

  private void paint(Graphics graphics, int x, int y, int size) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      g.translate(x, y);
      g.scale(size / DRAWING, size / DRAWING);
      switch (this) {
        case WARNING -> warning(g);
        case DONE -> {
          circle(g, GREEN);
          Path2D tick = new Path2D.Double();
          tick.moveTo(4.2, 8.4);
          tick.lineTo(6.9, 11);
          tick.lineTo(11.8, 5.4);
          mark(g, tick);
        }
        case PROBLEM -> {
          circle(g, RED);
          Path2D cross = new Path2D.Double();
          cross.moveTo(5.3, 5.3);
          cross.lineTo(10.7, 10.7);
          cross.moveTo(10.7, 5.3);
          cross.lineTo(5.3, 10.7);
          mark(g, cross);
        }
      }
    } finally {
      g.dispose();
    }
  }

  private static void warning(Graphics2D g) {
    Path2D triangle = new Path2D.Double();
    triangle.moveTo(8, 1);
    triangle.lineTo(15.5, 14.5);
    triangle.lineTo(0.5, 14.5);
    triangle.closePath();
    g.setColor(AMBER);
    g.fill(triangle);
    g.setColor(DARK);
    g.fill(new RoundRectangle2D.Double(7.1, 5.5, 1.8, 4.8, 1.8, 1.8));
    g.fill(new Ellipse2D.Double(6.95, 11.2, 2.1, 2.1));
  }

  private static void circle(Graphics2D g, Color colour) {
    g.setColor(colour);
    g.fill(new Ellipse2D.Double(0.5, 0.5, 15, 15));
  }

  /** The white tick or cross on a circle. */
  private static void mark(Graphics2D g, Path2D shape) {
    g.setColor(Color.WHITE);
    g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(shape);
  }

  /** One of the icons at a size of its own. */
  private record Sized(StatusIcon icon, int size) implements Icon {
    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
      icon.paint(graphics, x, y, size);
    }

    @Override
    public int getIconWidth() {
      return size;
    }

    @Override
    public int getIconHeight() {
      return size;
    }
  }
}
