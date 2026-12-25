package autoppt.app.editor;

import autoppt.app.ui.UiText;
import java.util.Objects;
import java.util.Set;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.Code;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.Heading;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Node;
import org.commonmark.node.ThematicBreak;
import org.commonmark.parser.Parser;

/**
 * The warning under a text box (FR9.2, U3 Q8 B, frontend-components TextEditor): it shows while the
 * box holds anything the layout writes as plain text, and goes away as soon as the text no longer
 * has one. Added 2026-12-25, u4-service-builder code-generation, Step 15.
 *
 * <p>The text is parsed with the same CommonMark parser as the layout (core's {@code
 * TextBlockLayout}), so the warning shows for exactly what the layout cannot show: a heading, a
 * block quote, a code block or inline code, HTML, a horizontal line or an image. A line that starts
 * and ends with {@code |} (a pasted table) is found by itself, since CommonMark reads it as text.
 */
public final class TextWarning {

  private static final Set<Class<? extends Node>> PLAIN_TEXT =
      Set.of(
          Heading.class,
          BlockQuote.class,
          FencedCodeBlock.class,
          IndentedCodeBlock.class,
          Code.class,
          HtmlBlock.class,
          HtmlInline.class,
          ThematicBreak.class,
          Image.class);

  private static final Parser PARSER = Parser.builder().build();

  private final UiText text;

  public TextWarning(UiText text) {
    this.text = Objects.requireNonNull(text, "text");
  }

  /** The warning line for the box's text; empty when there is nothing to warn about. */
  public String warning(String boxText) {
    return showsAsPlainText(boxText) ? text.get("text.plainWarning") : "";
  }

  static boolean showsAsPlainText(String boxText) {
    if (boxText == null || boxText.isBlank()) {
      return false;
    }
    String markdown = boxText.replace("\r\n", "\n").replace('\r', '\n');
    for (String line : markdown.split("\n")) {
      String stripped = line.strip();
      if (stripped.length() >= 2 && stripped.startsWith("|") && stripped.endsWith("|")) {
        return true;
      }
    }
    return holdsPlainText(PARSER.parse(markdown));
  }

  private static boolean holdsPlainText(Node node) {
    if (PLAIN_TEXT.contains(node.getClass())) {
      return true;
    }
    for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
      if (holdsPlainText(child)) {
        return true;
      }
    }
    return false;
  }
}
