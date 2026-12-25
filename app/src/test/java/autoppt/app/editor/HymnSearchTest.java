package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.core.service.HymnCopy;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The read-only hymn picker's search and lyrics (frontend-components HymnPicker, AC7.1.1). Added
 * 2026-12-25, u4-service-builder code-generation, Step 16. Written after the code.
 */
class HymnSearchTest {

  private static Hymn hymn(String id, String title, List<String> aliases, String firstLine) {
    return new Hymn(
        id,
        title,
        "en",
        aliases,
        List.of(new HymnBlock(List.of(firstLine, "second line"))),
        Optional.empty(),
        Optional.empty(),
        "sha");
  }

  private static final List<Hymn> HYMNS =
      List.of(
          hymn("love", "Love Incarnate", List.of(), "Love incarnate, Love divine"),
          hymn("grace", "Amazing Grace", List.of("New Britain"), "Amazing grace how sweet"),
          hymn("holy", "Holy, Holy, Holy", List.of(), "Lord God Almighty"));

  private static List<String> ids(List<Hymn> hymns) {
    return hymns.stream().map(Hymn::hymnId).toList();
  }

  @Test
  void typingFindsByTitleIgnoringCaseAndSurroundingSpaces() {
    assertThat(ids(HymnSearch.filter(HYMNS, "  love INCARNATE "))).containsExactly("love");
  }

  @Test
  void typingFindsByAnOtherTitleAndByTheFirstLine() {
    assertThat(ids(HymnSearch.filter(HYMNS, "britain"))).containsExactly("grace");
    assertThat(ids(HymnSearch.filter(HYMNS, "god almighty"))).containsExactly("holy");
  }

  @Test
  void onlyTheFirstLineIsSearchedNotTheRest() {
    assertThat(HymnSearch.filter(HYMNS, "second line")).isEmpty();
  }

  @Test
  void emptyTextShowsEveryHymnInLibraryOrder() {
    assertThat(ids(HymnSearch.filter(HYMNS, ""))).containsExactly("love", "grace", "holy");
    assertThat(ids(HymnSearch.filter(HYMNS, null))).containsExactly("love", "grace", "holy");
  }

  @Test
  void theLyricsShowEachLineAsWrittenWithABlankLineBetweenBlocks() {
    HymnCopy copy =
        new HymnCopy(
            "Love Incarnate",
            List.of(
                new HymnBlock(List.of("Love incarnate,", "Love divine")),
                new HymnBlock(List.of("  Star and angels gave the sign"))));

    assertThat(HymnSearch.lyrics(copy))
        .isEqualTo("Love incarnate,\nLove divine\n\n  Star and angels gave the sign");
  }
}
