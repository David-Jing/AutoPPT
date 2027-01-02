package autoppt.core.layout;

import autoppt.core.config.FontMap;
import autoppt.core.config.FontMetrics;
import autoppt.core.config.LayoutSettings;
import autoppt.core.layout.LayoutException.Reason;
import autoppt.core.layout.Paginator.Block;
import autoppt.core.layout.Paginator.Page;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBackground;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.Placeholder;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.RowId;
import autoppt.core.model.Style;
import autoppt.core.model.StyledRange;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * The hymn layout.
 *
 * <ol>
 *   <li>The blocks are taken in file order, as written: a chorus written twice is shown twice,
 *       nothing is collapsed or merged, and no credits are added.
 *   <li>A lyric line too wide for the {Text} box is split after the last comma, semicolon,
 *       exclamation mark or full stop between hymnSplitFrom and hymnSplitTo of its length, else at
 *       the space nearest the middle, until every part fits; a word too wide is broken at a
 *       character boundary. A line that fits stays whole.
 *   <li>The title is fitted with the hymn's widest counter after it, " (5/5)" for 5 slides and none
 *       for one ({@link Titles}), so every slide gets the same title. When it takes 2 lines at the
 *       small size, the top of {Text} moves down one title line at the small size on every slide,
 *       its bottom staying put.
 *   <li>The blocks are paginated against that box, separated by blockGap; a block taller than an
 *       empty slide is first split into the fewest parts that fit, whose line counts differ by at
 *       most one. The page count decides the counter, so when it grows the title is fitted and the
 *       blocks are paginated again.
 *   <li>Each slide is titled "TITLE (n/N)", or the bare title for a one-slide hymn; the counter
 *       follows a "…" when the title is cut.
 *   <li>All the hymn's slides share one background, picked at random from those this layout has not
 *       used yet, and from the whole pool again once all are used. A layout is made for each run,
 *       so each run picks again.
 * </ol>
 */
public final class HymnLayout {

  /** The placeholder the lyrics go into. */
  public static final String TEXT = "{Text}";

  /** The placeholder the title goes into. */
  public static final String TITLE = "{Title}";

  private static final String PUNCTUATION = ",;!.";

  private final TextMeasurer measurer;
  private final LayoutSettings settings;
  private final FontMap fonts;
  private final RandomGenerator random;

  /** The background indexes already used in this run. */
  private final Set<Integer> used = new HashSet<>();

  /**
   * A layout for one run.
   *
   * @param random where the background picks come from; the app gives each run a new unseeded one
   */
  public HymnLayout(
      TextMeasurer measurer, LayoutSettings settings, FontMap fonts, RandomGenerator random) {
    this.measurer = measurer;
    this.settings = settings;
    this.fonts = fonts;
    this.random = random;
  }

