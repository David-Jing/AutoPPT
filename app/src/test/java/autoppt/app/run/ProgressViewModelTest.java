package autoppt.app.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import autoppt.app.ui.UiText;
import autoppt.core.errors.ErrorModel;
import autoppt.core.log.Redactor;
import autoppt.core.model.RowId;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.run.RunOutcome;
import autoppt.core.run.SupportFacts;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The progress dialog's view model, fed the run's events directly, with no window (functional-spec
 * R17 to R21, frontend-components ProgressDialog). Added 2026-12-25, u4-service-builder
 * code-generation, Step 14. Written after the code.
 */
class ProgressViewModelTest {

  private static final RowId READING = new RowId("reading");
  private static final RowId VERSE = new RowId("verse");
  private static final RowId CLOSING = new RowId("closing");
  private static final URI LINK = URI.create("https://docs.google.com/presentation/d/copy1/edit");
  private static final String COULD_NOT_MAKE =
      "Couldn't make the slides. Try again. If it keeps happening, contact the developer.";
  private static final String TRASHED = "The unfinished PPT was moved to the Trash.";

  private final List<String> events = new ArrayList<>();
  private final List<ProgressViewModel.State> states = new ArrayList<>();
  private ProgressViewModel progress;

  @BeforeEach
  void setUp() {
    progress =
        new ProgressViewModel(
            // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: rows
            // are named by their type, with their main setting; Chinese Monthly Scripture has none
            // here.
            List.of(
                new ProgressViewModel.Row(READING, "Bible Passage", "John 8:12", "John 8:12"),
                new ProgressViewModel.Row(VERSE, "Chinese Monthly Scripture", "", ""),
                new ProgressViewModel.Row(CLOSING, "Closing", "", "")),
            new ProgressViewModel.Window() {
              @Override
              public void tryAgain() {
                events.add("try again");
              }

              @Override
              public void signInAgain() {
                events.add("sign in again");
              }
            },
            new ErrorModel("1.0.0", new Redactor()),
            new UiText());
    progress.attach(
        new ProgressViewModel.Listener() {
          @Override
          public void changed(ProgressViewModel.State state) {
            states.add(state);
          }

          @Override
          public void openLink(URI link) {
            events.add("open " + link);
          }

          @Override
          public void copy(String text) {
            events.add("copy " + text);
          }

          @Override
          public void openLogFolder() {
            events.add("log folder");
          }

          @Override
          public void close() {
            events.add("close");
          }
        });
  }

  private static RunOutcome stopped(Kind kind, boolean tryAgain, List<String> notices) {
    return new RunOutcome(
        RunOutcome.Kind.STOPPED,
        Optional.empty(),
        Optional.of(kind),
        notices,
        tryAgain,
        Optional.of(
            new SupportFacts(
                "SLIDES_WRITE_FAILED",
                "autoppt.core.ports.PortFailure",
                Optional.of(READING),
                Optional.of("John 8:12"))));
  }

  @Test
  void duringTheRunEachRowShowsItsStateTheCountGrowsAndNoButtonIsOn() {
    ProgressViewModel.State waiting = progress.state();
    assertThat(waiting.running()).isTrue();
    assertThat(waiting.rows())
        .extracting(ProgressViewModel.RowLine::symbol, ProgressViewModel.RowLine::word)
        .containsOnly(tuple("", "Waiting"));
    assertThat(waiting.count()).isEqualTo("0 of 3 rows finished");
    assertThat(waiting.rows())
        .extracting(ProgressViewModel.RowLine::name, ProgressViewModel.RowLine::summary)
        .containsExactly(
            tuple("Bible Passage", "John 8:12"),
            tuple("Chinese Monthly Scripture", ""),
            tuple("Closing", ""));

    progress.rowStarted(READING);
    assertThat(progress.state().rows().getFirst())
        .extracting(ProgressViewModel.RowLine::symbol, ProgressViewModel.RowLine::word)
        .containsExactly("\u27f3", "In progress");
    assertThat(progress.state().finishedRows()).isZero();

    progress.rowDone(READING);
    // Chinese Monthly Scripture is Done like any made row (Changed 2026-12-26, u4-service-builder
    // code-generation, Step 20 feedback 26-27).
    progress.rowDone(VERSE);

    ProgressViewModel.State running = progress.state();
    assertThat(running.rows())
        .extracting(
            ProgressViewModel.RowLine::symbol,
            ProgressViewModel.RowLine::word,
            ProgressViewModel.RowLine::detail)
        .containsExactly(
            tuple("\u2714", "Done", ""), tuple("\u2714", "Done", ""), tuple("", "Waiting", ""));
    assertThat(running.count()).isEqualTo("2 of 3 rows finished");
    assertThat(running.firstLine()).isEmpty();
    assertThat(running.close()).isFalse();
    assertThat(running.tryAgain() || running.openInBrowser() || running.copySupportDetails())
        .isFalse();

    // Escape and every button do nothing while the run goes.
    progress.close();
    progress.tryAgain();
    progress.openInBrowser();
    assertThat(events).isEmpty();
  }

