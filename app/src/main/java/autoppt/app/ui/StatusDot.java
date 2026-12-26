package autoppt.app.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import javax.swing.Icon;

/**
 * The small colour dots of the sign-in status: green when signed in, amber while there is no
 * connection, red when signing in again is needed. Each is painted as a filled circle whose width
 * is {@value #DIAMETER} of the icon's side, centred in a square icon, so it reads as a small dot
 * beside the text. The colours are fixed, so they look the same in both themes and on every
 * platform. An icon is {@link StatusIcon#DEFAULT_SIZE} pixels unless {@link #sized(Font)} gives it
 * a font's size. The words for what each means are in messages.properties, read through {@link
 * UiText} by their {@link #key()}. Added 2026-12-25, u4-service-builder code-generation, Step 20
 * feedback 4.
 */
public enum StatusDot implements Icon {
  GREEN("status.signedIn", new Color(0x2E9E44)),
  AMBER("status.offline", new Color(0xF5A623)),
  RED("status.signInNeeded", new Color(0xD93025));

  private static final double DIAMETER = 0.6;

  private final String key;
  private final Color colour;

  StatusDot(String key, Color colour) {
    this.key = key;
    this.colour = colour;
  }

  /** The message key of what the dot means, for a screen reader. */
  public String key() {
    return key;
  }

  /** This dot in an icon as large as the font's size in points. */
  public Icon sized(Font font) {
    return sized(Math.round(font.getSize2D()));
  }

  Icon sized(int size) {
    return new Sized(this, size);
  }

  @Override
  public void paintIcon(Component component, Graphics graphics, int x, int y) {
    paint(graphics, x, y, StatusIcon.DEFAULT_SIZE);
  }

  @Override
  public int getIconWidth() {
    return StatusIcon.DEFAULT_SIZE;
  }

  @Override
  public int getIconHeight() {
    return StatusIcon.DEFAULT_SIZE;
  }

  private void paint(Graphics graphics, int x, int y, int size) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      double diameter = size * DIAMETER;
      double inset = (size - diameter) / 2;
      g.setColor(colour);
      g.fill(new Ellipse2D.Double(x + inset, y + inset, diameter, diameter));
    } finally {
      g.dispose();
    }
  }

  /** One of the dots at a size of its own. */
  private record Sized(StatusDot dot, int size) implements Icon {
    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
      dot.paint(graphics, x, y, size);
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