  /**
   * The hymn's slides.
   *
   * @param tag the hymn slide type's tag, "autoppt:hymn-background"
   * @param titleSmallScale the hymn slide type's titleSmallScale, used for a title too wide for one
   *     line
   * @throws LayoutException with the plain reason when the slide cannot be measured or the template
   *     has no hymn background
   */
  public PlannedRow layout(
      RowId row, String tag, OptionalDouble titleSmallScale, Hymn hymn, TemplateInfo template)
      throws LayoutException {
    TemplateSlide slide =
        template
            .slideWithTag(tag)
            .orElseThrow(() -> cannotMeasure(Reason.TAG_MISSING, "tag=" + tag));
    if (template.hymnBackgrounds().isEmpty()) {
      throw cannotMeasure(Reason.HYMN_BACKGROUND_MISSING, "tag=" + tag);
    }
    Placeholder text =
        slide
            .placeholder(TEXT)
            .orElseThrow(() -> cannotMeasure(Reason.TEXT_PLACEHOLDER_MISSING, ""));
    BoxSize size =
        text.box().orElseThrow(() -> cannotMeasure(Reason.BOX_SIZE_MISSING, "placeholder=" + TEXT));
    String key = fontKey(text);
    String family = measurementFamily(key);
    FontMetrics metrics = fonts.metrics(key);
    double lineHeight = fontValue(metrics.lineHeight(), key, "lineHeight");
    double widthScale = fontValue(metrics.widthScale(), key, "widthScale");
    double blockGap = layoutValue(settings.blockGap(), "blockGap");
    double safetyMargin = layoutValue(settings.safetyMargin(), "safetyMargin");
    double sideInset = layoutValue(settings.sideInset(), "sideInset");
    double splitFrom = layoutValue(settings.hymnSplitFrom(), "hymnSplitFrom");
    double splitTo = layoutValue(settings.hymnSplitTo(), "hymnSplitTo");

    double line = lineHeight * size.fontSizePt() * text.lineSpacingPercent() / 100;
    double width = (size.widthPt() - 2 * sideInset) / widthScale;
    if (width <= 0) {
      throw cannotMeasure(Reason.BOX_TOO_SMALL, "widthPt=" + size.widthPt());
    }
    List<List<String>> blocks = new ArrayList<>();
    for (HymnBlock block : ordered(hymn)) {
      List<String> lines = new ArrayList<>();
      for (String lyric : block.lines()) {
        lines.addAll(split(family, lyric.strip(), size.fontSizePt(), width, splitFrom, splitTo));
      }
      blocks.add(lines);
    }

    // The counter depends on the page count, and a title on 2 lines leaves less room for the text,
    // so start with no counter and measure again while the pages outnumber the counter used.
    Titles titles = new Titles(measurer, settings, fonts);
    Titles.Title title;
    double shift;
    List<Page> pages;
    int counted;
    int needed = 1;
    do {
      counted = needed;
      String widest = counted == 1 ? "" : SlideText.hymnCounter(counted, counted);
      title = titles.fit(hymn.title(), widest, titleSmallScale, slide);
      shift = title.twoLines() ? titleLine(slide, title.size().orElseThrow()) : 0;
      double capacity = size.heightPt() - safetyMargin - shift;
      if (capacity < line) {
        throw cannotMeasure(
            Reason.BOX_TOO_SMALL,
            "heightPt=" + size.heightPt() + " widthPt=" + size.widthPt() + " shiftPt=" + shift);
      }
      int perSlide = (int) Math.floor((capacity + 1e-6) / line);
      List<Block> units = new ArrayList<>();
      for (List<String> lines : blocks) {
        units.addAll(evenParts(lines, perSlide));
      }
      pages = new Paginator(line, blockGap, capacity).paginate(units);
      needed = pages.size();
    } while (needed > counted);

    int background = pick(template.hymnBackgrounds());
    List<PlannedSlide> slides = new ArrayList<>();
    for (int n = 1; n <= pages.size(); n++) {
      String counter = pages.size() == 1 ? "" : SlideText.hymnCounter(n, pages.size());
      slides.add(slide(tag, title, counter, pages.get(n - 1), background, shift, blockGap));
    }
    return new PlannedRow(row, slides);
  }

  /** The blocks in file order, which is the sung order; a block with no lines is left out. */
  private static List<HymnBlock> ordered(Hymn hymn) {
    return hymn.blocks().stream().filter(b -> !b.lines().isEmpty()).toList();
  }

  /** The lyric line, split until every part fits on one line of the box. */
  private List<String> split(
      String family, String lyric, double size, double width, double from, double to) {
    if (lyric.isEmpty() || measurer.wrapLines(family, lyric, size, width).size() <= 1) {
      return List.of(lyric);
    }
    int at = punctuation(lyric, from, to);
    if (at < 0) {
      at = spaceNearestTheMiddle(lyric);
    }
    if (at < 0) {
      // One word too wide: broken at a character boundary.
      return measurer.wrap(family, lyric, size, width);
    }
    List<String> parts = new ArrayList<>();
    parts.addAll(split(family, lyric.substring(0, at).strip(), size, width, from, to));
    parts.addAll(split(family, lyric.substring(at).strip(), size, width, from, to));
    return parts;
  }