  @Test
  void aFinishedRunWithAPptOffersTheLinkAndShowsEveryNoticeAsASummaryLine() {
    progress.rowDone(READING);
    progress.rowDone(VERSE);
    progress.rowDone(CLOSING);
    String lastWeek =
        "Last week's slides ('Sunday Service 2026-09-20') were moved to the Trash. You can restore"
            + " them from there for 30 days.";

    progress.runEnded(
        new RunOutcome(
            RunOutcome.Kind.FINISHED, Optional.of(LINK), Optional.empty(), List.of(lastWeek)));

    ProgressViewModel.State state = progress.state();
    assertThat(state.running()).isFalse();
    assertThat(state.count()).isEqualTo("3 of 3 rows finished");
    assertThat(state.firstLine()).isEmpty();
    // No to do line, neither under a row nor as a summary line (Changed 2026-12-26,
    // u4-service-builder code-generation, Step 20 feedback 26-27).
    assertThat(state.rows())
        .extracting(ProgressViewModel.RowLine::word, ProgressViewModel.RowLine::detail)
        .containsOnly(tuple("Done", ""));
    assertThat(state.summaryLines()).containsExactly(lastWeek);
    assertThat(state.openInBrowser()).isTrue();
    assertThat(state.copyLink()).isTrue();
    assertThat(state.copySupportDetails()).isFalse();
    assertThat(state.openLogFolder()).isFalse();
    assertThat(state.tryAgain()).isFalse();
    assertThat(state.signInAgain()).isFalse();
    assertThat(state.close()).isTrue();

    progress.openInBrowser();
    progress.copyLink();
    progress.close();
    assertThat(events).containsExactly("open " + LINK, "copy " + LINK, "close");
  }

  @Test
  void aRunThatMadeNoPptHasTheNoSlidesLineAndNoLinkOrSupportButtons() {
    progress.rowProblem(READING, "Choose a passage");
    progress.rowSkipped(VERSE);
    progress.rowSkipped(CLOSING);

    progress.runEnded(
        new RunOutcome(RunOutcome.Kind.FINISHED, Optional.empty(), Optional.empty(), List.of()));

    ProgressViewModel.State state = progress.state();
    assertThat(state.firstLine())
        .isEqualTo(
            "\u26a0 No slides were made. Fix the rows marked Problem, then choose Make slides"
                + " again.");
    assertThat(state.rows())
        .extracting(
            ProgressViewModel.RowLine::symbol,
            ProgressViewModel.RowLine::word,
            ProgressViewModel.RowLine::detail)
        .containsExactly(
            tuple("\u26a0", "Problem", "Choose a passage"),
            tuple("\u2013", "Skipped", ""),
            tuple("\u2013", "Skipped", ""));
    assertThat(state.summaryLines()).isEmpty();
    assertThat(state.openInBrowser() || state.copyLink()).isFalse();
    assertThat(state.copySupportDetails() || state.openLogFolder()).isFalse();
    assertThat(state.tryAgain()).isFalse();
    assertThat(state.close()).isTrue();
    // Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12.
    assertThat(state.nothingToMake()).isFalse();
  }

