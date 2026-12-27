package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.config.FontMap;
import autoppt.core.config.FontMetrics;
import autoppt.core.config.LayoutKind;
import autoppt.core.config.LayoutSettings;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Placeholder;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.RowId;
import autoppt.core.model.Style;
import autoppt.core.model.StyledRange;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import org.commonmark.node.Emphasis;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.parser.Parser;
import org.junit.jupiter.api.Test;

/**
 * The text-block layout (plan Step 9; W4, BR5.1 to BR5.6, Q7 B, Q8 B): whole paragraphs as units, a
 * paragraph taller than a slide split at sentences into even parts, plain-text numbers, Google's
 * bullets with U3's indents, unsupported Markdown as plain text, and the quote's source line last.
 */
class TextBlockLayoutTest {

  private static final String TAG = "autoppt:title-text 3";
  private static final String FAMILY = TextMeasurer.BUNDLED_FAMILY;
  private static final RowId ROW = new RowId("t1");
  private static final OptionalDouble SCALE = OptionalDouble.of(0.8);
  private static final double SIZE = 28;
  private static final double LINE_HEIGHT = 1.25;
  private static final double LINE = LINE_HEIGHT * SIZE;
  private static final double WIDE = 2000;
  private static final Optional<String> GOTHIC = Optional.of("Century Gothic");

  private static final FontMap FONTS =
      new FontMap(
          Map.of(
              "Century Gothic", TextMeasurer.BUNDLED_FAMILY,
              "Century Gothic Bold", TextMeasurer.BUNDLED_BOLD_FAMILY),
          Map.of(
              "Century Gothic", new FontMetrics(Optional.of(LINE_HEIGHT), Optional.of(1.0)),
              "Century Gothic Bold", new FontMetrics(Optional.of(LINE_HEIGHT), Optional.of(1.0))));

  private final TextMeasurer measurer = TextMeasurer.bundled();

  private static LayoutSettings settings(Optional<Double> paragraphGap) {
    return new LayoutSettings(
        Optional.empty(),
        Optional.empty(),
        paragraphGap,
        Optional.of(0.0),
        Optional.of(0.0),
        Optional.of(18.0),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty());
  }

  /** A template whose {Text} box is {@code width} wide and holds {@code lines} lines. */
  private static TemplateInfo template(double width, int lines) {
    Placeholder text =
        new Placeholder("{Text}", Optional.of(new BoxSize(width, lines * LINE, SIZE)), GOTHIC);
    Placeholder title = new Placeholder("{Title}", Optional.of(new BoxSize(WIDE, 60, 40)), GOTHIC);
    TemplateSlide slide = new TemplateSlide("s3", List.of(TAG), List.of(text, title), Set.of());
    return new TemplateInfo("t", List.of(slide), List.of(), List.of());
  }

  private PlannedRow announcement(String markdown, double width, int lines) throws LayoutException {
    return new TextBlockLayout(measurer, settings(Optional.of(0.0)), FONTS)
        .layout(
            ROW,
            LayoutKind.TEXT_BLOCKS,
            TAG,
            "Announcements",
            SCALE,
            markdown,
            Optional.empty(),
            template(width, lines));
  }

  private PlannedRow quote(String markdown, String source, double gap, double width, int lines)
      throws LayoutException {
    return new TextBlockLayout(measurer, settings(Optional.of(gap)), FONTS)
        .layout(
            ROW,
            LayoutKind.QUOTE,
            TAG,
            "Spiritual Wisdom",
            SCALE,
            markdown,
            Optional.of(source),
            template(width, lines));
  }

  private static List<String> texts(PlannedRow row) {
    return row.slides().stream().map(s -> s.replacements().get("{Text}")).toList();
  }

  private double width(String text) {
    return measurer.width(FAMILY, text, SIZE);
  }

