package autoppt.app.migration;

import autoppt.core.hymns.HymnIds;
import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.library.HymnFileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * The proposed hymn files, one {@code hymns/<id>.md} per hymn, written with the app's own writer so
 * the developer's commit gives files the app reads (FR8.6; functional-spec M7). Added 2026-12-29,
 * u5-hymns-and-sharing code-generation, Step 20.
 */
final class ProposedFiles {

  /**
   * A hymn to propose, with what the report says about it.
   *
   * @param date the Sunday of the PPT its lyrics come from; absent for a hymn from the database
   * @param spellings the title's spellings seen in the PPTs, or the database's one spelling
   * @param differingDates the Sundays whose blocks differ from the proposed ones
   */
  record Proposed(
      Hymn hymn,
      Optional<LocalDate> date,
      List<String> spellings,
      List<LocalDate> differingDates) {}

  private ProposedFiles() {}

  /**
   * The PPT hymns in the order found, then the database's. A later hymn whose id is taken gets
   * {@code -2}, {@code -3} and so on.
   */
  static List<Proposed> of(
      List<HymnCollection.CollectedHymn> fromPpts,
      List<LegacyDatabase.DatabaseHymn> fromDatabase,
      RandomGenerator random) {
    Set<String> ids = new HashSet<>();
    List<Proposed> proposed = new ArrayList<>();
    for (HymnCollection.CollectedHymn found : fromPpts) {
      String title = TitleCase.of(found.title());
      proposed.add(
          new Proposed(
              hymn(
                  title,
                  TitleCase.otherTitles(title, found.titleSpellings()),
                  found.blocks(),
                  ids,
                  random),
              Optional.of(found.date()),
              found.titleSpellings(),
              found.differingDates()));
    }
    for (LegacyDatabase.DatabaseHymn found : fromDatabase) {
      proposed.add(
          new Proposed(
              hymn(TitleCase.of(found.title()), List.of(), found.blocks(), ids, random),
              Optional.empty(),
              List.of(found.title()),
              List.of()));
    }
    return List.copyOf(proposed);
  }

  /** Writes the files into {@code hymns/} in the output folder. */
  static void write(Path out, List<Proposed> proposed) throws IOException {
    if (proposed.isEmpty()) {
      return;
    }
    Path folder = Files.createDirectories(out.resolve("hymns"));
    for (Proposed each : proposed) {
      Files.write(
          folder.resolve(each.hymn().hymnId() + ".md"), HymnFileWriter.writeProposed(each.hymn()));
    }
  }

  private static Hymn hymn(
      String title,
      List<String> otherTitles,
      List<HymnBlock> blocks,
      Set<String> ids,
      RandomGenerator random) {
    String id = HymnIds.make(title, ids, random);
    ids.add(id);
    return new Hymn(
        id, title, language(blocks), otherTitles, blocks, Optional.empty(), Optional.empty(), "");
  }

  private static String language(List<HymnBlock> blocks) {
    boolean chinese =
        blocks.stream()
            .flatMap(block -> block.lines().stream())
            .anyMatch(
                line ->
                    line.codePoints()
                        .anyMatch(
                            c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN));
    return chinese ? "zh-Hant" : "en";
  }
}