  /**
   * A finished run with no link and no Problem row had nothing to make. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 12; written before the code.
   */
  @Test
  void aRunWithNothingToMakeSaysSoAndOffersOnlyClose() {
    progress.rowDone(READING);
    progress.rowDone(VERSE);
    progress.rowDone(CLOSING);

    progress.runEnded(
        new RunOutcome(RunOutcome.Kind.FINISHED, Optional.empty(), Optional.empty(), List.of()));

    ProgressViewModel.State state = progress.state();
    assertThat(state.firstLine()).isEqualTo("Nothing to make: every row is empty.");
    // The first line has no icon: nothing went wrong.
    assertThat(state.nothingToMake()).isTrue();
    assertThat(state.rows()).extracting(ProgressViewModel.RowLine::word).containsOnly("Done");
    assertThat(state.count()).isEqualTo("3 of 3 rows finished");
    assertThat(state.summaryLines()).isEmpty();
    assertThat(state.openInBrowser() || state.copyLink()).isFalse();
    assertThat(state.copySupportDetails() || state.openLogFolder()).isFalse();
    assertThat(state.tryAgain() || state.signInAgain()).isFalse();
    assertThat(state.close()).isTrue();

    progress.openInBrowser();
    progress.copyLink();
    progress.tryAgain();
    assertThat(events).isEmpty();
  }

  @Test
  void aNoPptRunWhoseOutcomeOffersTryAgainClosesTheDialogThenRunsAgain() {
    progress.rowProblem(READING, "Ask the developer for a new setup file.");

    progress.runEnded(
        new RunOutcome(
            RunOutcome.Kind.FINISHED, Optional.empty(), Optional.empty(), List.of(), true));
    assertThat(progress.state().tryAgain()).isTrue();

    progress.tryAgain();

    assertThat(events).containsExactly("close", "try again");
  }

  @Test
  void aStoppedRunShowsTheStopOnlyInTheFirstLineTheTrashLineBelowAndOffersSupport() {
    progress.rowDone(READING);
    progress.rowSkipped(VERSE);
    progress.rowSkipped(CLOSING);

    progress.runEnded(stopped(Kind.ServerBusy, true, List.of(COULD_NOT_MAKE, TRASHED)));

    ProgressViewModel.State state = progress.state();
    assertThat(state.firstLine()).isEqualTo("\u26a0 The run stopped: " + COULD_NOT_MAKE);
    assertThat(state.summaryLines()).containsExactly(TRASHED);
    assertThat(state.openInBrowser() || state.copyLink()).isFalse();
    assertThat(state.copySupportDetails()).isTrue();
    assertThat(state.openLogFolder()).isTrue();
    assertThat(state.tryAgain()).isTrue();
    assertThat(state.signInAgain()).isFalse();

    progress.copySupportDetails();
    progress.openLogFolder();
    assertThat(events.getFirst())
        .startsWith("copy AutoPPT 1.0.0")
        .contains("Error code: SLIDES_WRITE_FAILED")
        .contains("Row: Bible Passage (John 8:12)")
        // The passage is in the row's line, so it is not written again.
        .doesNotContain("Passage as typed");
    assertThat(events.getLast()).isEqualTo("log folder");
  }

  @Test
  void aSignInStopOffersSignInAgainAndNotTryAgain() {
    progress.runEnded(
        stopped(Kind.SignInExpired, false, List.of("\u26a0 Please sign in with Google again.")));

    ProgressViewModel.State state = progress.state();
    assertThat(state.firstLine())
        .isEqualTo("\u26a0 The run stopped: Please sign in with Google again.");
    assertThat(state.signInAgain()).isTrue();
    assertThat(state.tryAgain()).isFalse();

    progress.tryAgain();
    progress.signInAgain();
    assertThat(events).containsExactly("close", "sign in again");
  }

  @Test
  void aLostConnectionStopSaysOnlyItsMessage() {
    progress.runEnded(
        stopped(Kind.ConnectionLost, false, List.of("The internet connection was lost")));

    ProgressViewModel.State state = progress.state();
    assertThat(state.firstLine())
        .isEqualTo("\u26a0 The run stopped: The internet connection was lost");
    assertThat(state.summaryLines()).isEmpty();
    assertThat(state.tryAgain() || state.signInAgain()).isFalse();
    assertThat(state.copySupportDetails()).isTrue();
    assertThat(states.getLast()).isEqualTo(state);
  }
}