  /** A width that holds "Aaaa bbbb." or "Cccc dddd." on a line, but not two sentences. */
  private double twoWords() {
    double w = Math.max(width("Aaaa bbbb."), width("Cccc dddd."));
    w = Math.max(w, Math.max(width("Eeee ffff."), width("Gggg hhhh."))) + 1;
    assertThat(measurer.wrap(FAMILY, "Aaaa bbbb. Cccc dddd.", SIZE, w)).hasSize(2);
    return w;
  }

  private double space() {
    return width(" ");
  }

  @Test
  void twoParagraphsThatEachFitMoveWholeAndTheTitleRepeatsInCapitals() throws LayoutException {
    PlannedRow row = announcement("Aaaa bbbb. Cccc dddd.\n\nEeee ffff. Gggg hhhh.", twoWords(), 3);

    assertThat(texts(row)).containsExactly("Aaaa bbbb. Cccc dddd.", "Eeee ffff. Gggg hhhh.");
    assertThat(row.slides())
        .extracting(s -> s.replacements().get("{Title}"))
        .containsOnly("ANNOUNCEMENTS");
  }

  @Test
  void aParagraphTallerThanASlideIsSplitAtSentencesIntoEvenParts() throws LayoutException {
    PlannedRow row = announcement("Aaaa bbbb. Cccc dddd. Eeee ffff. Gggg hhhh.", twoWords(), 3);

    assertThat(texts(row)).containsExactly("Aaaa bbbb. Cccc dddd.", "Eeee ffff. Gggg hhhh.");
  }

  @Test
  void aSentenceTallerThanASlideIsSplitAtAWord() throws LayoutException {
    String sentence = "Aaaa bbbb cccc dddd eeee ffff gggg hhhh iiii jjjj";
    double w = twoWords();

    PlannedRow row = announcement(sentence, w, 2);

    assertThat(row.slides()).hasSizeGreaterThan(1);
    for (String text : texts(row)) {
      assertThat(measurer.wrap(FAMILY, text, SIZE, w)).hasSizeLessThanOrEqualTo(2);
    }
    assertThat(String.join(" ", texts(row))).isEqualTo(sentence);
  }

  @Test
  void aNumberedItemSplitAcrossSlidesShowsNoNumberOnTheNextSlide() throws LayoutException {
    double start = width("1.") + space();

    PlannedRow row =
        announcement("1. Aaaa bbbb. Cccc dddd. Eeee ffff. Gggg hhhh.", start + twoWords(), 3);

    assertThat(texts(row)).containsExactly("1.\tAaaa bbbb. Cccc dddd.", "Eeee ffff. Gggg hhhh.");
    PlannedSlide first = row.slides().get(0);
    PlannedSlide second = row.slides().get(1);
    assertThat(first.styledRanges())
        .contains(new StyledRange("{Text}", 0, 24, new Style.HangingIndent(start, 0)));
    assertThat(second.styledRanges())
        .contains(new StyledRange("{Text}", 0, 21, new Style.HangingIndent(start, start)));
  }

  @Test
  void aListWrittenOneOneOneCountsUpAndCarriesOnAcrossSlides() throws LayoutException {
    PlannedRow row = announcement("1. a\n1. b\n1. c", WIDE, 2);

    assertThat(texts(row)).containsExactly("1.\ta\n2.\tb", "3.\tc");
  }

  @Test
  void numbersWrittenThreeFiveSevenAreShownAsWritten() throws LayoutException {
    assertThat(texts(announcement("3. a\n5. b\n7. c", WIDE, 10)))
        .containsExactly("3.\ta\n5.\tb\n7.\tc");
  }

  @Test
  void everyItemHangsAtTheWidestNumberOfItsListPlusASpace() throws LayoutException {
    double start = Math.max(width("9."), width("10.")) + space();

    PlannedSlide slide = announcement("9. a\n10. b", WIDE, 10).slides().getFirst();

    assertThat(slide.replacements().get("{Text}")).isEqualTo("9.\ta\n10.\tb");
    assertThat(slide.styledRanges())
        .contains(
            new StyledRange("{Text}", 0, 4, new Style.HangingIndent(start, 0)),
            new StyledRange("{Text}", 5, 10, new Style.HangingIndent(start, 0)));
  }

