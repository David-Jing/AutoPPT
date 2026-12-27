package autoppt.core.layout;

import autoppt.core.config.FontMap;
import autoppt.core.config.FontMetrics;
import autoppt.core.config.LayoutKind;
import autoppt.core.config.LayoutSettings;
import autoppt.core.layout.LayoutException.Reason;
import autoppt.core.layout.Paginator.Page;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Placeholder;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.RowId;
import autoppt.core.model.Style;
import autoppt.core.model.StyledRange;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import org.commonmark.node.Block;
import org.commonmark.node.Code;
import org.commonmark.node.Emphasis;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Link;
import org.commonmark.node.ListBlock;
import org.commonmark.node.ListItem;
import org.commonmark.node.Node;
import org.commonmark.node.OrderedList;
import org.commonmark.node.Paragraph;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.Text;
import org.commonmark.node.ThematicBreak;
import org.commonmark.parser.IncludeSourceSpans;
import org.commonmark.parser.Parser;

/**
 * The text-block layout for announcements, supplications, catechism and quotes (functional-spec W4;
 * BR5.1 to BR5.6, U3 Q7 B and Q8 B).
 *
 * <ol>
 *   <li>The CommonMark is parsed. Bold, italic, links, line breaks and bullet and numbered lists
 *       are rendered, every single Enter being a new line within the paragraph (Q9); anything else
 *       (a heading, a code block, a quote, HTML) is written as its plain text, with no warning (the
 *       editor warns while the user types).
 *   <li>Each paragraph is a unit, a list item counting as one. A numbered item shows the number
 *       written before it, "n.", a tab and its text, except that a list of all-equal numbers counts
 *       up; it hangs at the list's start plus the widest "n." of the list plus one normal space. A
 *       bullet item starts with one tab per nesting level for Google's bullets, and U3 writes its
 *       indents: the list's start plus that level's glyph plus one normal space. A nested list
 *       starts at its parent item's text.
 *   <li>A paragraph that fits on an empty slide moves whole. A taller one is split at English
 *       sentence boundaries into the fewest parts that each fit, as even as possible, each part
 *       written as one paragraph; a sentence taller than a slide is split at a word. A later part
 *       has no number and no bullet and keeps the item's indent.
 *   <li>The units are paginated with paragraphGap between them, and every slide carries the row's
 *       title ({@link Titles}). A quote ends with its source line, "— " and the source, aligned to
 *       the end and kept referenceRightIndent from the right edge, never on a slide of its own.
 *       Where the source line's slide has room, an empty paragraph (a blank line) takes the place
 *       of the paragraphGap above it; this is decided after the slides are divided, so it never
 *       adds a slide or moves text. (Changed 2026-12-26, u4-service-builder code-generation,
 *       passage layout feedback 34.)
 * </ol>
 *
 * <p>A paragraph with bold text is measured with the bold measurement font, so a bold run never
 * makes the slide overflow.
 *
 * <p>A text-blocks row with items (Announcements and Supplications) is laid out by {@link
 * #layoutItems}: each item is parsed and paginated on its own, so it starts its own slide and never
 * shares one. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5.
 *
 * <p>A numbered item keeps its number whatever it starts with: on the same line as its first text,
 * or on a line of its own before a list. {@link #hasVisibleText} is the one rule for whether an
 * item has anything to show. Added 2026-12-25, u4-service-builder code-generation, Step 20 review
 * fixes.
 */
public final class TextBlockLayout {

  /** The placeholder the text goes into. */
  public static final String TEXT = "{Text}";

  /** The placeholder the title goes into. */
  public static final String TITLE = "{Title}";

  /** What a quote's source line starts with (BR5.5). */
  static final String SOURCE_DASH = SlideText.SOURCE_DASH;

  /** A line break inside a paragraph, as Google Slides writes one. */
  static final char LINE_BREAK = '\u000b';

  /** Google's BULLET_DISC_CIRCLE_SQUARE glyphs, by nesting level. */
  private static final String[] BULLET_GLYPHS = {"\u25CF", "\u25CB", "\u25A0"};

  private static final double EPSILON = 1e-6;

  private final TextMeasurer measurer;
  private final LayoutSettings settings;
  private final FontMap fonts;

