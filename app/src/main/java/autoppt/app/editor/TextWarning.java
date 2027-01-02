package autoppt.app.editor;

import autoppt.app.ui.UiText;
import autoppt.core.layout.TextBlockLayout;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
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
 * The warning under a text box: it shows while the box holds anything the layout writes as plain
 * text, and goes away as soon as the text no longer has one.
 *
 * <p>The text is parsed with the same CommonMark parser as the layout (core's {@code
 * TextBlockLayout}), so the warning shows for exactly what the layout writes as plain text: a
 * heading, a block quote, a code block or inline code, HTML or an image. A line that starts and
 * ends with {@code |} (a pasted table) is found by itself, since CommonMark reads it as text.
 *
 * <p>It also shows for two or more emphasis marks in a row left as text in a box that has words,
 * such as {@code a ** b}. What counts as nothing to see has its own warning: a horizontal line
 * (such as {@code ---}, or two bold marks around a space on a line of their own), a link, bold or
 * italic part with nothing to see, such as {@code [](example)}, and such marks in a box with no
 * words, such as a box holding only {@code **} or {@code __}. A box with both kinds shows only the
 * plain-text one.
 *
 * <p>Whether marks have words around them is decided for the whole box, by the layout's rule for
 * what shows ({@link TextBlockLayout#hasVisibleText}): a box with words is laid out, and then every
 * mark left as text is written on the slide, a line holding only {@code **} included; a box with no
 * words makes nothing.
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

  private static final Parser PARSER = Parser.builder().build();

  private final UiText text;

  public TextWarning(UiText text) {
    this.text = Objects.requireNonNull(text, "text");
  }

  /** The warning line for the box's text; empty when there is nothing to warn about. */
  public String warning(String boxText) {
    if (boxText == null || boxText.isBlank()) {
      return "";
    }
    String markdown = boxText.replace("\r\n", "\n").replace('\r', '\n');
    String[] lines = markdown.split("\n");
    Node document = PARSER.parse(markdown);
    boolean hasWords = TextBlockLayout.hasVisibleText(markdown);
    if (holdsPastedTable(lines) || holds(document, node -> showsAsPlainText(node, hasWords))) {
      return text.get("text.plainWarning");
    }
    return holds(document, node -> showsNothing(node, hasWords))
        ? text.get("text.hiddenWarning")
        : "";
  }

  private static boolean holdsPastedTable(String[] lines) {
    for (String line : lines) {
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

  private static boolean showsAsPlainText(Node node, boolean hasWords) {
    if (node instanceof Text words) {
      return holdsMarks(words) && hasWords;
    }
    return PLAIN_TEXT.contains(node.getClass());
  }

  /** Marks that paired are not in the text, so two in a row here did not pair. */
  private static boolean holdsMarks(Text words) {
    return words.getLiteral().contains("**") || words.getLiteral().contains("__");
  }

  private static boolean showsNothing(Node node, boolean hasWords) {
    if (node instanceof Text words) {
      return holdsMarks(words) && !hasWords;
    }
    if (node instanceof Link || node instanceof Emphasis || node instanceof StrongEmphasis) {
      return !TextBlockLayout.hasVisibleContent(node);
    }
    // A horizontal line, an empty bold line such as "** **" among them.
    return node instanceof ThematicBreak;
  }
}
