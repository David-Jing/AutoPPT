package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.layout.Paginator.Block;
import autoppt.core.layout.Paginator.Page;
import autoppt.core.testing.U2;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@U2
class PaginatorTest {

  /** Each line is 10 pt high; the gap between blocks is given per test. */
  private static final double LINE = 10;

  private static Block block(String... lines) {
    return new Block(List.of(lines), false);
  }

  private static List<List<String>> linesOf(List<Page> pages) {
    return pages.stream()
        .map(p -> p.blocks().stream().flatMap(b -> b.lines().stream()).toList())
        .toList();
  }

  @Test
  void oneShortBlockIsOnePage() {
    List<Page> pages = new Paginator(LINE, 0, 100).paginate(List.of(block("a")));

    assertThat(linesOf(pages)).containsExactly(List.of("a"));
  }

  @Test
  void blocksThatFillExactlyOnePageStayOnOnePage() {
    List<Page> pages = new Paginator(LINE, 0, 30).paginate(List.of(block("a", "b"), block("c")));

    assertThat(pages).hasSize(1);
  }

  @Test
  void oneBlockTooManyStartsTheNextPageAndTheLastBlockOfTheFullPageMovesAcross() {
    List<Page> pages =
        new Paginator(LINE, 0, 30).paginate(List.of(block("a", "b"), block("c"), block("d")));

    assertThat(linesOf(pages)).containsExactly(List.of("a", "b"), List.of("c", "d"));
  }

  @Test
  void blockTallerThanAPageIsSplitAtALine() {
    List<Page> pages = new Paginator(LINE, 0, 20).paginate(List.of(block("a", "b", "c", "d", "e")));

    assertThat(linesOf(pages)).containsExactly(List.of("a", "b"), List.of("c", "d"), List.of("e"));
  }

  @Test
  void gapBetweenBlocksIsCounted() {
    List<Page> pages = new Paginator(LINE, 5, 20).paginate(List.of(block("a"), block("b")));

    assertThat(linesOf(pages)).containsExactly(List.of("a"), List.of("b"));
  }

  @Test
  void blockKeptWithPreviousTakesThePreviousBlockAlong() {
    Block reference = new Block(List.of("ref"), true);

    List<Page> pages =
        new Paginator(LINE, 0, 30).paginate(List.of(block("a"), block("b", "c"), reference));

    assertThat(linesOf(pages)).containsExactly(List.of("a"), List.of("b", "c", "ref"));
  }

  @Test
  void noBlocksGiveNoPages() {
    assertThat(new Paginator(LINE, 0, 30).paginate(List.of())).isEmpty();
  }

  @Test
  void capacityBelowOneLineIsRefused() {
    assertThatThrownBy(() -> new Paginator(LINE, 0, 9))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // Balancing (U3 Step 5; BR3.1, BR3.2, D4, D5).

  /** A unit of {@code lines} lines named name1, name2 and so on. */
  private static Block unit(String name, int lines) {
    List<String> text = new ArrayList<>();
    for (int i = 1; i <= lines; i++) {
      text.add(name + i);
    }
    return new Block(text, false);
  }

  /** {@code count} one-line units named u1, u2 and so on. */
  private static List<Block> oneLineUnits(int count) {
    List<Block> units = new ArrayList<>();
    for (int i = 1; i <= count; i++) {
      units.add(block("u" + i));
    }
    return units;
  }

  private static Block reference() {
    return new Block(List.of("ref"), true);
  }

  private static List<Integer> lineCounts(List<Page> pages) {
    return pages.stream().map(PaginatorTest::lineCount).toList();
  }

  private static int lineCount(Page page) {
    return page.blocks().stream().mapToInt(b -> b.lines().size()).sum();
  }

  private static int sumOfSquares(List<Page> pages) {
    return lineCounts(pages).stream().mapToInt(n -> n * n).sum();
  }

  private static double height(List<Block> blocks, double gap) {
    double lines = blocks.stream().mapToInt(b -> b.lines().size()).sum() * LINE;
    return lines + gap * Math.max(0, blocks.size() - 1);
  }

  /** A block may move unless it is kept with the one before it or the next is kept with it. */
  private static boolean movable(List<Block> page, int index) {
    boolean nextIsKept = index + 1 < page.size() && page.get(index + 1).keepWithPrevious();
    return !page.get(index).keepWithPrevious() && !nextIsKept;
  }

  /** Checks BR3.2's end state: no single move between neighbours fits and narrows a difference. */
  private static void assertNoMoveNarrows(List<Page> pages, double gap, double capacity) {
    for (int i = 0; i + 1 < pages.size(); i++) {
      List<Block> earlier = pages.get(i).blocks();
      List<Block> later = pages.get(i + 1).blocks();
      int difference = lineCount(pages.get(i)) - lineCount(pages.get(i + 1));
      if (difference > 0 && movable(earlier, earlier.size() - 1)) {
        Block last = earlier.getLast();
        List<Block> after = new ArrayList<>(later);
        after.addFirst(last);
        boolean narrows = last.lines().size() < difference;
        assertThat(narrows && height(after, gap) <= capacity)
            .as("moving the last block of page %d narrows the difference and fits", i)
            .isFalse();
      }
      if (difference < 0 && movable(later, 0)) {
        Block first = later.getFirst();
        List<Block> after = new ArrayList<>(earlier);
        after.addLast(first);
        boolean narrows = first.lines().size() < -difference;
        assertThat(narrows && height(after, gap) <= capacity)
            .as("moving the first block of page %d narrows the difference and fits", i + 1)
            .isFalse();
      }
    }
  }

  private static void assertNoPageOverflows(List<Page> pages, double gap, double capacity) {
    for (Page page : pages) {
      assertThat(height(page.blocks(), gap)).isLessThanOrEqualTo(capacity);
    }
  }

  @Test
  void fourteenLinesWithRoomForTenGiveSevenAndSeven() {
    List<Page> pages = new Paginator(LINE, 0, 100).paginate(oneLineUnits(14));

    assertThat(lineCounts(pages)).containsExactly(7, 7);
  }

  @Test
  void balancingNeverAddsASlideToTheFewestThatFit() {
    List<Block> units =
        List.of(unit("a", 4), unit("b", 4), unit("c", 4), unit("d", 4), unit("e", 4));

    List<Page> pages = new Paginator(LINE, 0, 100).paginate(units);

    assertThat(lineCounts(pages)).containsExactly(8, 8, 4);
  }

  @Test
  void noPageOverflowsAndNoSingleMoveIsLeftThatNarrowsADifference() {
    List<Block> units = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      units.add(unit("v" + i, 1 + (i * 7) % 4));
    }
    units.add(reference());
    double gap = 3;
    double capacity = 105;

    List<Page> pages = new Paginator(LINE, gap, capacity).paginate(units);

    assertThat(pages).hasSizeGreaterThan(5);
    assertNoPageOverflows(pages, gap, capacity);
    assertNoMoveNarrows(pages, gap, capacity);
  }