  /** A layout that measures with {@code measurer}, using the layout values and the font map. */
  public TextBlockLayout(TextMeasurer measurer, LayoutSettings settings, FontMap fonts) {
    this.measurer = measurer;
    this.settings = settings;
    this.fonts = fonts;
  }

  /** A measurement font with its fonts.yaml values. */
  private record Font(String family, double lineHeight, double widthScale) {}

  /**
   * One paragraph to write.
   *
   * @param styles bold, italic and links, on the paragraph's text
   * @param prefix written before the text of its first part only: "n.\t" or the bullet's tabs
   * @param first the paragraph style of its first part
   * @param later the paragraph style of a later part: the same start with no number or bullet
   * @param start where its text starts, in points from the inside of the box padding
   * @param endIndent the end indent, in points (the source line's)
   * @param keepWithPrevious true for the source line, and for the list that follows a number on its
   *     own line, so neither starts a slide without what comes before it (Changed 2026-12-25,
   *     u4-service-builder code-generation, Step 20 review fixes)
   */
  private record Para(
      String text,
      List<StyledRange> styles,
      String prefix,
      Optional<Style> first,
      Optional<Style> later,
      double start,
      double endIndent,
      boolean keepWithPrevious) {

    boolean bold() {
      return styles.stream().anyMatch(r -> r.style() instanceof Style.Bold);
    }

    /**
     * Whether this is a quote's source line, the only paragraph aligned to the end. (Changed
     * 2026-12-26, u4-service-builder code-generation, passage layout feedback 34.)
     */
    boolean sourceLine() {
      return first.filter(style -> style instanceof Style.AlignEnd).isPresent();
    }

    /** This paragraph with a numbered item's number before its first part. */
    Para numbered(String number, Style numberStyle) {
      return new Para(
          text,
          styles,
          number,
          Optional.of(numberStyle),
          later,
          start,
          endIndent,
          keepWithPrevious);
    }

    /** This paragraph kept on the same slide as the one before it. */
    Para keptWithPrevious() {
      return new Para(text, styles, prefix, first, later, start, endIndent, true);
    }
  }

  /**
   * A part of a paragraph and its measured lines; {@code starts} holds each line's start in the
   * paragraph's text.
   */
  private record Part(Para para, List<TextMeasurer.Line> lines, List<Integer> starts) {
    int from() {
      return starts.getFirst();
    }

    int end(int line) {
      return starts.get(line) + lines.get(line).text().length();
    }
  }

  /** What every paragraph is measured against. */
  private record Box(Font regular, Font bold, double size, double width, int perSlide) {
    Font font(Para para) {
      return para.bold() ? bold : regular;
    }
  }

  /**
   * The row's slides.
   *
   * @param kind {@link LayoutKind#TEXT_BLOCKS} or {@link LayoutKind#QUOTE}
   * @param title the row's title as typed, on every slide
   * @param titleSmallScale the slide type's titleSmallScale, used for a title on 2 lines (Q13)
   * @param source a quote's source; not used for {@code text-blocks}
   * @throws LayoutException with the plain reason when the slide cannot be measured
   */
  public PlannedRow layout(
      RowId row,
      LayoutKind kind,
      String tag,
      String title,
      OptionalDouble titleSmallScale,
      String markdown,
      Optional<String> source,
      TemplateInfo template)
      throws LayoutException {
    if (kind != LayoutKind.TEXT_BLOCKS && kind != LayoutKind.QUOTE) {
      throw new IllegalArgumentException("not a text-block kind: " + kind);
    }
    Optional<String> sourceLine =
        kind == LayoutKind.QUOTE ? source.filter(s -> !s.isBlank()) : Optional.empty();
    return slides(row, tag, title, titleSmallScale, List.of(markdown), sourceLine, template);
  }

  /**
   * The slides of a text-blocks row with items: each item starts its own slide and never shares one
   * with another item. An item too tall for one slide is split as in {@link #layout}. Every slide
   * carries the row's title, and every top-level numbered item hangs at the row's widest number. An
   * item with no visible text ({@link #hasVisibleText}) makes no slide; a row with no text at all
   * makes one slide with its title. Added 2026-12-25, u4-service-builder code-generation, Step 20
   * feedback 5. Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   *
   * @param items each item's Markdown, its number already written when the type numbers its items
   * @throws LayoutException with the plain reason when the slide cannot be measured
   */
  public PlannedRow layoutItems(
      RowId row,
      String tag,
      String title,
      OptionalDouble titleSmallScale,
      List<String> items,
      TemplateInfo template)
      throws LayoutException {
    List<String> shown = items.stream().filter(TextBlockLayout::hasVisibleText).toList();
    return slides(row, tag, title, titleSmallScale, shown, Optional.empty(), template);
  }