  @Test
  void aNestedBulletHasOneTabAndStartsAtItsParentsText() throws LayoutException {
    double parent = width("1.") + space();
    double nested = parent + width("\u25CB") + space();

    PlannedSlide slide = announcement("1. a\n   - b", WIDE, 10).slides().getFirst();

    assertThat(slide.replacements().get("{Text}")).isEqualTo("1.\ta\n\tb");
    assertThat(slide.styledRanges())
        .contains(
            new StyledRange("{Text}", 0, 4, new Style.HangingIndent(parent, 0)),
            new StyledRange("{Text}", 5, 7, new Style.BulletList(1, nested, parent)));
  }

  @Test
  void aWrappedBulletIsMeasuredAtItsIndent() throws LayoutException {
    String item = "Aaaa bbbb cccc";
    double glyph = width("\u25CF") + space();

    PlannedRow row = announcement("- " + item + "\n\nx", width(item) + 1, 2);

    assertThat(texts(row)).containsExactly(item, "x");
    assertThat(row.slides().getFirst().styledRanges())
        .contains(new StyledRange("{Text}", 0, item.length(), new Style.BulletList(0, glyph, 0)));
  }

  @Test
  void unsupportedMarkdownIsWrittenAsPlainTextAndNothingElse() throws LayoutException {
    PlannedSlide slide =
        announcement("# A **b**\n\n```\ncode line\n```\n\n> quoted *text*", WIDE, 10)
            .slides()
            .getFirst();

    assertThat(slide.replacements().get("{Text}")).isEqualTo("A b\ncode line\nquoted text");
    assertThat(slide.styledRanges())
        .noneMatch(r -> r.style() instanceof Style.Bold || r.style() instanceof Style.Italic);
  }

  @Test
  void boldItalicAndLinksAreKeptOnTheCharactersTheyCover() throws LayoutException {
    PlannedSlide slide =
        announcement("Come **now** and *see* [here](https://example.org).", WIDE, 10)
            .slides()
            .getFirst();

    assertThat(slide.replacements().get("{Text}")).isEqualTo("Come now and see here.");
    assertThat(slide.styledRanges())
        .contains(
            new StyledRange("{Text}", 5, 8, new Style.Bold()),
            new StyledRange("{Text}", 13, 16, new Style.Italic()),
            new StyledRange("{Text}", 17, 21, new Style.Link("https://example.org")));
  }

  @Test
  void everySingleEnterIsANewLineAndABlankLineANewParagraph() throws LayoutException {
    PlannedRow row = announcement("a\nb  \nc\n\nd", WIDE, 10);

    assertThat(texts(row)).containsExactly("a\u000bb\u000bc\nd");
  }

  @Test
  void aSingleEnterInsideANumberedOrBulletItemAlsoBreaksTheLine() throws LayoutException {
    assertThat(texts(announcement("1. a\n   b\n2. c", WIDE, 10)))
        .containsExactly("1.\ta\u000bb\n2.\tc");
    assertThat(texts(announcement("- a\n  b", WIDE, 10))).containsExactly("a\u000bb");
  }

  @Test
  void eachLineAfterAnEnterIsMeasuredSoThreeShortLinesNeedThreeLinesOfRoom()
      throws LayoutException {
    PlannedRow row = announcement("a\nb\nc\n\nd", WIDE, 3);

    assertThat(texts(row)).containsExactly("a\u000bb\u000bc", "d");
  }

