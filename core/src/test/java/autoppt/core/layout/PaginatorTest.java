package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.layout.Paginator.Block;
import autoppt.core.layout.Paginator.Page;
import autoppt.core.testing.U2;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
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

  // Balancing (U3 Step 5, Q3; BR3.1, BR3.2, D4, D5): on the fewest slides, the split with the
  // smallest sum of squared line counts, the earlier slides fuller on a tie.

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
    return pages.stream().map(p -> lines(p.blocks())).toList();
  }

  private static int lines(List<Block> blocks) {
    return blocks.stream().mapToInt(b -> b.lines().size()).sum();
  }

  private static boolean fits(List<Block> blocks, double gap, double capacity) {
    double height = lines(blocks) * LINE + gap * Math.max(0, blocks.size() - 1);
    return height <= capacity + 1e-6;
  }

  /**
   * Q4's split, written out here for the brute force: a unit followed by a keep-with-previous unit
   * that does not fit with it on an empty slide gives its last lines, as many as fit with that
   * unit, to a continuation part just before it.
   */
  private static List<Block> splitBeforeKept(List<Block> units, double gap, double capacity) {
    List<Block> result = new ArrayList<>();
    for (int i = 0; i < units.size(); i++) {
      Block unit = units.get(i);
      boolean beforeKept = i + 1 < units.size() && units.get(i + 1).keepWithPrevious();
      if (beforeKept && !fits(List.of(unit, units.get(i + 1)), gap, capacity)) {
        int room = (int) ((capacity + 1e-6 - gap) / LINE) - units.get(i + 1).lines().size();
        int rest = unit.lines().size() - room;
        result.add(new Block(unit.lines().subList(0, rest), false));
        result.add(new Block(unit.lines().subList(rest, unit.lines().size()), false, null, true));
      } else {
        result.add(unit);
      }
    }
    return result;
  }

  /**
   * The line counts Q3 asks for, found by trying every way to cut {@code units} in order: the
   * fewest slides, then the smallest sum of squared line counts, then the fullest earlier slides. A
   * cut before a keep-with-previous unit is never valid (Q4). The units must each fit on an empty
   * slide.
   */
  private static List<Integer> bestByBruteForce(List<Block> units, double gap, double capacity) {
    List<Integer> best = null;
    int bestSlides = Integer.MAX_VALUE;
    int bestCost = Integer.MAX_VALUE;
    for (int cuts = 0; cuts < 1 << (units.size() - 1); cuts++) {
      List<List<Block>> slides = new ArrayList<>();
      slides.add(new ArrayList<>(List.of(units.getFirst())));
      boolean valid = true;
      for (int i = 1; i < units.size(); i++) {
        if ((cuts & (1 << (i - 1))) != 0) {
          valid &= !units.get(i).keepWithPrevious();
          slides.add(new ArrayList<>());
        }
        slides.getLast().add(units.get(i));
      }
      for (List<Block> slide : slides) {
        valid &= fits(slide, gap, capacity);
      }
      if (!valid) {
        continue;
      }
      List<Integer> counts = slides.stream().map(PaginatorTest::lines).toList();
      int cost = counts.stream().mapToInt(n -> n * n).sum();
      boolean better =
          slides.size() < bestSlides
              || (slides.size() == bestSlides && cost < bestCost)
              || (slides.size() == bestSlides && cost == bestCost && fuller(counts, best));
      if (better) {
        best = counts;
        bestSlides = slides.size();
        bestCost = cost;
      }
    }
    return best;
  }

  /** True when {@code counts} has the fuller slide at the first place the two differ. */
  private static boolean fuller(List<Integer> counts, List<Integer> other) {
    for (int i = 0; i < counts.size(); i++) {
      if (!counts.get(i).equals(other.get(i))) {
        return counts.get(i) > other.get(i);
      }
    }
    return false;
  }

  @Test
  void twentyOneOneLineUnitsWithRoomForEightGiveSevenSevenSeven() {
    List<Page> pages = new Paginator(LINE, 0, 80).paginate(oneLineUnits(21));

    assertThat(lineCounts(pages)).containsExactly(7, 7, 7);
  }

  @Test
  void fourteenLinesWithRoomForTenGiveSevenAndSeven() {
    List<Page> pages = new Paginator(LINE, 0, 100).paginate(oneLineUnits(14));

    assertThat(lineCounts(pages)).containsExactly(7, 7);
  }

  @Test
  void onATieTheEarlierSlidesAreTheFullerOnes() {
    List<Page> pages = new Paginator(LINE, 0, 80).paginate(oneLineUnits(22));

    assertThat(lineCounts(pages)).containsExactly(8, 7, 7);
  }

  @Test
  void balancingNeverAddsASlideToTheFewestThatFit() {
    List<Block> units =
        List.of(unit("a", 4), unit("b", 4), unit("c", 4), unit("d", 4), unit("e", 4));

    List<Page> pages = new Paginator(LINE, 0, 100).paginate(units);

    assertThat(lineCounts(pages)).containsExactly(8, 8, 4);
  }

  @Test
  void theChosenSplitIsTheMostEvenOfEveryValidSplitOfSmallRows() {
    Random random = new Random(20261219);
    for (int row = 0; row < 40; row++) {
      double gap = random.nextInt(4);
      double capacity = 50 + random.nextInt(5) * 10;
      int maxLines = (int) ((capacity + 1e-6) / LINE);
      List<Block> units = new ArrayList<>();
      int count = 4 + random.nextInt(9);
      for (int i = 0; i < count; i++) {
        units.add(unit("r" + row + "u" + i, 1 + random.nextInt(Math.min(4, maxLines))));
      }
      boolean withReference = random.nextBoolean();
      if (withReference && random.nextBoolean()) {
        // The unit before the reference is near slide height, so the two may not fit together.
        units.set(units.size() - 1, unit("r" + row + "last", maxLines - random.nextInt(2)));
      }
      if (withReference) {
        units.add(reference());
      }

      List<Page> pages = new Paginator(LINE, gap, capacity).paginate(units);

      assertThat(lineCounts(pages))
          .as("row %d: %s units, gap %s, room %s", row, units.size(), gap, capacity)
          .isEqualTo(bestByBruteForce(splitBeforeKept(units, gap, capacity), gap, capacity));
      for (Page page : pages) {
        assertThat(fits(page.blocks(), gap, capacity)).isTrue();
        assertThat(page.blocks().getFirst().keepWithPrevious())
            .as("row %d: a slide starts with the reference line", row)
            .isFalse();
      }
    }
  }

  @Test
  void aLastUnitThatFitsAloneButNotWithTheReferenceIsSplitSoTheReferenceSharesItsLastLines() {
    List<Block> units = List.of(block("a"), unit("v", 5), reference());

    List<Page> pages = new Paginator(LINE, 0, 50).paginate(units);

    assertThat(linesOf(pages))
        .containsExactly(List.of("a", "v1"), List.of("v2", "v3", "v4", "v5", "ref"));
    assertThat(pages.get(0).blocks().get(1).continuation()).isFalse();
    assertThat(pages.get(1).blocks().get(0).continuation()).isTrue();
    assertThat(pages.get(1).blocks().get(0).lines()).containsExactly("v2", "v3", "v4", "v5");
  }

  @Test
  void theGapCountsWhenTheLastLinesAreSplitOffForTheReference() {
    List<Block> units = List.of(unit("v", 5), reference());

    List<Page> pages = new Paginator(LINE, 5, 50).paginate(units);

    assertThat(linesOf(pages))
        .containsExactly(List.of("v1", "v2"), List.of("v3", "v4", "v5", "ref"));
    assertThat(pages.get(1).blocks().get(0).continuation()).isTrue();
  }

  @Test
  void theReferenceLineStaysWithTheLastUnit() {
    List<Block> units = new ArrayList<>(oneLineUnits(6));
    units.add(reference());

    List<Page> pages = new Paginator(LINE, 0, 50).paginate(units);

    assertThat(linesOf(pages))
        .containsExactly(List.of("u1", "u2", "u3", "u4"), List.of("u5", "u6", "ref"));
  }

  @Test
  void aOneUnitRowIsOneSlide() {
    List<Page> pages = new Paginator(LINE, 0, 100).paginate(List.of(unit("a", 7)));

    assertThat(lineCounts(pages)).containsExactly(7);
  }

  @Test
  void aUnitTallerThanASlideIsSplitAtALineAndItsLastPartIsBalancedWithTheRest() {
    List<Block> units = new ArrayList<>();
    units.add(unit("v", 25));
    units.addAll(oneLineUnits(6));

    List<Page> pages = new Paginator(LINE, 0, 100).paginate(units);

    assertThat(lineCounts(pages)).containsExactly(10, 10, 6, 5);
    assertThat(pages.get(1).blocks().getFirst().continuation()).isTrue();
    assertThat(pages.get(2).blocks().getFirst().continuation()).isTrue();
    assertThat(pages.get(2).blocks().getFirst().lines()).startsWith("v21");
  }

  @Test
  void theGapIsCountedWhenASplitWouldFitByLinesAlone() {
    double gap = 10;
    List<Block> units =
        List.of(unit("a", 5), block("b"), block("c"), block("d"), block("e"), block("f"));

    List<Page> pages = new Paginator(LINE, gap, 70).paginate(units);

    assertThat(lineCounts(pages)).containsExactly(6, 4);
  }

  @Test
  @Timeout(60)
  void aHundredSlideServiceIsLaidOutWithNoOverflowAndItsReferenceLast() {
    List<Block> units = new ArrayList<>();
    for (int i = 0; i < 400; i++) {
      units.add(unit("v" + i, 1 + (i * 7) % 5));
    }
    units.add(reference());
    double gap = 2;
    double capacity = 120;

    List<Page> pages = new Paginator(LINE, gap, capacity).paginate(units);

    assertThat(pages).hasSizeGreaterThanOrEqualTo(100);
    for (Page page : pages) {
      assertThat(fits(page.blocks(), gap, capacity)).isTrue();
    }
    assertThat(pages.getLast().blocks().getLast().lines()).containsExactly("ref");
  }

  // A blank line in place of a gap, above a reference or source line (Changed 2026-12-26,
  // u4-service-builder code-generation, passage layout feedback 34; written before the code).

  @Test
  void aBlankLineFitsWhenOneMoreLineAndOneGapFewerStillFit() {
    Page page = new Page(List.of(block("a"), block("b"), block("c")));

    // With the blank line: 4 lines and 1 gap of 5, which is 45.
    assertThat(new Paginator(LINE, 5, 45).blankLineFits(page)).isTrue();
    assertThat(new Paginator(LINE, 5, 44).blankLineFits(page)).isFalse();
  }

  @Test
  void aBlankLineCountsEveryLineOfEveryBlock() {
    Page page = new Page(List.of(block("a", "b", "c"), block("d")));

    // With the blank line: 5 lines and no gap.
    assertThat(new Paginator(LINE, 5, 50).blankLineFits(page)).isTrue();
    assertThat(new Paginator(LINE, 5, 49).blankLineFits(page)).isFalse();
  }

  @Test
  void aPageWithNoGapHasNoPlaceForABlankLine() {
    Page page = new Page(List.of(block("a")));

    assertThat(new Paginator(LINE, 5, 100).blankLineFits(page)).isFalse();
  }
}