  /**
   * Whether the layout writes anything to see for this Markdown. It reads the blocks as they are
   * written and takes as nothing every Unicode space (no-break spaces too), invisible format
   * characters such as a zero-width space, and emphasis marks left with no words. So {@code ---},
   * {@code > }, {@code #}, {@code **}, {@code ****} and a link with no words have no visible text.
   * This is the one rule for whether an item has text: such an item makes no slide, takes no number
   * and is not counted. Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  public static boolean hasVisibleText(String markdown) {
    for (Node node = parse(lineEnds(markdown)).getFirstChild();
        node != null;
        node = node.getNext()) {
      if (shows(node)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Whether the layout writes anything to see for what is inside one part of a line, such as a link
   * or a bold or italic part, by the same rule as {@link #hasVisibleText}. The editor's text
   * warning uses it, so the two agree. Added 2026-12-26, u4-service-builder code-generation, Step
   * 20 feedback 30.
   */
  public static boolean hasVisibleContent(Node part) {
    Builder content = new Builder(false);
    inlines(part, content);
    return isVisible(content.finish());
  }

  /**
   * The first line with visible text ({@link #hasVisibleText}) in a block of Markdown, as a slide
   * writes it but without its marks: no emphasis, heading, quote, list or link marks, and no rule.
   * Empty when nothing shows. Added 2026-12-26, u4-service-builder code-generation, Step 20
   * feedback 15-20.
   */
  public static String firstVisibleLine(String markdown) {
    return firstLine(parse(lineEnds(markdown))).orElse("");
  }

  /** {@link #firstVisibleLine} among the node's blocks, going into lists. */
  private static Optional<String> firstLine(Node parent) {
    for (Node node = parent.getFirstChild(); node != null; node = node.getNext()) {
      Optional<String> line;
      if (node instanceof ListBlock || node instanceof ListItem) {
        line = firstLine(node);
      } else if (node instanceof ThematicBreak) {
        line = Optional.empty();
      } else {
        Builder plain = new Builder(false);
        plainText(node, plain);
        line =
            plain
                .finish()
                .replace(LINE_BREAK, '\n')
                .lines()
                .filter(TextBlockLayout::isVisible)
                .map(String::strip)
                .findFirst();
      }
      if (line.isPresent()) {
        return line;
      }
    }
    return Optional.empty();
  }

  /** {@link #hasVisibleText} for one block, mirroring what {@link #block} writes for it. */
  private static boolean shows(Node node) {
    if (node instanceof ThematicBreak) {
      return false;
    }
    if (node instanceof Paragraph paragraph) {
      return isVisible(styled(paragraph).finish());
    }
    if (node instanceof ListBlock list) {
      for (ListItem item : items(list)) {
        for (Node child = item.getFirstChild(); child != null; child = child.getNext()) {
          if (shows(child)) {
            return true;
          }
        }
      }
      return false;
    }
    Builder plain = new Builder(false);
    plainText(node, plain);
    return isVisible(plain.finish());
  }

  private static boolean isVisible(String text) {
    return text.codePoints()
        .anyMatch(
            c ->
                !Character.isWhitespace(c)
                    && !Character.isSpaceChar(c)
                    && Character.getType(c) != Character.FORMAT
                    && c != '*'
                    && c != '_');
  }