  @Test
  void aWordWiderThanTheBoxIsBrokenAtACharacterBoundary() throws LayoutException {
    String word = "Mahershalalhashbazmahershalalhashbazxxxx";

    PlannedRow row = announcement(word, 80, 2);

    assertThat(String.join("", texts(row))).isEqualTo(word);
    for (String text : texts(row)) {
      assertThat(measurer.wrap(FAMILY, text, SIZE, 80)).hasSizeLessThanOrEqualTo(2);
    }
  }

  @Test
  void emojiAndRightToLeftTextAreKeptAsWritten() throws LayoutException {
    String text = "Hello \uD83D\uDE00 \u05E9\u05DC\u05D5\u05DD";

    assertThat(texts(announcement(text, WIDE, 10))).containsExactly(text);
  }

  // Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 34: the box now
  // holds 4 lines, less than a line more than the text, so there is no room for a blank line.
  @Test
  void theQuotesSourceLineComesLastAlignedToTheEndWithTheGapAbove() throws LayoutException {
    PlannedSlide slide =
        quote("Be humble.\n\nBe kind.", "Thomas Kempis", 6, WIDE, 4).slides().getFirst();

    String text = "Be humble.\nBe kind.\n\u2014 Thomas Kempis";
    assertThat(slide.replacements().get("{Text}")).isEqualTo(text);
    int source = text.indexOf('\u2014');
    assertThat(slide.styledRanges())
        .contains(
            new StyledRange("{Text}", source, text.length(), new Style.AlignEnd(18)),
            new StyledRange("{Text}", source, text.length(), new Style.SpaceAbove(6)));
  }

  @Test
  void theSourceLineNeverStartsASlideSoTheLastLinesOfTheParagraphGoWithIt() throws LayoutException {
    PlannedRow row = quote("Aaaa bbbb. Cccc dddd.", "S", 0, twoWords(), 2);

    assertThat(texts(row)).containsExactly("Aaaa bbbb.", "Cccc dddd.\n\u2014 S");
  }

  // A blank line before the source line when it fits (Changed 2026-12-26, u4-service-builder
  // code-generation, passage layout feedback 34; written before the code).

  @Test
  void aShortQuoteWithRoomGetsABlankLineBeforeTheSourceAndNoSpaceAboveThere()
      throws LayoutException {
    PlannedSlide slide =
        quote("Be humble.\n\nBe kind.", "Thomas Kempis", 6, WIDE, 10).slides().getFirst();

    String text = "Be humble.\nBe kind.\n\n\u2014 Thomas Kempis";
    assertThat(slide.replacements().get("{Text}")).isEqualTo(text);
    // The other paragraphs keep their gap; the empty paragraph and the source have none.
    assertThat(slide.styledRanges())
        .containsExactlyInAnyOrder(
            new StyledRange("{Text}", 11, 19, new Style.SpaceAbove(6)),
            new StyledRange("{Text}", 21, text.length(), new Style.AlignEnd(18)));
  }

  @Test
  void aQuoteThatFillsItsSlideExactlyKeepsTheGapAboveTheSource() throws LayoutException {
    // 3 lines and 2 gaps of half a line fill the 4 lines of the box.
    PlannedSlide slide =
        quote("Be humble.\n\nBe kind.", "S", LINE / 2, WIDE, 4).slides().getFirst();

    String text = "Be humble.\nBe kind.\n\u2014 S";
    assertThat(slide.replacements().get("{Text}")).isEqualTo(text);
    assertThat(slide.styledRanges())
        .contains(new StyledRange("{Text}", 20, text.length(), new Style.SpaceAbove(LINE / 2)));
  }

  @Test
  void theBlankLineBeforeTheSourceNeverAddsASlideOrMovesText() throws LayoutException {
    PlannedRow row =
        quote("Aaaa bbbb.\n\nCccc dddd.\n\nEeee ffff.\n\nGggg hhhh.", "S", 6, twoWords(), 4);

    assertThat(texts(row))
        .containsExactly("Aaaa bbbb.\nCccc dddd.\nEeee ffff.", "Gggg hhhh.\n\n\u2014 S");
    assertThat(row.slides().get(0).styledRanges())
        .containsExactlyInAnyOrder(
            new StyledRange("{Text}", 11, 21, new Style.SpaceAbove(6)),
            new StyledRange("{Text}", 22, 32, new Style.SpaceAbove(6)));
    assertThat(row.slides().get(1).styledRanges())
        .containsExactly(new StyledRange("{Text}", 12, 15, new Style.AlignEnd(18)));
  }