  @Test
  void theSumOfSquaredLineCountsFallsOnEveryAcceptedMove() {
    List<List<Page>> steps = new ArrayList<>();

    List<Page> pages = new Paginator(LINE, 0, 100).paginate(oneLineUnits(21), steps::add);

    assertThat(lineCounts(steps.getFirst())).as("the filled pages").containsExactly(10, 10, 1);
    assertThat(steps).hasSizeGreaterThan(2);
    for (int i = 1; i < steps.size(); i++) {
      assertThat(sumOfSquares(steps.get(i))).isLessThan(sumOfSquares(steps.get(i - 1)));
    }
    assertThat(steps.getLast()).isEqualTo(pages);
    assertThat(pages).hasSize(3);
    assertNoMoveNarrows(pages, 0, 100);
  }

  @Test
  void theReferenceLineCountsOnTheLastSlideAndStaysThere() {
    List<Block> units = new ArrayList<>(oneLineUnits(6));
    units.add(reference());

    List<Page> pages = new Paginator(LINE, 0, 50).paginate(units);

    assertThat(linesOf(pages))
        .containsExactly(List.of("u1", "u2", "u3", "u4"), List.of("u5", "u6", "ref"));
  }

  @Test
  void theLastUnitNeverLeavesItsReferenceToNarrowADifference() {
    List<Block> units = List.of(block("a"), block("b", "c"), reference());

    List<Page> pages = new Paginator(LINE, 0, 30).paginate(units);

    assertThat(linesOf(pages)).containsExactly(List.of("a"), List.of("b", "c", "ref"));
  }

  @Test
  void aOneUnitRowIsOneSlide() {
    List<Page> pages = new Paginator(LINE, 0, 100).paginate(List.of(unit("a", 7)));

    assertThat(lineCounts(pages)).containsExactly(7);
  }

  @Test
  void unitsOfEqualHeightEndWithinOneUnitOfEachOther() {
    List<Block> units = new ArrayList<>();
    for (int i = 0; i < 7; i++) {
      units.add(unit("b" + i, 2));
    }

    List<Page> pages = new Paginator(LINE, 0, 80).paginate(units);

    assertThat(lineCounts(pages)).containsExactly(8, 6);
  }

  @Test
  void aMoveThatWouldNarrowTheDifferenceIsNotMadeWhenTheGapStopsItFitting() {
    double gap = 10;
    List<Block> units =
        List.of(unit("a", 5), block("b"), block("c"), block("d"), block("e"), block("f"));

    List<Page> pages = new Paginator(LINE, gap, 70).paginate(units);

    assertThat(lineCounts(pages)).containsExactly(6, 4);
    assertThat(pages.getFirst().blocks().getLast().lines()).containsExactly("b");
  }

  @Test
  @Timeout(60)
  void aHundredSlideServiceEndsBalancedWithTheSlideCountOfTheFill() {
    List<Block> units = new ArrayList<>();
    for (int i = 0; i < 400; i++) {
      units.add(unit("v" + i, 1 + (i * 7) % 5));
    }
    units.add(reference());
    double gap = 2;
    double capacity = 120;
    List<List<Page>> steps = new ArrayList<>();

    List<Page> pages = new Paginator(LINE, gap, capacity).paginate(units, steps::add);

    assertThat(pages).hasSizeGreaterThanOrEqualTo(100).hasSameSizeAs(steps.getFirst());
    assertNoPageOverflows(pages, gap, capacity);
    assertNoMoveNarrows(pages, gap, capacity);
  }
}