  /**
   * The row's slides from its blocks of Markdown, each block starting a new slide; a quote's source
   * line ends the last one. Changed 2026-12-25, u4-service-builder code-generation, Step 20
   * feedback 5.
   */
  private PlannedRow slides(
      RowId row,
      String tag,
      String title,
      OptionalDouble titleSmallScale,
      List<String> blocks,
      Optional<String> source,
      TemplateInfo template)
      throws LayoutException {
    TemplateSlide slide =
        template
            .slideWithTag(tag)
            .orElseThrow(() -> cannotMeasure(Reason.TAG_MISSING, "tag=" + tag));
    Placeholder text =
        slide
            .placeholder(TEXT)
            .orElseThrow(() -> cannotMeasure(Reason.TEXT_PLACEHOLDER_MISSING, ""));
    BoxSize size =
        text.box().orElseThrow(() -> cannotMeasure(Reason.BOX_SIZE_MISSING, "placeholder=" + TEXT));
    double gap = layoutValue(settings.paragraphGap(), "paragraphGap");
    double safetyMargin = layoutValue(settings.safetyMargin(), "safetyMargin");
    double sideInset = layoutValue(settings.sideInset(), "sideInset");
    String key = fontKey(text);
    Font regular = font(key);

    double widest = widestNumber(blocks, regular, size.fontSizePt());
    List<List<Para>> parsed = new ArrayList<>();
    for (String block : blocks) {
      parsed.add(paragraphs(block, widest, regular, size.fontSizePt()));
    }
    if (source.isPresent()) {
      double indentEnd = layoutValue(settings.referenceRightIndent(), "referenceRightIndent");
      Builder line = new Builder(false);
      line.append(SOURCE_DASH + source.get().strip());
      Optional<Style> end = Optional.of(new Style.AlignEnd(indentEnd));
      parsed.getLast().add(new Para(line.finish(), List.of(), "", end, end, 0, indentEnd, true));
    }
    boolean anyBold = parsed.stream().flatMap(List::stream).anyMatch(Para::bold);
    Font bold = anyBold ? font(key.endsWith(" Bold") ? key : key + " Bold") : regular;

    double lineHeight = Math.max(regular.lineHeight(), bold.lineHeight());
    double line = lineHeight * size.fontSizePt() * text.lineSpacingPercent() / 100;
    double capacity = size.heightPt() - safetyMargin;
    double width = size.widthPt() - 2 * sideInset;
    if (capacity < line || width <= 0) {
      throw cannotMeasure(
          Reason.BOX_TOO_SMALL, "heightPt=" + size.heightPt() + " widthPt=" + size.widthPt());
    }
    int perSlide = (int) Math.floor((capacity + EPSILON) / line);
    Box box = new Box(regular, bold, size.fontSizePt(), width, perSlide);
    Paginator paginator = new Paginator(line, gap, capacity);

    List<Page> pages = new ArrayList<>();
    for (List<Para> paras : parsed) {
      List<Paginator.Block> units = new ArrayList<>();
      for (Para para : paras) {
        for (Part part : parts(para, box)) {
          boolean kept = para.keepWithPrevious() && part.from() == 0;
          units.add(new Paginator.Block(plain(part.lines()), kept, part, part.from() > 0));
        }
      }
      if (!units.isEmpty()) {
        pages.addAll(paginator.paginate(units));
      }
    }
    if (pages.isEmpty()) {
      pages.add(new Page(List.of()));
    }
    Titles.Title fitted = new Titles(measurer, settings, fonts).fit(title, titleSmallScale, slide);
    Map<Part, Integer> used = new IdentityHashMap<>();
    List<PlannedSlide> slides = new ArrayList<>();
    for (Page page : pages) {
      slides.add(slide(tag, fitted, page, used, paginator, gap));
    }
    return new PlannedRow(row, slides);
  }

  // Parsing the CommonMark into paragraphs.

  /**
   * One block's paragraphs. A numbered list that is not inside another block hangs its text at
   * {@code widest}, or at its own widest number when that is wider. Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 5.
   */
  private List<Para> paragraphs(String markdown, double widest, Font regular, double size) {
    String md = lineEnds(markdown);
    List<Para> paras = new ArrayList<>();
    for (Node node = parse(md).getFirstChild(); node != null; node = node.getNext()) {
      if (node instanceof OrderedList list) {
        list(list, md, 0, 0, widest, regular, size, paras);
      } else {
        block(node, md, 0, 0, regular, size, paras);
      }
    }
    return paras;
  }

  /**
   * The widest "n." of the numbered lists the blocks start with, so that items on different slides
   * hang alike; 0 for one block, whose list measures its own. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 5.
   */
  private double widestNumber(List<String> blocks, Font regular, double size) {
    double widest = 0;
    if (blocks.size() > 1) {
      for (String block : blocks) {
        String md = lineEnds(block);
        if (parse(md).getFirstChild() instanceof OrderedList list) {
          widest = Math.max(widest, widest(numbers(items(list), md), regular, size));
        }
      }
    }
    return widest;
  }