  @Test
  void aSourceThatIsTheFirstParagraphOnItsSlideGetsNoBlankLine() throws LayoutException {
    // With a gap of 40 the text and the source do not share a box of 2 lines.
    PlannedRow row = quote("Aaaa", "S", 40, WIDE, 2);

    assertThat(texts(row)).containsExactly("Aaaa", "\u2014 S");
    assertThat(row.slides().get(1).styledRanges())
        .containsExactly(new StyledRange("{Text}", 0, 3, new Style.AlignEnd(18)));
  }

  @Test
  void aQuoteWithNoSourceGetsNoBlankLine() throws LayoutException {
    for (String source : List.of("", "  ")) {
      PlannedSlide slide = quote("Be humble.\n\nBe kind.", source, 6, WIDE, 10).slides().getFirst();

      assertThat(slide.replacements().get("{Text}")).isEqualTo("Be humble.\nBe kind.");
      assertThat(slide.styledRanges())
          .containsExactly(new StyledRange("{Text}", 11, 19, new Style.SpaceAbove(6)));
    }
  }

  @Test
  void aTextBlocksRowGetsNoBlankLine() throws LayoutException {
    PlannedSlide slide =
        new TextBlockLayout(measurer, settings(Optional.of(6.0)), FONTS)
            .layout(
                ROW,
                LayoutKind.TEXT_BLOCKS,
                TAG,
                "Announcements",
                SCALE,
                "Be humble.\n\nBe kind.",
                Optional.of("Thomas Kempis"),
                template(WIDE, 10))
            .slides()
            .getFirst();

    assertThat(slide.replacements().get("{Text}")).isEqualTo("Be humble.\nBe kind.");
    assertThat(slide.styledRanges())
        .containsExactly(new StyledRange("{Text}", 11, 19, new Style.SpaceAbove(6)));
  }

  // Each item starts its own slide (Added 2026-12-25, u4-service-builder code-generation, Step 20
  // feedback 5; written before the code).

  private PlannedRow itemised(List<String> items, double width, int lines) throws LayoutException {
    return new TextBlockLayout(measurer, settings(Optional.of(0.0)), FONTS)
        .layoutItems(ROW, TAG, "Announcements", SCALE, items, template(width, lines));
  }

  @Test
  void twoShortItemsMakeTwoSlidesEachWithItsOwnItem() throws LayoutException {
    PlannedRow row = itemised(List.of("Aaaa", "Bbbb"), WIDE, 10);

    assertThat(texts(row)).containsExactly("Aaaa", "Bbbb");
    assertThat(row.slides())
        .extracting(s -> s.replacements().get("{Title}"))
        .containsExactly("ANNOUNCEMENTS", "ANNOUNCEMENTS");
    // The first paragraph of a slide has no space above it.
    assertThat(row.slides().get(1).styledRanges())
        .noneMatch(r -> r.style() instanceof Style.SpaceAbove);
  }

  @Test
  void aTallItemSplitsOverSlidesAndTheNextItemStartsANewSlide() throws LayoutException {
    // The second slide has room for "x" after its two lines, and "x" still starts a new one.
    PlannedRow row =
        itemised(List.of("Aaaa bbbb. Cccc dddd. Eeee ffff. Gggg hhhh.", "x"), twoWords(), 3);

    assertThat(texts(row)).containsExactly("Aaaa bbbb. Cccc dddd.", "Eeee ffff. Gggg hhhh.", "x");
    assertThat(row.slides())
        .extracting(s -> s.replacements().get("{Title}"))
        .containsOnly("ANNOUNCEMENTS");
  }