  /** The split point after the last punctuation mark between the fractions, or -1. */
  private static int punctuation(String lyric, double from, double to) {
    for (int i = lyric.length() - 1; i >= 0; i--) {
      double position = (i + 1) / (double) lyric.length();
      if (PUNCTUATION.indexOf(lyric.charAt(i)) >= 0 && position >= from && position <= to) {
        return i + 1;
      }
    }
    return -1;
  }

  /** The index of the space nearest the middle of the line, or -1 when it has none. */
  private static int spaceNearestTheMiddle(String lyric) {
    double middle = lyric.length() / 2.0;
    int best = -1;
    for (int i = 0; i < lyric.length(); i++) {
      if (lyric.charAt(i) == ' ' && (best < 0 || Math.abs(i - middle) < Math.abs(best - middle))) {
        best = i;
      }
    }
    return best;
  }

  /**
   * The block's lines as one unit, or, when taller than an empty slide, as the fewest parts that
   * fit, their line counts differing by at most one. Later parts are continuations.
   */
  private static List<Block> evenParts(List<String> lines, int perSlide) {
    int parts = (lines.size() + perSlide - 1) / perSlide;
    List<Block> blocks = new ArrayList<>();
    int start = 0;
    for (int p = 0; p < parts; p++) {
      int count = lines.size() / parts + (p < lines.size() % parts ? 1 : 0);
      blocks.add(new Block(lines.subList(start, start + count), false, null, p > 0));
      start += count;
    }
    return blocks;
  }

  /** One background index for the hymn: unused in this run, or from the whole pool again. */
  private int pick(List<HymnBackground> pool) {
    List<Integer> unused = new ArrayList<>();
    for (HymnBackground background : pool) {
      if (!used.contains(background.index())) {
        unused.add(background.index());
      }
    }
    if (unused.isEmpty()) {
      used.clear();
      pool.forEach(background -> unused.add(background.index()));
    }
    int index = unused.get(random.nextInt(unused.size()));
    used.add(index);
    return index;
  }

  /** One title line at {@code size}, by the title font's lineHeight and line spacing. */
  private double titleLine(TemplateSlide slide, double size) throws LayoutException {
    Placeholder title =
        slide
            .placeholder(TITLE)
            .orElseThrow(() -> cannotMeasure(Reason.TITLE_PLACEHOLDER_MISSING, ""));
    String key = fontKey(title);
    double lineHeight = fontValue(fonts.metrics(key).lineHeight(), key, "lineHeight");
    return lineHeight * size * title.lineSpacingPercent() / 100;
  }

  private static PlannedSlide slide(
      String tag,
      Titles.Title title,
      String counter,
      Page page,
      int background,
      double shift,
      double blockGap) {
    StringBuilder text = new StringBuilder();
    List<StyledRange> styles = new ArrayList<>();
    for (Block block : page.blocks()) {
      if (!text.isEmpty()) {
        text.append('\n');
      }
      int start = text.length();
      text.append(String.join("\n", block.lines()));
      if (start > 0) {
        // The gap the paginator counted, above the block's first line.
        int firstLineEnd = start + block.lines().getFirst().length();
        styles.add(new StyledRange(TEXT, start, firstLineEnd, new Style.SpaceAbove(blockGap)));
      }
    }
    return new PlannedSlide(
        tag,
        OptionalInt.of(background),
        Map.of(TITLE, title.text() + counter, TEXT, text.toString()),
        styles,
        "",
        title.size(),
        shift);
  }

  private static String fontKey(Placeholder placeholder) throws LayoutException {
    Optional<String> family = placeholder.fontFamily();
    if (family.isEmpty()) {
      throw cannotMeasure(Reason.FONT_FAMILY_MISSING, "placeholder=" + placeholder.name());
    }
    return placeholder.bold() ? family.get() + " Bold" : family.get();
  }

  private String measurementFamily(String key) throws LayoutException {
    String measurement =
        fonts
            .measurementFont(key)
            .orElseThrow(() -> cannotMeasure(Reason.FONT_FAMILY_UNKNOWN, "family=" + key));
    if (!measurer.supports(measurement)) {
      throw cannotMeasure(
          Reason.MEASUREMENT_FONT_MISSING, "family=" + key + " measurementFont=" + measurement);
    }
    return measurement;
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
}