  private static String lineEnds(String markdown) {
    return markdown.replace("\r\n", "\n").replace('\r', '\n');
  }

  private static Node parse(String md) {
    return Parser.builder().includeSourceSpans(IncludeSourceSpans.BLOCKS).build().parse(md);
  }

  private static List<ListItem> items(ListBlock list) {
    List<ListItem> items = new ArrayList<>();
    for (Node node = list.getFirstChild(); node != null; node = node.getNext()) {
      items.add((ListItem) node);
    }
    return items;
  }

  private double widest(List<String> markers, Font regular, double size) {
    double widest = 0;
    for (String marker : markers) {
      widest = Math.max(widest, measurer.width(regular.family(), marker, size));
    }
    return widest;
  }

  /**
   * One block at the start {@code start}; a list here is at nesting {@code level}. A paragraph
   * inside a list item keeps the item's indent.
   */
  private void block(
      Node node, String md, int level, double start, Font regular, double size, List<Para> paras) {
    Optional<Style> indent =
        start > 0 ? Optional.of(new Style.HangingIndent(start, start)) : Optional.empty();
    if (node instanceof Paragraph paragraph) {
      add(paras, styled(paragraph), "", indent, indent, start);
    } else if (node instanceof ListBlock list) {
      list(list, md, level, start, 0, regular, size, paras);
    } else if (!(node instanceof ThematicBreak)) {
      // Anything else is written as its plain text (BR5.4, Q8 B).
      Builder plain = new Builder(false);
      plainText(node, plain);
      add(paras, plain, "", indent, indent, start);
    }
  }

  /**
   * The items of one list, numbered by BR5.2 or bulleted by BR5.3, the text hung at the widest
   * marker or at {@code least} when that is wider. Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 5. A numbered item's number goes before whatever it starts
   * with (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
   */
  private void list(
      ListBlock list,
      String md,
      int level,
      double start,
      double least,
      Font regular,
      double size,
      List<Para> paras) {
    List<ListItem> items = items(list);
    boolean numbered = list instanceof OrderedList;
    List<String> markers = numbered ? numbers(items, md) : bullets(items.size(), level);
    double widest = Math.max(least, widest(markers, regular, size));
    double space = measurer.width(regular.family(), " ", size);
    double itemStart = start + (widest + space) * regular.widthScale();
    Style first =
        numbered
            ? new Style.HangingIndent(itemStart, start)
            : new Style.BulletList(level, itemStart, start);
    Optional<Style> later = Optional.of(new Style.HangingIndent(itemStart, itemStart));
    for (int i = 0; i < items.size(); i++) {
      String prefix = numbered ? markers.get(i) + "\t" : "\t".repeat(level);
      Node child = items.get(i).getFirstChild();
      int from = paras.size();
      if (child instanceof Paragraph paragraph) {
        add(paras, styled(paragraph), prefix, Optional.of(first), later, itemStart);
        child = child.getNext();
      }
      for (; child != null; child = child.getNext()) {
        boolean unnumbered = numbered && paras.size() == from;
        block(child, md, level + 1, itemStart, regular, size, paras);
        if (unnumbered && paras.size() > from) {
          number(child, markers.get(i), first, later, itemStart, from, paras);
        }
      }
    }
  }