  @Test
  void oneItemIsOneSlideWithItsParagraphsTogether() throws LayoutException {
    assertThat(texts(itemised(List.of("a\n\nb"), WIDE, 10))).containsExactly("a\nb");
  }

  @Test
  void numberedItemsKeepTheirNumbersOnTheirOwnSlides() throws LayoutException {
    PlannedRow row = itemised(List.of("1. Aaaa", "2. Bbbb", "3. Cccc"), WIDE, 10);

    assertThat(texts(row)).containsExactly("1.\tAaaa", "2.\tBbbb", "3.\tCccc");
  }

  @Test
  void numberedItemsOnDifferentSlidesHangAtTheWidestNumberOfTheRow() throws LayoutException {
    double start = Math.max(width("9."), width("10.")) + space();

    PlannedRow row = itemised(List.of("9. a", "10. b"), WIDE, 10);

    assertThat(row.slides().get(0).styledRanges())
        .contains(new StyledRange("{Text}", 0, 4, new Style.HangingIndent(start, 0)));
    assertThat(row.slides().get(1).styledRanges())
        .contains(new StyledRange("{Text}", 0, 5, new Style.HangingIndent(start, 0)));
  }

  @Test
  void anEmptyItemMakesNoSlideAndARowOfOnlyEmptyItemsMakesOne() throws LayoutException {
    assertThat(texts(itemised(List.of("a", "", "b"), WIDE, 10))).containsExactly("a", "b");
    // The empty item keeps its number: the next one is still 3.
    assertThat(texts(itemised(List.of("1. a", "2. ", "3. c"), WIDE, 10)))
        .containsExactly("1.\ta", "3.\tc");
    assertThat(texts(itemised(List.of(""), WIDE, 10))).containsExactly("");
  }

  // A numbered item keeps its number whatever it starts with (Added 2026-12-25,
  // u4-service-builder code-generation, Step 20 review fixes; written before the code).

  @Test
  void aNumberedItemThatStartsWithAQuoteOrAHeadingKeepsItsNumberAndHangs() throws LayoutException {
    double start = Math.max(width("1."), width("2.")) + space();

    PlannedRow row = itemised(List.of("1. > Pray for A", "2. # Pray for B"), WIDE, 10);

    assertThat(texts(row)).containsExactly("1.\tPray for A", "2.\tPray for B");
    for (PlannedSlide slide : row.slides()) {
      assertThat(slide.styledRanges())
          .contains(new StyledRange("{Text}", 0, 13, new Style.HangingIndent(start, 0)));
    }
  }

  @Test
  void aNumberedItemThatStartsWithAListHasItsNumberOnALineBeforeTheList() throws LayoutException {
    double parent = width("1.") + space();
    double nested = parent + width("\u25CB") + space();

    PlannedSlide slide = itemised(List.of("1. - a\n   - b"), WIDE, 10).slides().getFirst();

    assertThat(slide.replacements().get("{Text}")).isEqualTo("1.\n\ta\n\tb");
    assertThat(slide.styledRanges())
        .contains(
            new StyledRange("{Text}", 0, 2, new Style.HangingIndent(parent, 0)),
            new StyledRange("{Text}", 3, 5, new Style.BulletList(1, nested, parent)),
            new StyledRange("{Text}", 6, 8, new Style.BulletList(1, nested, parent)));
  }

  @Test
  void theNumberBeforeAListStaysWithTheListOnTheNextSlide() throws LayoutException {
    PlannedRow row = announcement("x\n\n1. - a", WIDE, 2);

    assertThat(texts(row)).containsExactly("x", "1.\n\ta");
  }

