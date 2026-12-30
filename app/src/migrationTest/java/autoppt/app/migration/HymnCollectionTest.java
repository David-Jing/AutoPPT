package autoppt.app.migration;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.HymnBlock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class HymnCollectionTest {

  private static final LocalDate JUNE = LocalDate.of(2024, 6, 2);
  private static final LocalDate JULY = LocalDate.of(2024, 7, 7);
  private static final Instant EARLIER = Instant.parse("2024-07-05T10:00:00Z");
  private static final Instant LATER = Instant.parse("2024-07-06T10:00:00Z");

  private final HymnCollection collection = new HymnCollection();

  @Test
  void theNewestSundaysLyricsWinAndTheDifferingDatesAreKept() {
    collection.add(hymn("AMAZING GRACE", "new words"), JULY, EARLIER);
    collection.add(hymn("Amazing Grace!", "old words"), JUNE, LATER);

    assertThat(collection.hymns())
        .containsExactly(
            new HymnCollection.CollectedHymn(
                "AMAZING GRACE",
                blocks("new words"),
                JULY,
                List.of("AMAZING GRACE", "Amazing Grace!"),
                List.of(JUNE)));
  }

  @Test
  void withinOneSundayThePptChangedLastWins() {
    collection.add(hymn("AMAZING GRACE", "corrected words"), JULY, LATER);
    collection.add(hymn("AMAZING GRACE", "first words"), JULY, EARLIER);

    assertThat(collection.hymns()).hasSize(1);
    assertThat(collection.hymns().get(0).blocks()).isEqualTo(blocks("corrected words"));
    assertThat(collection.hymns().get(0).differingDates()).containsExactly(JULY);
  }

  @Test
  void theSameLyricsTwiceLeaveNoDifferingDates() {
    collection.add(hymn("AMAZING GRACE", "words"), JUNE, EARLIER);
    collection.add(hymn("AMAZING GRACE", "words"), JULY, LATER);
    collection.add(hymn("BE THOU MY VISION", "words"), JULY, LATER);

    assertThat(collection.hymns())
        .extracting(HymnCollection.CollectedHymn::title)
        .containsExactly("AMAZING GRACE", "BE THOU MY VISION");
    assertThat(collection.hymns().get(0).differingDates()).isEmpty();
  }

  private static HymnSlides.PptHymn hymn(String title, String line) {
    return new HymnSlides.PptHymn(HymnSlides.key(title), title, blocks(line));
  }

  private static List<HymnBlock> blocks(String line) {
    return List.of(new HymnBlock(List.of(line)));
  }
}
