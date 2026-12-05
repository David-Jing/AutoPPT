package autoppt.core.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import autoppt.core.config.FontMap;
import autoppt.core.config.LayoutSettings;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.fakes.RecordingRunListener;
import autoppt.core.layout.PassageLayout;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Passage;
import autoppt.core.model.Placeholder;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.RowId;
import autoppt.core.model.SlideRef;
import autoppt.core.model.SlidesFile;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.model.Verse;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.testing.U2;
import autoppt.core.time.RetryPolicy;
import autoppt.core.time.WritePacer;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

@U2
class MakeSlidesRunTest {

  private static final String TAG = "autoppt:title-text 2";
  private static final RowId ROW = new RowId("r1");
  private static final String SHARE =
      "Ask the developer to share the slide template with your Google account and allow copying.";

  private final FakeGoogleSlides slides = new FakeGoogleSlides(template());
  private final FakeBibleSource bible =
      new FakeBibleSource()
          .with(new Passage("John 8:12", "John 8:12", List.of(new Verse(12, "I am the light"))))
          .with(new Passage("Ps 23:1", "Psalm 23:1", List.of(new Verse(1, "The Lord"))));
  private final RecordingRunListener listener = new RecordingRunListener();

  private static TemplateInfo template() {
    BoxSize box = new BoxSize(800, 400, 28);
    Placeholder text = new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic"));
    return new TemplateInfo(
        "t1",
        List.of(new TemplateSlide("s2", List.of(TAG), List.of(text), Set.of())),
        List.of(),
        List.of());
  }

  private void run(String field) {
    PassageLayout layout =
        new PassageLayout(
            TextMeasurer.bundled(),
            new LayoutSettings(0, 0, 0, 0, "N/A"),
            new FontMap(Map.of("Century Gothic", TextMeasurer.BUNDLED_FAMILY)));
    MakeSlidesRun run =
        new MakeSlidesRun(
            slides, slides, slides, bible, new RetryPolicy(d -> {}, () -> 0), pacer, layout);
    run.run(new RunRequest("t1", ROW, TAG, field), listener);
  }

  /** The fake clock of the pacer; the pacer's sleeper moves it on and records each wait. */
  private long now;

  private final List<String> waitsAfterCalls = new ArrayList<>();
  private final WritePacer pacer =
      new WritePacer(
          () -> now,
          duration -> {
            waitsAfterCalls.add(duration.toSeconds() + "s after " + slides.calls().getLast());
            now += duration.toNanos();
          });