  @Test
  void aNumberGoesOnTheFirstTextWhenTheItemStartsWithSomethingThatShowsNothing()
      throws LayoutException {
    PlannedRow row = itemised(List.of("1. ---\n   Pray for A", "2. [](x)\n\n   For B"), WIDE, 10);

    assertThat(texts(row)).containsExactly("1.\tPray for A", "2.\tFor B");
  }

  @Test
  void anItemWithNothingToSeeMakesNoSlide() throws LayoutException {
    assertThat(texts(itemised(List.of("a", "**", "---", "> ", "b"), WIDE, 10)))
        .containsExactly("a", "b");
  }

  @Test
  void onlyMarkdownThatShowsSomethingHasVisibleText() {
    assertThat(
            List.of(
                "",
                "  \n ",
                "\u00a0\u2007\u202f\u3000",
                "\u200b\ufeff",
                "&nbsp;",
                "---",
                "***",
                "___",
                "> ",
                ">\n>",
                "#",
                "## ",
                "- ",
                "*",
                "1.",
                "**",
                "****",
                "__",
                "[](https://example.org)",
                "![](x.png)",
                "```\n```"))
        .allSatisfy(
            markdown ->
                assertThat(TextBlockLayout.hasVisibleText(markdown)).as(markdown).isFalse());
    assertThat(
            List.of(
                "a",
                "1",
                "\u2014",
                "> a",
                "# a",
                "- a",
                "1. a",
                "**a**",
                "`a`",
                "```\na\n```",
                "[a](x)",
                "![a](x.png)",
                "<b>",
                "\uD83D\uDE00"))
        .allSatisfy(
            markdown -> assertThat(TextBlockLayout.hasVisibleText(markdown)).as(markdown).isTrue());
  }

  // Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31: a direct test of the
  // rule for one part of a line, which the editor's text warning uses.
  @Test
  void aLinkBoldOrItalicPartWithWordsHasSomethingToSee() {
    assertThat(List.of("[word](x)", "**bold**", "*it*"))
        .allSatisfy(
            markdown ->
                assertThat(TextBlockLayout.hasVisibleContent(firstPart(markdown)))
                    .as(markdown)
                    .isTrue());
  }

  @Test
  void aLinkBoldOrItalicPartWithoutWordsHasNothingToSee() {
    assertThat(List.of("[](x)", "[ ](x)", "[\u00a0](x)", "**\u200b**", "**[](x)**"))
        .allSatisfy(
            markdown ->
                assertThat(TextBlockLayout.hasVisibleContent(firstPart(markdown)))
                    .as(markdown)
                    .isFalse());
  }

  /** The first link, bold or italic part of the Markdown. */
  private static Node firstPart(String markdown) {
    return firstPartIn(Parser.builder().build().parse(markdown)).orElseThrow();
  }

  private static Optional<Node> firstPartIn(Node node) {
    if (node instanceof Link || node instanceof Emphasis || node instanceof StrongEmphasis) {
      return Optional.of(node);
    }
    for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
      Optional<Node> found = firstPartIn(child);
      if (found.isPresent()) {
        return found;
      }
    }
    return Optional.empty();
  }

  @Test
  void theOneBodyOfACatechismKeepsItsParagraphsOnOneSlide() throws LayoutException {
    assertThat(texts(announcement("Q. What?\n\nA. This.", WIDE, 10)))
        .containsExactly("Q. What?\nA. This.");
  }

  @Test
  void aMissingParagraphGapCannotBeMeasured() {
    TextBlockLayout layout = new TextBlockLayout(measurer, settings(Optional.empty()), FONTS);

    assertThatThrownBy(
            () ->
                layout.layout(
                    ROW,
                    LayoutKind.TEXT_BLOCKS,
                    TAG,
                    "A",
                    SCALE,
                    "x",
                    Optional.empty(),
                    template(WIDE, 4)))
        .isInstanceOfSatisfying(
            LayoutException.class, e -> assertThat(e.detail()).isEqualTo("missing=paragraphGap"))
        .hasMessage("Couldn't measure the slide. Ask the developer.");
  }
}
