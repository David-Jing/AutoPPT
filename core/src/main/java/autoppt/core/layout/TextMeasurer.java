package autoppt.core.layout;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Measures text with the bundled TeX Gyre Adventor, the measurement font that stands in for Century
 * Gothic (fonts.yaml). Sizes and widths are in points.
 */
public final class TextMeasurer {

  /** The family name fonts.yaml maps Century Gothic to. */
  public static final String BUNDLED_FAMILY = "TeX Gyre Adventor";

  /** The bold face, under its own family name. */
  public static final String BUNDLED_BOLD_FAMILY = "TeX Gyre Adventor Bold";

  // Fixed: no screen transform, anti-aliased, fractional widths. Line breaks must not depend on
  // the computer's screen or system, so never measure through a window's Graphics.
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
   * One wrapped line.
   *
   * @param endsMidWord true when the line ends inside a word that was too wide for the box, so it
   *     joins the next line with no space
   */
  public record Line(String text, boolean endsMidWord) {}

  /** The lines of the text wrapped at spaces within the width; see {@link #wrapLines}. */
  public List<String> wrap(String family, String text, double sizePt, double widthPt) {
    return wrapLines(family, text, sizePt, widthPt).stream().map(Line::text).toList();
  }

  /**
   * The lines of the text wrapped at spaces within the width. A word wider than the width is broken
   * inside the word, only between graphemes, and the line before the break is marked.
   */
  public List<Line> wrapLines(String family, String text, double sizePt, double widthPt) {
    Font font = font(family, sizePt);
    List<Line> lines = new ArrayList<>();
    String stripped = text.strip();
    if (stripped.isEmpty()) {
      return lines;
    }
    StringBuilder line = new StringBuilder();
    for (String word : stripped.split("\\s+")) {
      String candidate = line.isEmpty() ? word : line + " " + word;
      if (fits(font, candidate, widthPt)) {
        line.setLength(0);
        line.append(candidate);
        continue;
      }
      if (!line.isEmpty()) {
        lines.add(new Line(line.toString(), false));
        line.setLength(0);
      }
      line.append(breakLongWord(font, word, widthPt, lines));
    }
    if (!line.isEmpty()) {
      lines.add(new Line(line.toString(), false));
    }
    return lines;
  }

  /** The text of the lines joined back: a space between lines, none after a mid-word break. */
  public static String join(List<Line> lines) {
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < lines.size(); i++) {
      out.append(lines.get(i).text());
      if (i < lines.size() - 1 && !lines.get(i).endsMidWord()) {
        out.append(' ');
      }
    }
    return out.toString();
  }

  /**
   * Breaks the word between graphemes (what a reader sees as one letter, such as an accented letter
   * or a joined emoji); each full part is a mid-word line.
   */
  private static String breakLongWord(Font font, String word, double widthPt, List<Line> lines) {
    String rest = word;
    while (!fits(font, rest, widthPt)) {
      BreakIterator letters = BreakIterator.getCharacterInstance(Locale.ROOT);
      letters.setText(rest);
      int end = letters.next();
      if (end == BreakIterator.DONE || end >= rest.length()) {
        break;
      }
      for (int next = letters.next(); next != BreakIterator.DONE; next = letters.next()) {
        if (!fits(font, rest.substring(0, next), widthPt)) {
          break;
        }
        end = next;
      }
      if (end >= rest.length()) {
        break;
      }
      lines.add(new Line(rest.substring(0, end), true));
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
