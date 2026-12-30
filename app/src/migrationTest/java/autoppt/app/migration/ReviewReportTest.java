package autoppt.app.migration;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ReviewReportTest {

  private static final LocalDate JUNE = LocalDate.of(2024, 6, 2);
  private static final LocalDate JULY = LocalDate.of(2024, 7, 7);

  @Test
  void everySectionSaysNoneWhenEmpty() {
    String report = ReviewReport.text(List.of(), List.of(), List.of(), List.of());

    assertThat(report)
        .isEqualTo(
            """
            # Hymn migration report

            ## Hymns

            None.

            ## Title variants merged

            None.

            ## Possible duplicates (same first line)

            None.

            ## Blocks that differ between PPTs

            None.

            ## PPTs and slides it could not read

            None.

            ## Folders with no PPT to read

            None.

            ## Hymns split or repeated in one PPT

            None.
            """);
  }

  @Test
  void eachSectionListsItsEntries() {
    String report =
        ReviewReport.text(
            List.of(
                proposed(
                    "amazing-grace",
                    "Amazing Grace",
                    "Amazing grace, how sweet",
                    Optional.of(JULY),
                    List.of("AMAZING GRACE", "Amazing Grace!"),
                    List.of(JUNE)),
                proposed(
                    "grace",
                    "Grace",
                    "amazing GRACE how sweet!",
                    Optional.empty(),
                    List.of("Grace"),
                    List.of())),
            List.of("2024.7.7/Regular.pptx, slide 3"),
            List.of("2024.7.14"),
            List.of("2024.7.7/Regular.pptx: Amazing Grace"));

    assertThat(report)
        .contains(
            "## Hymns\n\n- amazing-grace: Amazing Grace (2024.7.7)\n- grace: Grace (database)\n",
            "## Title variants merged\n\n"
                + "- Amazing Grace (amazing-grace): AMAZING GRACE; Amazing Grace!\n\n",
            "## Possible duplicates (same first line)\n\n"
                + "- Amazing Grace (amazing-grace), Grace (grace)\n",
            "## Blocks that differ between PPTs\n\n- Amazing Grace (amazing-grace): 2024.6.2\n",
            "## PPTs and slides it could not read\n\n- 2024.7.7/Regular.pptx, slide 3\n",
            "## Folders with no PPT to read\n\n- 2024.7.14\n",
            "## Hymns split or repeated in one PPT\n\n- 2024.7.7/Regular.pptx: Amazing Grace\n");
  }

  private static ProposedFiles.Proposed proposed(
      String id,
      String title,
      String firstLine,
      Optional<LocalDate> date,
      List<String> spellings,
      List<LocalDate> differingDates) {
    Hymn hymn =
        new Hymn(
            id,
            title,
            "en",
            List.of(),
            List.of(new HymnBlock(List.of(firstLine))),
            Optional.empty(),
            Optional.empty(),
            "");
    return new ProposedFiles.Proposed(hymn, date, spellings, differingDates);
  }
}
