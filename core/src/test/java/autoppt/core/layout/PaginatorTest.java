package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.layout.Paginator.Block;
import autoppt.core.layout.Paginator.Page;
import autoppt.core.testing.U2;
import java.util.List;
import org.junit.jupiter.api.Test;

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
  void oneBlockTooManyStartsTheNextPage() {
    List<Page> pages =
        new Paginator(LINE, 0, 30).paginate(List.of(block("a", "b"), block("c"), block("d")));

    assertThat(linesOf(pages)).containsExactly(List.of("a", "b", "c"), List.of("d"));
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
}
