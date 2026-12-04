package autoppt.core.layout;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Measures text with the bundled TeX Gyre Adventor (NFR15), the measurement font that stands in for
 * Century Gothic (fonts.yaml). Sizes and widths are in points.
 */
public final class TextMeasurer {

  /** The family name fonts.yaml maps Century Gothic to. */
  public static final String BUNDLED_FAMILY = "TeX Gyre Adventor";

  /** The bold face, under its own family name. */
  public static final String BUNDLED_BOLD_FAMILY = "TeX Gyre Adventor Bold";

  private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, true);

  private final Map<String, Font> fonts;

  TextMeasurer(Map<String, Font> fonts) {
    this.fonts = Map.copyOf(fonts);
  }

  /** The measurer over the bundled font files. */
  public static TextMeasurer bundled() {
    return Bundled.INSTANCE;
  }

  /** True when this measurer has the family. */
  public boolean supports(String family) {
    return fonts.containsKey(family);
  }

  /** The width of the text on one line. */
  public double width(String family, String text, double sizePt) {
    return font(family, sizePt).getStringBounds(text, CONTEXT).getWidth();
  }

  /** The height of one line: ascent, descent and leading. */
  public double lineHeight(String family, double sizePt) {
    LineMetrics metrics = font(family, sizePt).getLineMetrics("Hg", CONTEXT);
    return metrics.getAscent() + metrics.getDescent() + metrics.getLeading();
  }

  /**
   * The lines of the text wrapped at spaces within the width. A word wider than the width is broken
   * inside the word.
   */
  public List<String> wrap(String family, String text, double sizePt, double widthPt) {
    Font font = font(family, sizePt);
    List<String> lines = new ArrayList<>();
    StringBuilder line = new StringBuilder();
    for (String word : text.strip().split("\\s+")) {
      String candidate = line.isEmpty() ? word : line + " " + word;
      if (fits(font, candidate, widthPt)) {
        line.setLength(0);
        line.append(candidate);
        continue;
      }
      if (!line.isEmpty()) {
        lines.add(line.toString());
        line.setLength(0);
      }
      String rest = breakLongWord(font, word, widthPt, lines);
      line.append(rest);
    }
    if (!line.isEmpty()) {
      lines.add(line.toString());
    }
    return lines;
  }

  private static String breakLongWord(Font font, String word, double widthPt, List<String> lines) {
    String rest = word;
    while (!fits(font, rest, widthPt) && rest.length() > 1) {
      int end = 1;
      while (end < rest.length() && fits(font, rest.substring(0, end + 1), widthPt)) {
        end++;
      }
      lines.add(rest.substring(0, end));
      rest = rest.substring(end);
    }
    return rest;
  }

  private static boolean fits(Font font, String text, double widthPt) {
    return font.getStringBounds(text, CONTEXT).getWidth() <= widthPt;
  }

  private Font font(String family, double sizePt) {
    Font base = fonts.get(family);
    if (base == null) {
      throw new IllegalArgumentException("no measurement font " + family);
    }
    return base.deriveFont((float) sizePt);
  }

  private static final class Bundled {
    static final TextMeasurer INSTANCE =
        new TextMeasurer(
            Map.of(
                BUNDLED_FAMILY, load("/fonts/texgyreadventor-regular.otf"),
                BUNDLED_BOLD_FAMILY, load("/fonts/texgyreadventor-bold.otf")));

    private static Font load(String resource) {
      try (InputStream in =
          Optional.ofNullable(TextMeasurer.class.getResourceAsStream(resource))
              .orElseThrow(() -> new IllegalStateException("bundled font missing: " + resource))) {
        return Font.createFont(Font.TRUETYPE_FONT, in);
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      } catch (FontFormatException e) {
        throw new IllegalStateException("bundled font unreadable: " + resource, e);
      }
    }
  }
}
