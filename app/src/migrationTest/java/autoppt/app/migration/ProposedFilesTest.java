package autoppt.app.migration;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.HymnBlock;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProposedFilesTest {

  private static final LocalDate JULY = LocalDate.of(2024, 7, 7);

  @TempDir Path temp;

  @Test
  void aHymnGetsItsIdTitleLanguageAndOtherTitles() {
    ProposedFiles.Proposed proposed =
        of(
                List.of(
                    collected("AMAZING GRACE", "Amazing grace", "AMAZING GRACE", "Amazing Grace!")),
                List.of())
            .get(0);

    assertThat(proposed.hymn().hymnId()).isEqualTo("amazing-grace");
    assertThat(proposed.hymn().title()).isEqualTo("Amazing Grace");
    assertThat(proposed.hymn().language()).isEqualTo("en");
    assertThat(proposed.hymn().aliases()).containsExactly("Amazing Grace!");
    assertThat(proposed.date()).contains(JULY);
  }

  @Test
  void lyricsWithChineseCharactersAreZhHant() {
    ProposedFiles.Proposed proposed =
        of(List.of(collected("奇異恩典", "奇異恩典 何等甘甜", "奇異恩典")), List.of()).get(0);

    assertThat(proposed.hymn().language()).isEqualTo("zh-Hant");
    assertThat(proposed.hymn().hymnId()).matches("hymn-[a-z0-9]{6}");
  }

  @Test
  void aTakenIdGetsANumberAndDatabaseHymnsComeAfterThePpts() {
    List<ProposedFiles.Proposed> proposed =
        of(
            List.of(collected("BE STILL", "Be still", "BE STILL")),
            List.of(
                new LegacyDatabase.DatabaseHymn("Be Still!", blocks("Be still my soul")),
                new LegacyDatabase.DatabaseHymn("be still?", blocks("Be still and know"))));

    assertThat(proposed)
        .extracting(each -> each.hymn().hymnId())
        .containsExactly("be-still", "be-still-2", "be-still-3");
    assertThat(proposed.get(1).date()).isEmpty();
    assertThat(proposed.get(1).hymn().title()).isEqualTo("Be Still!");
  }

  @Test
  void eachFileIsWrittenUnderHymnsAsTheAppReadsIt() throws IOException {
    ProposedFiles.write(
        temp, of(List.of(collected("BE STILL", "Be still", "BE STILL")), List.of()));

    assertThat(temp.resolve("hymns/be-still.md"))
        .hasContent(
            """
            ---
            schemaVersion: 1
            id: "be-still"
            title: "Be Still"
            language: "en"
            ---
            Be still
            """);
  }

  @Test
  void noHymnsWriteNothing() throws IOException {
    ProposedFiles.write(temp, List.of());

    try (Stream<Path> entries = Files.list(temp)) {
      assertThat(entries).isEmpty();
    }
  }

  private static List<ProposedFiles.Proposed> of(
      List<HymnCollection.CollectedHymn> ppts, List<LegacyDatabase.DatabaseHymn> database) {
    return ProposedFiles.of(ppts, database, new Random(1));
  }

  private static HymnCollection.CollectedHymn collected(
      String title, String line, String... spellings) {
    return new HymnCollection.CollectedHymn(
        title, blocks(line), JULY, List.of(spellings), List.of());
  }

  private static List<HymnBlock> blocks(String line) {
    return List.of(new HymnBlock(List.of(line)));
  }
}
