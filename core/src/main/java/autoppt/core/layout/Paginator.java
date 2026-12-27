package autoppt.core.layout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Places measured blocks of lines on pages, then balances the pages (BR3.1, BR3.2; U3 Q3).
 *
 * <p>Fill: whole blocks are placed until the next one does not fit, and it starts the next page;
 * this fixes the page count, the fewest. A block taller than a page is split at a line boundary (a
 * verse's rule; a caller with another rule, a hymn block split evenly or a sentence at a word,
 * splits its units before they get here). A block marked keep-with-previous (the reference or
 * source line) takes the block before it to the next page when it does not fit, unless that block
 * is alone on its page.
 *
 * <p>Balance: among every way to cut the filled blocks, in order, into that many pages where every
 * page fits, the one with the smallest sum of squared line counts is chosen; on a tie the earlier
 * pages are the fuller ones. A page is never cut between a keep-with-previous block and the block
 * before it when the two fit on one page, so the reference line stays with the last verse. The
 * blocks arrive measured, so nothing is measured again (D4).
 */
public final class Paginator {

  private static final double EPSILON = 1e-6;

  /** The sum of squares of a set of units that cannot be laid on the pages asked for. */
  private static final long NONE = Long.MAX_VALUE;

  /**
   * Lines that stay together unless taller than a page.
   *
   * @param source what the block stands for, given back unchanged; may be null
   * @param continuation true for the second and later parts of a split block
   */
  public record Block(
      List<String> lines, boolean keepWithPrevious, Object source, boolean continuation) {
    public Block {
      lines = List.copyOf(lines);
    }

    /** A block with no source and not a continuation. */
    public Block(List<String> lines, boolean keepWithPrevious) {
      this(lines, keepWithPrevious, null, false);
    }
  }

  /** The blocks on one page, in order. */
  public record Page(List<Block> blocks) {
    public Page {
      blocks = List.copyOf(blocks);
    }
  }

  private final double lineHeight;
  private final double gap;
  private final double capacity;

  /**
   * @param lineHeight the height of one line
   * @param gap the space between two blocks
   * @param capacity the height of a page; at least one line
   */
  public Paginator(double lineHeight, double gap, double capacity) {
    if (!(lineHeight > 0) || gap < 0 || capacity + EPSILON < lineHeight) {
      throw new IllegalArgumentException("a page must hold at least one line");
    }
    this.lineHeight = lineHeight;
    this.gap = gap;
    this.capacity = capacity;
  }

  /** The filled and balanced pages for these blocks, in order. */
  public List<Page> paginate(List<Block> blocks) {
    Placement placement = new Placement();
    for (Block block : splitBeforeKept(blocks)) {
      placement.place(Objects.requireNonNull(block));
    }
    List<Page> filled = placement.finish();
    List<Block> units = filled.stream().flatMap(page -> page.blocks().stream()).toList();
    return balance(units, filled.size());
  }

  /**
   * Q4: a keep-with-previous block (the reference or source line) never starts a page on its own.
   * When it and the block before it do not fit together on an empty page, the block before it is
   * split at a line first: its last part takes as many of its last lines as fit on one page with
   * the kept block, gap included, and is marked a continuation; the rest stays before it as its own
   * block (the fill splits it further if it is still taller than a page).
   */
  private List<Block> splitBeforeKept(List<Block> blocks) {
    List<Block> result = new ArrayList<>();
    for (int i = 0; i < blocks.size(); i++) {
      Block block = Objects.requireNonNull(blocks.get(i));
      Block next = i + 1 < blocks.size() ? blocks.get(i + 1) : null;
      if (next == null || !next.keepWithPrevious() || fits(List.of(block, next), 0, 2)) {
        result.add(block);
        continue;
      }
      int room = (int) Math.floor((capacity + EPSILON - gap - height(next)) / lineHeight);
      if (room < 1) {
        // Not even one line fits beside the kept block: nothing can be split off.
        result.add(block);
        continue;
      }
      List<String> lines = block.lines();
      int rest = lines.size() - room;
      result.add(new Block(lines.subList(0, rest), false, block.source(), block.continuation()));
      result.add(new Block(lines.subList(rest, lines.size()), false, block.source(), true));
    }
    return result;
  }

