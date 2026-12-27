package autoppt.app.editor;

import autoppt.app.ui.UiText;
import autoppt.core.layout.TextBlockLayout;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.Code;
import org.commonmark.node.Emphasis;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.Heading;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.Text;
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
 *
 * <p>It also shows for two or more emphasis marks in a row left as text, such as {@code **} with no
 * partner. A link, bold or italic part with nothing to see has its own warning, for example {@code
 * [](example)} or two bold marks around a space. A box with both kinds shows only the plain-text
 * one. Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 30.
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
          Image.class);

  // A line of two bold marks around spaces only. CommonMark reads it as a horizontal line, but what
  // was typed is an empty bold part. Added 2026-12-26, u4-service-builder code-generation, Step 20
  // feedback 30.
  private static final Pattern EMPTY_BOLD_LINE = Pattern.compile("\\*\\*\\s+\\*\\*|__\\s+__");

  private static final Parser PARSER = Parser.builder().build();

  private final UiText text;

  public TextWarning(UiText text) {
    this.text = Objects.requireNonNull(text, "text");
  }

  /**
   * The warning line for the box's text; empty when there is nothing to warn about. Changed
   * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 30.
   */
  public String warning(String boxText) {
    if (boxText == null || boxText.isBlank()) {
      return "";
    }
    String markdown = boxText.replace("\r\n", "\n").replace('\r', '\n');
    Node document = PARSER.parse(markdown);
    if (holdsPastedTable(markdown) || holds(document, TextWarning::showsAsPlainText)) {
      return text.get("text.plainWarning");
    }
    return holds(document, TextWarning::showsNothing) ? text.get("text.hiddenWarning") : "";
  }

  private static boolean holdsPastedTable(String markdown) {
    for (String line : markdown.split("\n")) {
      String stripped = line.strip();
      if (stripped.length() >= 2 && stripped.startsWith("|") && stripped.endsWith("|")) {
        return true;
      }
    }
    return false;
  }

  /** Whether the node or anything inside it passes the test. */
  private static boolean holds(Node node, Predicate<Node> test) {
    if (test.test(node)) {
      return true;
    }
    for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
      if (holds(child, test)) {
        return true;
      }
    }
    return false;
  }

  private static boolean showsAsPlainText(Node node) {
    if (node instanceof Text words) {
      // Marks that paired are not in the text, so two in a row here did not pair.
      return words.getLiteral().contains("**") || words.getLiteral().contains("__");
    }
    if (node instanceof ThematicBreak line) {
      return !isEmptyBold(line);
    }
    return PLAIN_TEXT.contains(node.getClass());
  }

  private static boolean showsNothing(Node node) {
    if (node instanceof Link || node instanceof Emphasis || node instanceof StrongEmphasis) {
      return !TextBlockLayout.hasVisibleContent(node);
    }
    return node instanceof ThematicBreak line && isEmptyBold(line);
  }

  private static boolean isEmptyBold(ThematicBreak line) {
    return EMPTY_BOLD_LINE.matcher(line.getLiteral().strip()).matches();
  }
}