  /**
   * Gives a numbered item its number when its first block wrote none: {@code child} wrote the
   * paragraphs from {@code from} on. A list has its own numbers or bullets, so the number goes on a
   * line of its own before it, kept with its first paragraph; anything else (a quote, a heading,
   * code, HTML, or text after a block that shows nothing) starts with the number on the same line.
   * Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  private static void number(
      Node child,
      String marker,
      Style first,
      Optional<Style> later,
      double itemStart,
      int from,
      List<Para> paras) {
    if (child instanceof ListBlock) {
      paras.set(from, paras.get(from).keptWithPrevious());
      paras.add(
          from, new Para(marker, List.of(), "", Optional.of(first), later, itemStart, 0, false));
    } else {
      paras.set(from, paras.get(from).numbered(marker + "\t", first));
    }
  }

  /** Each item's number as written, or counting up when all are the same (BR5.2), with ".". */
  private static List<String> numbers(List<ListItem> items, String md) {
    List<Integer> written = new ArrayList<>();
    for (ListItem item : items) {
      int at = item.getSourceSpans().getFirst().getInputIndex();
      while (at < md.length() && md.charAt(at) == ' ') {
        at++;
      }
      int end = at;
      while (end < md.length() && Character.isDigit(md.charAt(end))) {
        end++;
      }
      written.add(end > at ? Integer.parseInt(md.substring(at, end)) : 1);
    }
    boolean allEqual = written.stream().distinct().count() == 1;
    List<String> numbers = new ArrayList<>();
    for (int i = 0; i < written.size(); i++) {
      numbers.add((allEqual ? written.getFirst() + i : written.get(i)) + ".");
    }
    return numbers;
  }

