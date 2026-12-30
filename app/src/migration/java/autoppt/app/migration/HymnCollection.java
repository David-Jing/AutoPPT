package autoppt.app.migration;

import autoppt.core.model.HymnBlock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The same hymn across PPTs, matched by its title as M1 compares it. The newest Sunday folder's
 * lyrics win, and within one folder the PPT changed last (FR8.1; functional-spec M4). Added
 * 2026-12-30, u5-hymns-and-sharing code-generation, Step 19.
 */
final class HymnCollection {

  /**
   * A hymn as it will be proposed: the winning PPT's title, blocks and Sunday date, every spelling
   * of the title seen, and the Sunday dates whose blocks differ from the winning ones.
   */
  record CollectedHymn(
      String title,
      List<HymnBlock> blocks,
      LocalDate date,
      List<String> titleSpellings,
      List<LocalDate> differingDates) {}

  private record Copy(String title, List<HymnBlock> blocks, LocalDate date, Instant changed) {}

  private static final Comparator<Copy> OLDEST_FIRST =
      Comparator.comparing(Copy::date).thenComparing(Copy::changed);

  private final Map<String, List<Copy>> hymns = new LinkedHashMap<>();

  /** Keeps one PPT's copy of a hymn: its Sunday date and when the file was last changed. */
  void add(HymnSlides.PptHymn hymn, LocalDate date, Instant changed) {
    hymns
        .computeIfAbsent(hymn.key(), key -> new ArrayList<>())
        .add(new Copy(hymn.title(), hymn.blocks(), date, changed));
  }

  /** One entry per hymn, in the order first found. */
  List<CollectedHymn> hymns() {
    return hymns.values().stream().map(HymnCollection::newest).toList();
  }

  private static CollectedHymn newest(List<Copy> copies) {
    Copy winner = copies.stream().max(OLDEST_FIRST).orElseThrow();
    return new CollectedHymn(
        winner.title(),
        winner.blocks(),
        winner.date(),
        copies.stream().map(Copy::title).distinct().toList(),
        copies.stream()
            .filter(copy -> !copy.blocks().equals(winner.blocks()))
            .map(Copy::date)
            .distinct()
            .sorted()
            .toList());
  }
}
