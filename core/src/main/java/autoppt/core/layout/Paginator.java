package autoppt.core.layout;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Places measured blocks of lines on pages, then balances the pages (BR3.1, BR3.2).
 *
 * <p>Fill: whole blocks are placed until the next one does not fit, and it starts the next page;
 * this fixes the page count, which balancing never raises. A block taller than a page is split at a
 * line boundary (a verse's rule; a caller with another rule, a hymn block split evenly or a
 * sentence at a word, splits its units before they get here). A block marked keep-with-previous
 * (the reference or source line) takes the block before it to the next page when it does not fit,
 * unless that block is alone on its page.
 *
 * <p>Balance: for each pair of neighbouring pages, one whole block moves across (the last of the
 * earlier page to the start of the later, or the first of the later to the end of the earlier) when
 * it fits and narrows the pair's line-count difference; this repeats until no move does. Each
 * accepted move lowers the sum of squared line counts, so balancing ends (D5). A keep-with-previous
 * block and the block before it never move, so the reference line stays on the last page. The
 * blocks arrive measured, so nothing is measured again (D4).
 */
public final class Paginator {

  private static final double EPSILON = 1e-6;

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
    return paginate(blocks, step -> {});
  }

  /**
   * As {@link #paginate(List)}; {@code eachStep} is given the filled pages, then the pages after
   * each accepted move, so a test can check that every move lowers the sum of squared line counts.
   */
  List<Page> paginate(List<Block> blocks, Consumer<List<Page>> eachStep) {
    Placement placement = new Placement();
    for (Block block : blocks) {
      placement.place(Objects.requireNonNull(block));
    }
    List<List<Block>> pages = placement.finish();
    eachStep.accept(snapshot(pages));
    boolean moved = true;
    while (moved) {
      moved = false;
      for (int i = 0; i + 1 < pages.size(); i++) {
        if (moveOne(pages.get(i), pages.get(i + 1))) {
          moved = true;
          eachStep.accept(snapshot(pages));
        }
      }
    }
    return snapshot(pages);
  }

  /** Moves one block between two neighbouring pages when that fits and narrows the difference. */
  private boolean moveOne(List<Block> earlier, List<Block> later) {
    int difference = lineCount(earlier) - lineCount(later);
    if (difference > 0) {
      Block last = earlier.getLast();
      if (movable(earlier, earlier.size() - 1)
          && last.lines().size() < difference
          && fitsWith(later, last)) {
        earlier.removeLast();
        later.addFirst(last);
        return true;
      }
    } else if (difference < 0) {
      Block first = later.getFirst();
      if (movable(later, 0) && first.lines().size() < -difference && fitsWith(earlier, first)) {
        later.removeFirst();
        earlier.addLast(first);
        return true;
      }
    }
    return false;
  }

  /** A block moves unless it is kept with the one before it, or the next is kept with it. */
  private static boolean movable(List<Block> page, int index) {
    boolean nextIsKept = index + 1 < page.size() && page.get(index + 1).keepWithPrevious();
    return !page.get(index).keepWithPrevious() && !nextIsKept;
  }

  private boolean fitsWith(List<Block> page, Block block) {
    return height(page) + gap + height(block) <= capacity + EPSILON;
  }

  private static int lineCount(List<Block> page) {
    return page.stream().mapToInt(block -> block.lines().size()).sum();
  }

  private double height(List<Block> page) {
    double lines = lineCount(page) * lineHeight;
    return lines + gap * Math.max(0, page.size() - 1);
  }

  private double height(Block block) {
    return block.lines().size() * lineHeight;
  }

  private static List<Page> snapshot(List<List<Block>> pages) {
    return pages.stream().map(Page::new).toList();
  }

  private final class Placement {
    private final List<List<Block>> pages = new ArrayList<>();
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
      pages.add(current);
      current = new ArrayList<>();
      used = 0;
    }

    List<List<Block>> finish() {
      if (!current.isEmpty()) {
        closePage();
      }
      return pages;
    }
  }
}