  private static List<String> bullets(int count, int level) {
    List<String> glyphs = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      glyphs.add(BULLET_GLYPHS[level % BULLET_GLYPHS.length]);
    }
    return glyphs;
  }

  private static void add(
      List<Para> paras,
      Builder builder,
      String prefix,
      Optional<Style> first,
      Optional<Style> later,
      double start) {
    String text = builder.finish();
    if (!text.isEmpty()) {
      paras.add(new Para(text, builder.styles(), prefix, first, later, start, 0, false));
    }
  }

  private static Builder styled(Paragraph paragraph) {
    Builder builder = new Builder(true);
    inlines(paragraph, builder);
    return builder;
  }

  /** The node's children as text, with bold, italic and links when the builder keeps styles. */
  private static void inlines(Node parent, Builder out) {
    for (Node node = parent.getFirstChild(); node != null; node = node.getNext()) {
      if (node instanceof Text text) {
        out.append(text.getLiteral());
      } else if (node instanceof Code code) {
        out.append(code.getLiteral());
      } else if (node instanceof HtmlInline html) {
        out.append(html.getLiteral());
      } else if (node instanceof SoftLineBreak || node instanceof HardLineBreak) {
        // Every single Enter is a new line on the slide (Q9).
        out.lineBreak();
      } else if (node instanceof StrongEmphasis) {
        int from = out.mark();
        inlines(node, out);
        out.style(from, new Style.Bold());
      } else if (node instanceof Emphasis) {
        int from = out.mark();
        inlines(node, out);
        out.style(from, new Style.Italic());
      } else if (node instanceof Link link) {
        int from = out.mark();
        inlines(node, out);
        out.style(from, new Style.Link(link.getDestination()));
      } else {
        if (node instanceof Block) {
          out.space();
        }
        plainText(node, out);
      }
    }
  }

  /** A block's text: a code or HTML block's lines kept as line breaks, else its children's. */
  private static void plainText(Node node, Builder out) {
    if (node instanceof FencedCodeBlock code) {
      out.literal(code.getLiteral());
    } else if (node instanceof IndentedCodeBlock code) {
      out.literal(code.getLiteral());
    } else if (node instanceof HtmlBlock html) {
      out.literal(html.getLiteral());
    } else {
      inlines(node, out);
    }
  }

  // Measuring and splitting (Q7 B).

  /**
   * The paragraph as one part when it fits on an empty slide; otherwise split at sentences, and a
   * sentence too tall at a word, into the fewest parts that fit, the most even of them.
   */
  private List<Part> parts(Para para, Box box) {
    Part whole = measure(para, 0, para.text().length(), box);
    if (whole.lines().size() <= box.perSlide()) {
      return List.of(whole);
    }
    List<int[]> pieces = pieces(para, box);
    int count = pieces.size();
    // For the first j pieces: the fewest parts, then the smallest sum of squared line counts.
    int[] parts = new int[count + 1];
    long[] cost = new long[count + 1];
    int[] cut = new int[count + 1];
    for (int j = 1; j <= count; j++) {
      parts[j] = Integer.MAX_VALUE;
      for (int i = 0; i < j; i++) {
        int lines = measure(para, pieces.get(i)[0], pieces.get(j - 1)[1], box).lines().size();
        if (lines > box.perSlide() || parts[i] == Integer.MAX_VALUE) {
          continue;
        }
        long sum = cost[i] + (long) lines * lines;
        if (parts[i] + 1 < parts[j] || (parts[i] + 1 == parts[j] && sum < cost[j])) {
          parts[j] = parts[i] + 1;
          cost[j] = sum;
          cut[j] = i;
        }
      }
    }
    List<Part> result = new ArrayList<>();
    for (int j = count; j > 0; j = cut[j]) {
      result.addFirst(measure(para, pieces.get(cut[j])[0], pieces.get(j - 1)[1], box));
    }
    return result;
  }

  /** The paragraph's sentences, each taller than a slide cut at a word into slide-high pieces. */
  private List<int[]> pieces(Para para, Box box) {
    String text = para.text();
    BreakIterator sentences = BreakIterator.getSentenceInstance(Locale.ENGLISH);
    sentences.setText(text);
    List<int[]> pieces = new ArrayList<>();
    for (int from = sentences.first(), to = sentences.next();
        to != BreakIterator.DONE;
        from = to, to = sentences.next()) {
      int end = to;
      while (end > from && (text.charAt(end - 1) == ' ' || text.charAt(end - 1) == LINE_BREAK)) {
        end--;
      }
      if (end == from) {
        continue;
      }
      Part sentence = measure(para, from, end, box);
      int lines = sentence.lines().size();
      for (int first = 0; first < lines; first += box.perSlide()) {
        int last = Math.min(lines, first + box.perSlide()) - 1;
        pieces.add(new int[] {sentence.starts().get(first), sentence.end(last)});
      }
    }
    return pieces;
  }

  /** The text from {@code from} to {@code to} wrapped at the paragraph's width. */
  private Part measure(Para para, int from, int to, Box box) {
    Font font = box.font(para);
    double width = (box.width() - para.start() - para.endIndent()) / font.widthScale();
    List<TextMeasurer.Line> lines = new ArrayList<>();
    List<Integer> starts = new ArrayList<>();
    int at = from;
    for (String segment : para.text().substring(from, to).split(String.valueOf(LINE_BREAK))) {
      for (TextMeasurer.Line line : measurer.wrapLines(font.family(), segment, box.size(), width)) {
        lines.add(line);
        starts.add(at);
        // The text has single spaces, so the next line starts after this one and its separator.
        at += line.text().length() + (line.endsMidWord() ? 0 : 1);
      }
    }
    return new Part(para, lines, starts);
  }

  private static List<String> plain(List<TextMeasurer.Line> lines) {
    return lines.stream().map(TextMeasurer.Line::text).toList();
  }

  // Writing the slides.

  private static PlannedSlide slide(
      String tag,
      Titles.Title title,
      Page page,
      Map<Part, Integer> used,
      Paginator paginator,
      double gap) {
    StringBuilder text = new StringBuilder();
    List<StyledRange> styles = new ArrayList<>();
    for (Paginator.Block block : page.blocks()) {
      if (!text.isEmpty()) {
        text.append('\n');
      }
      Part part = (Part) block.source();
      Para para = part.para();
      int firstLine = used.getOrDefault(part, 0);
      int lastLine = firstLine + block.lines().size() - 1;
      used.put(part, lastLine + 1);
      int from = part.starts().get(firstLine);
      int to = part.end(lastLine);
      boolean opens = from == 0;
      // An empty paragraph before the source line in place of the paragraph gap, when the slide has
      // room for it; never before a source line that starts its slide. (Changed 2026-12-26,
      // u4-service-builder code-generation, passage layout feedback 34.)
      boolean blankLine =
          para.sourceLine() && opens && !text.isEmpty() && paginator.blankLineFits(page);
      if (blankLine) {
        text.append('\n');
      }
      int start = text.length();
      String prefix = opens ? para.prefix() : "";
      text.append(prefix).append(para.text(), from, to);
      int end = text.length();
      int shift = start + prefix.length() - from;
      for (StyledRange range : para.styles()) {
        int a = Math.max(range.start(), from);
        int b = Math.min(range.end(), to);
        if (a < b) {
          styles.add(new StyledRange(TEXT, a + shift, b + shift, range.style()));
        }
      }
      if (start > 0 && !blankLine) {
        // The gap the paginator counted before this paragraph, written so the slide matches.
        styles.add(new StyledRange(TEXT, start, end, new Style.SpaceAbove(gap)));
      }
      (opens ? para.first() : para.later())
          .ifPresent(style -> styles.add(new StyledRange(TEXT, start, end, style)));
    }
    return new PlannedSlide(
        tag,
        OptionalInt.empty(),
        Map.of(TITLE, title.text(), TEXT, text.toString()),
        styles,
        "",
        title.size(),
        0);
  }

  // Fonts and settings.

  private Font font(String key) throws LayoutException {
    String measurement =
        fonts
            .measurementFont(key)
            .orElseThrow(() -> cannotMeasure(Reason.FONT_FAMILY_UNKNOWN, "family=" + key));
    if (!measurer.supports(measurement)) {
      throw cannotMeasure(
          Reason.MEASUREMENT_FONT_MISSING, "family=" + key + " measurementFont=" + measurement);
    }
    FontMetrics metrics = fonts.metrics(key);
    return new Font(
        measurement,
        fontValue(metrics.lineHeight(), key, "lineHeight"),
        fontValue(metrics.widthScale(), key, "widthScale"));
  }

  private static String fontKey(Placeholder placeholder) throws LayoutException {
    Optional<String> family = placeholder.fontFamily();
    if (family.isEmpty()) {
      throw cannotMeasure(Reason.FONT_FAMILY_MISSING, "placeholder=" + TEXT);
    }
    return placeholder.bold() ? family.get() + " Bold" : family.get();
  }

  private static double fontValue(Optional<Double> value, String key, String name)
      throws LayoutException {
    return value.orElseThrow(
        () -> cannotMeasure(Reason.FONT_FAMILY_UNKNOWN, "family=" + key + " missing=" + name));
  }

  private static double layoutValue(Optional<Double> value, String name) throws LayoutException {
    return value.orElseThrow(() -> cannotMeasure(Reason.BOX_SIZE_MISSING, "missing=" + name));
  }

  private static LayoutException cannotMeasure(Reason reason, String detail) {
    return new LayoutException(reason, detail);
  }

  /**
   * Builds one paragraph's text with single spaces, line breaks between segments and no white space
   * at either end, and the style ranges on it.
   */
  private static final class Builder {
    private final boolean styled;
    private final StringBuilder text = new StringBuilder();
    private final List<StyledRange> styles = new ArrayList<>();

    Builder(boolean styled) {
      this.styled = styled;
    }

    void append(String literal) {
      for (int i = 0; i < literal.length(); i++) {
        char c = literal.charAt(i);
        if (c == ' ' || c == '\t' || c == '\n' || c == '\f' || c == LINE_BREAK) {
          space();
        } else {
          text.append(c);
        }
      }
    }

    /** A code block's or HTML block's text, its lines kept as line breaks. */
    void literal(String literal) {
      String[] lines = literal.split("\n");
      for (int i = 0; i < lines.length; i++) {
        if (i > 0) {
          lineBreak();
        }
        append(lines[i]);
      }
    }

    void space() {
      if (!text.isEmpty() && !endsWithSpaceOrBreak()) {
        text.append(' ');
      }
    }

    void lineBreak() {
      trimEnd();
      if (!text.isEmpty()) {
        text.append(LINE_BREAK);
      }
    }

    int mark() {
      return text.length();
    }

    void style(int from, Style style) {
      int to = text.length();
      while (to > from && text.charAt(to - 1) == ' ') {
        to--;
      }
      if (styled && to > from) {
        styles.add(new StyledRange(TEXT, from, to, style));
      }
    }

    String finish() {
      trimEnd();
      return text.toString();
    }

    List<StyledRange> styles() {
      int length = text.length();
      List<StyledRange> clipped = new ArrayList<>();
      for (StyledRange range : styles) {
        int end = Math.min(range.end(), length);
        if (range.start() < end) {
          clipped.add(new StyledRange(TEXT, range.start(), end, range.style()));
        }
      }
      return List.copyOf(clipped);
    }

    private boolean endsWithSpaceOrBreak() {
      char last = text.charAt(text.length() - 1);
      return last == ' ' || last == LINE_BREAK;
    }

    private void trimEnd() {
      while (!text.isEmpty() && endsWithSpaceOrBreak()) {
        text.setLength(text.length() - 1);
      }
    }
  }
}