  /**
   * Cuts the units, in order, into {@code pages} pages that each fit, minimising the sum of the
   * squared line counts of the pages. {@code best[k][j]} is that smallest sum for the units from
   * {@code j} on, laid on {@code k} pages ({@code NONE} when they cannot be). Reading the cuts from
   * the front, each page takes the most units that still reach the smallest sum, so on a tie the
   * earlier pages are the fuller ones.
   */
  private List<Page> balance(List<Block> units, int pages) {
    int count = units.size();
    long[][] best = new long[pages + 1][count + 1];
    for (long[] row : best) {
      Arrays.fill(row, NONE);
    }
    best[0][count] = 0;
    for (int k = 1; k <= pages; k++) {
      for (int j = count - 1; j >= 0; j--) {
        for (int end = j + 1; end <= count && fits(units, j, end); end++) {
          if (canCutBefore(units, end) && best[k - 1][end] != NONE) {
            best[k][j] = Math.min(best[k][j], square(units, j, end) + best[k - 1][end]);
          }
        }
      }
    }

    List<Page> result = new ArrayList<>();
    int start = 0;
    for (int k = pages; k >= 1; k--) {
      int end = lastEndKeepingBest(units, start, k, best);
      result.add(new Page(units.subList(start, end)));
      start = end;
    }
    return result;
  }

  /** The furthest end of the page starting at {@code start} that keeps the smallest sum. */
  private int lastEndKeepingBest(List<Block> units, int start, int k, long[][] best) {
    int chosen = -1;
    for (int end = start + 1; end <= units.size() && fits(units, start, end); end++) {
      if (canCutBefore(units, end)
          && best[k - 1][end] != NONE
          && square(units, start, end) + best[k - 1][end] == best[k][start]) {
        chosen = end;
      }
    }
    return chosen;
  }

  /**
   * A page may end before unit {@code end} unless that unit is kept with the one before it (Q4).
   * After {@link #splitBeforeKept} the two always fit on one page; the only exception is a page so
   * small that not one line fits beside the kept unit, where the cut is the only way to lay it out.
   */
  private boolean canCutBefore(List<Block> units, int end) {
    if (end == units.size() || !units.get(end).keepWithPrevious()) {
      return true;
    }
    return !fits(units, end - 1, end + 1);
  }

  /** True when units {@code from} to {@code to} (exclusive) fit on one page, gaps included. */
  private boolean fits(List<Block> units, int from, int to) {
    int lines = 0;
    for (Block unit : units.subList(from, to)) {
      lines += unit.lines().size();
    }
    return fits(lines, to - from - 1);
  }

  /**
   * True when a page of {@code lines} lines and {@code gaps} gaps fits. (Changed 2026-12-26,
   * u4-service-builder code-generation, passage layout feedback 34.)
   */
  private boolean fits(int lines, int gaps) {
    return lines * lineHeight + gap * gaps <= capacity + EPSILON;
  }

  /**
   * Whether the page still fits with one blank line in place of the gap above one of its blocks:
   * one more line and one gap fewer, by the same height sum and tolerance as {@link #paginate}.
   * False for a page with no gap. The passage's reference line and the quote's source line use it
   * on the pages already cut, so a blank line never adds a page or moves a line. (Changed
   * 2026-12-26, u4-service-builder code-generation, passage layout feedback 34.)
   */
  boolean blankLineFits(Page page) {
    int gaps = page.blocks().size() - 1;
    int lines = page.blocks().stream().mapToInt(block -> block.lines().size()).sum();
    return gaps > 0 && fits(lines + 1, gaps - 1);
  }

  /** The squared line count of units {@code from} to {@code to} (exclusive). */
  private static long square(List<Block> units, int from, int to) {
    long lines = 0;
    for (Block unit : units.subList(from, to)) {
      lines += unit.lines().size();
    }
    return lines * lines;
  }

  private final class Placement {
    private final List<Page> pages = new ArrayList<>();
    private List<Block> current = new ArrayList<>();
    private double used;

    void place(Block block) {
      if (fits(block)) {
        add(block);
        return;
      }
      if (block.keepWithPrevious() && current.size() > 1) {
        Block previous = current.removeLast();
        closePage();
        add(previous);
        if (fits(block)) {
          add(block);
          return;
        }
      }
      if (!current.isEmpty()) {
        closePage();
      }
      if (fits(block)) {
        add(block);
      } else {
        split(block);
      }
    }

    private void split(Block block) {
      int perPage = (int) Math.floor((capacity + EPSILON) / lineHeight);
      List<String> lines = block.lines();
      for (int start = 0; start < lines.size(); start += perPage) {
        if (!current.isEmpty()) {
          closePage();
        }
        List<String> part = lines.subList(start, Math.min(lines.size(), start + perPage));
        add(new Block(part, block.keepWithPrevious(), block.source(), start > 0));
      }
    }

    private boolean fits(Block block) {
      double needed = (current.isEmpty() ? 0 : gap) + height(block);
      return used + needed <= capacity + EPSILON;
    }

    private void add(Block block) {
      used += (current.isEmpty() ? 0 : gap) + height(block);
      current.add(block);
    }

    private void closePage() {
      pages.add(new Page(current));
      current = new ArrayList<>();
      used = 0;
    }

    List<Page> finish() {
      if (!current.isEmpty()) {
        closePage();
      }
      return List.copyOf(pages);
    }
  }

  private double height(Block block) {
    return block.lines().size() * lineHeight;
  }
}