  @Test
  void onePassageRowIsReadPreparedCopiedClearedWrittenAndFinished() {
    run("John 8:12");

    assertThat(slides.calls())
        .containsExactly(
            "checkAccess",
            "read",
            "copyTemplate",
            "clearNotes",
            "writeRow",
            "finish",
            "markFinished");
    assertThat(slides.notesCleared()).isEqualTo("copy1");
    assertThat(slides.finishedOrder()).containsExactly(new SlideRef("r1_0"));
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.FINISHED);
    assertThat(listener.events()).containsExactly("started r1", "done r1", "ended FINISHED");
    assertThat(listener.outcome().link()).isPresent();
  }

  @Test
  void templateNotSharedStopsTheRunBeforeAnyCopy() {
    slides.accessFailures().failNext(Kind.AccessDenied);

    run("John 8:12");

    assertThat(slides.calls()).containsExactly("checkAccess");
    assertThat(listener.events()).containsExactly("started r1", "skipped r1", "ended STOPPED");
    assertThat(listener.outcome().stopReason()).contains(Kind.AccessDenied);
    assertThat(listener.outcome().notices()).containsExactly(SHARE);
  }

  @Test
  void passageNotFoundFinishesWithNothingMadeAndNoCopy() {
    run("Hezekiah 1:1");

    assertThat(slides.calls()).containsExactly("checkAccess", "read");
    assertThat(listener.events())
        .containsExactly(
            "started r1", "problem r1 We couldn't find 'Hezekiah 1:1'", "ended FINISHED");
    assertThat(listener.outcome().link()).isEmpty();
  }

  @Test
  void anyFailingPieceLeavesTheWholeRowOut() {
    bible.failing("Rom 8:28", Kind.TimedOut);

    run("Ps 23:1; Rom 8:28");

    assertThat(bible.queries()).containsExactly("Ps 23:1", "Rom 8:28");
    assertThat(slides.calls()).doesNotContain("copyTemplate");
    assertThat(listener.events())
        .contains("problem r1 Couldn't get the passage. Try Make slides again.");
  }

  @Test
  void failedCopyIsNeverRetriedAndStopsTheRun() {
    slides.copyFailures().failNext(Kind.ServerBusy);

    run("John 8:12");

    assertThat(slides.calls()).containsExactly("checkAccess", "read", "copyTemplate");
    assertThat(listener.outcome().kind()).isEqualTo(RunOutcome.Kind.STOPPED);
    assertThat(listener.events()).contains("skipped r1");
  }

  @Test
  void rowWriteIsRetriedThenTheRowIsAProblemAndTheCopyStaysInProgress() {
    slides.writeFailures().failAlways(Kind.ServerBusy);

    run("John 8:12");

    assertThat(slides.calls().stream().filter("writeRow"::equals)).hasSize(4);
    assertThat(slides.calls()).doesNotContain("finish", "markFinished");
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.IN_PROGRESS);
    assertThat(listener.outcome().kind()).isEqualTo(RunOutcome.Kind.FINISHED);
    assertThat(listener.outcome().link()).isEmpty();
    assertThat(listener.outcome().notices().getFirst()).contains("incomplete").contains("copy1");
  }

  @Test
  void busyWriteSucceedsOnRetry() {
    slides.writeFailures().failNext(Kind.RateLimited);

    run("John 8:12");

    assertThat(listener.events()).contains("done r1");
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.FINISHED);
  }

  private static final String UNEXPECTED = "Something went wrong. Try Make slides again.";

  private MakeSlidesRun runWith(BibleSource source, SlideWriterPort writer) {
    PassageLayout layout =
        new PassageLayout(
            TextMeasurer.bundled(),
            new LayoutSettings(0, 0, 0, 0, "N/A"),
            new FontMap(Map.of("Century Gothic", TextMeasurer.BUNDLED_FAMILY)));
    return new MakeSlidesRun(
        slides, slides, writer, source, new RetryPolicy(d -> {}, () -> 0), pacer, layout);
  }

  @Test
  void busyClearNotesIsRetriedLikeARowWrite() {
    slides.notesFailures().failNext(Kind.ServerBusy).failNext(Kind.TimedOut);

    run("John 8:12");

    assertThat(slides.calls().stream().filter("clearNotes"::equals)).hasSize(3);
    assertThat(slides.calls().indexOf("writeRow"))
        .isGreaterThan(slides.calls().lastIndexOf("clearNotes"));
    assertThat(listener.events()).containsExactly("started r1", "done r1", "ended FINISHED");
  }

  @Test
  void clearNotesThatKeepsFailingStopsTheRunWithTheCopyInProgress() {
    slides.notesFailures().failAlways(Kind.ServerBusy);

    run("John 8:12");

    assertThat(slides.calls().stream().filter("clearNotes"::equals)).hasSize(4);
    assertThat(slides.calls()).doesNotContain("writeRow", "finish", "markFinished");
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.IN_PROGRESS);
    assertThat(listener.events()).containsExactly("started r1", "skipped r1", "ended STOPPED");
    assertThat(listener.outcome().stopReason()).contains(Kind.ServerBusy);
    assertThat(listener.outcome().link()).isEmpty();
    assertThat(listener.outcome().notices().getLast()).contains("incomplete").contains("copy1");
  }

  @Test
  void clearNotesRowWriteFinishAndMarkFinishedEachUseTheWritePacer() throws Exception {
    for (int i = 0; i < 47; i++) {
      pacer.run(() -> "earlier write");
    }

    run("John 8:12");

    // 47 earlier writes plus clearNotes, writeRow and finish fill the 50; markFinished waits.
    assertThat(waitsAfterCalls).containsExactly("60s after finish");
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.FINISHED);
  }

  @Test
  void anUnexpectedErrorBeforeTheCopyEndsTheRunStoppedAndDoesNotThrow() {
    BibleSource broken =
        new BibleSource() {
          @Override
          public Passage passage(String reference) {
            throw new IllegalStateException("adapter bug with secret-xyz");
          }

          @Override
          public void checkKey(String candidateEsvKey) {}
        };

    assertThatCode(
            () ->
                runWith(broken, slides).run(new RunRequest("t1", ROW, TAG, "John 8:12"), listener))
        .doesNotThrowAnyException();

    assertThat(listener.events()).containsExactly("started r1", "skipped r1", "ended STOPPED");
    assertThat(listener.outcome().stopReason()).contains(Kind.Unexpected);
    assertThat(listener.outcome().notices()).containsExactly(UNEXPECTED);
    assertThat(slides.calls()).doesNotContain("copyTemplate");
  }

  @Test
  void anUnexpectedErrorAfterTheCopyReportsTheIncompleteCopy() {
    SlideWriterPort broken =
        new SlideWriterPort() {
          @Override
          public List<SlideRef> writeRow(SlidesFile target, PlannedRow row) {
            throw new NullPointerException();
          }

          @Override
          public void finish(SlidesFile target, List<SlideRef> orderedSlides) {}

          @Override
          public void markFinished(SlidesFile target) {}

          @Override
          public URI link(SlidesFile target) {
            return slides.link(target);
          }
        };

    runWith(bible, broken).run(new RunRequest("t1", ROW, TAG, "John 8:12"), listener);

    assertThat(listener.events()).containsExactly("started r1", "skipped r1", "ended STOPPED");
    assertThat(listener.outcome().stopReason()).contains(Kind.Unexpected);
    assertThat(listener.outcome().notices().getFirst()).isEqualTo(UNEXPECTED);
    assertThat(listener.outcome().notices().get(1)).contains("incomplete").contains("copy1");
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.IN_PROGRESS);
  }

  /** The fake's writer, except that link throws on its first {@code failures} calls. */
  private SlideWriterPort linkFailing(int failures, int[] linkCalls) {
    return new SlideWriterPort() {
      @Override
      public List<SlideRef> writeRow(SlidesFile target, PlannedRow row)
          throws autoppt.core.ports.PortFailure {
        return slides.writeRow(target, row);
      }

      @Override
      public void finish(SlidesFile target, List<SlideRef> orderedSlides)
          throws autoppt.core.ports.PortFailure {
        slides.finish(target, orderedSlides);
      }

      @Override
      public void markFinished(SlidesFile target) throws autoppt.core.ports.PortFailure {
        slides.markFinished(target);
      }

      @Override
      public URI link(SlidesFile target) {
        linkCalls[0]++;
        if (linkCalls[0] <= failures) {
          throw new IllegalStateException("bad file id");
        }
        return slides.link(target);
      }
    };
  }

  private void assertStoppedBeforeFinishing(int[] linkCalls) {
    assertThat(linkCalls[0]).isEqualTo(1);
    assertThat(slides.calls()).doesNotContain("finish", "markFinished");
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.IN_PROGRESS);
    assertThat(listener.events()).containsExactly("started r1", "skipped r1", "ended STOPPED");
    assertThat(listener.outcome().stopReason()).contains(Kind.Unexpected);
    assertThat(listener.outcome().notices())
        .containsExactly(UNEXPECTED, "The PPT is incomplete and is still in your Google Drive.");
  }

  @Test
  void aLinkThatFailsOnceStopsTheRunBeforeTheCopyIsFinished() {
    int[] linkCalls = {0};

    runWith(bible, linkFailing(1, linkCalls))
        .run(new RunRequest("t1", ROW, TAG, "John 8:12"), listener);

    assertStoppedBeforeFinishing(linkCalls);
  }

  @Test
  void aLinkThatAlwaysFailsIsAskedForOnceAndTheRowStillGetsOneEnd() {
    int[] linkCalls = {0};

    runWith(bible, linkFailing(Integer.MAX_VALUE, linkCalls))
        .run(new RunRequest("t1", ROW, TAG, "John 8:12"), listener);

    assertStoppedBeforeFinishing(linkCalls);
  }

  @Test
  void anErrorAfterTheCopyIsMarkedFinishedStillEndsFinishedWithItsLink() {
    RecordingRunListener throwingOnDone =
        new RecordingRunListener() {
          @Override
          public synchronized void rowDone(RowId row) {
            super.rowDone(row);
            throw new IllegalStateException("screen bug");
          }
        };

    runWith(bible, slides).run(new RunRequest("t1", ROW, TAG, "John 8:12"), throwingOnDone);

    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.FINISHED);
    assertThat(throwingOnDone.events()).containsExactly("started r1", "done r1", "ended FINISHED");
    assertThat(throwingOnDone.outcome().link()).isPresent();
  }

  private static final String NEW_SETUP_FILE = "Ask the developer for a new setup file.";

  @Test
  void aGoogleKeyRejectedFromTheRowWriteStopsTheRunInsteadOfMakingTheRowAProblem() {
    slides.writeFailures().failNext(Kind.KeyRejected);

    run("John 8:12");

    assertThat(slides.calls().stream().filter("writeRow"::equals)).hasSize(1);
    assertThat(slides.calls()).doesNotContain("finish", "markFinished");
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.IN_PROGRESS);
    assertThat(listener.events()).containsExactly("started r1", "skipped r1", "ended STOPPED");
    assertThat(listener.outcome().stopReason()).contains(Kind.KeyRejected);
    assertThat(listener.outcome().link()).isEmpty();
    assertThat(listener.outcome().notices().getFirst()).isEqualTo(NEW_SETUP_FILE);
    assertThat(listener.outcome().notices().getLast()).contains("incomplete").contains("copy1");
  }

  @Test
  void aGoogleKeyRejectedFromEveryOtherGoogleCallStopsTheRunWithTheNewSetupFileNotice() {
    List<java.util.function.Function<FakeGoogleSlides, autoppt.core.fakes.FailureScript>> calls =
        List.of(
            FakeGoogleSlides::accessFailures,
            FakeGoogleSlides::readFailures,
            FakeGoogleSlides::copyFailures,
            FakeGoogleSlides::notesFailures,
            FakeGoogleSlides::finishFailures,
            FakeGoogleSlides::markFailures);
    for (var failing : calls) {
      FakeGoogleSlides google = new FakeGoogleSlides(template());
      failing.apply(google).failNext(Kind.KeyRejected);
      RecordingRunListener events = new RecordingRunListener();
      PassageLayout layout =
          new PassageLayout(
              TextMeasurer.bundled(),
              new LayoutSettings(0, 0, 0, 0, "N/A"),
              new FontMap(Map.of("Century Gothic", TextMeasurer.BUNDLED_FAMILY)));

      new MakeSlidesRun(
              google, google, google, bible, new RetryPolicy(d -> {}, () -> 0), pacer, layout)
          .run(new RunRequest("t1", ROW, TAG, "John 8:12"), events);

      String failedCall = google.calls().getLast();
      assertThat(events.events())
          .as(failedCall)
          .containsExactly("started r1", "skipped r1", "ended STOPPED");
      assertThat(events.outcome().stopReason()).as(failedCall).contains(Kind.KeyRejected);
      assertThat(events.outcome().notices().getFirst()).as(failedCall).isEqualTo(NEW_SETUP_FILE);
      assertThat(google.calls().stream().filter(failedCall::equals)).as(failedCall).hasSize(1);
      assertThat(google.copyState()).as(failedCall).isNotEqualTo(SlidesFile.State.FINISHED);
    }
  }

  @Test
  void anEsvKeyRejectedStaysARowProblemAndTheRunFinishes() {
    bible.failing("John 8:12", Kind.KeyRejected);

    run("John 8:12");

    assertThat(slides.calls()).containsExactly("checkAccess", "read");
    assertThat(listener.events())
        .containsExactly("started r1", "problem r1 " + NEW_SETUP_FILE, "ended FINISHED");
    assertThat(listener.outcome().stopReason()).isEmpty();
  }

  @Test
  void expiredSignInAndLostConnectionStopTheRun() {
    slides.readFailures().failNext(Kind.SignInExpired);
    run("John 8:12");
    assertThat(listener.outcome().stopReason()).contains(Kind.SignInExpired);

    bible.failing("Ps 23:1", Kind.ConnectionLost);
    run("Ps 23:1");
    assertThat(listener.outcome().stopReason()).contains(Kind.ConnectionLost);
    // AC15.3.3: the run reports the lost connection in these words, not a generic error.
    assertThat(listener.outcome().notices()).containsExactly("The internet connection was lost");
    assertThat(slides.calls()).doesNotContain("copyTemplate");
  }
}
