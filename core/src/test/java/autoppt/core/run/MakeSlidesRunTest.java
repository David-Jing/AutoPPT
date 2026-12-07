package autoppt.core.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import autoppt.core.config.FontMap;
import autoppt.core.config.LayoutSettings;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.fakes.RecordingRunListener;
import autoppt.core.layout.LayoutException;
import autoppt.core.layout.PassageLayout;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.log.Redactor;
import autoppt.core.log.RedactorHolder;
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
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.testing.U2;
import autoppt.core.time.RetryOnce;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@U2
class MakeSlidesRunTest {

  private static final String TAG = "autoppt:title-text 2";
  private static final RowId ROW = new RowId("r1");

  /** The all-or-nothing message for any failure after the copy (changed 2026-12-06). */
  private static final String COULD_NOT_MAKE =
      "Couldn't make the slides. Try again. If it keeps happening, contact the developer.";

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
        new MakeSlidesRun(slides, slides, slides, bible, new RetryOnce(d -> {}), layout);
    run.run(new RunRequest("t1", ROW, TAG, field), listener);
  }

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
  void aRowWriteThatKeepsFailingStopsTheRunAndMovesTheCopyToTheTrash() {
    slides.writeFailures().failAlways(Kind.ServerBusy);

    run("John 8:12");

    assertThat(slides.calls().stream().filter("writeRow"::equals)).hasSize(2);
    assertThat(slides.calls()).doesNotContain("finish", "markFinished");
    assertThat(slides.trashed()).containsExactly("copy1");
    assertMadeNothing(listener, Kind.ServerBusy);
  }

  /** The run stopped after the copy: the generic message with Try again, no link, row skipped. */
  private static void assertMadeNothing(RecordingRunListener events, Kind kind) {
    assertThat(events.events()).containsExactly("started r1", "skipped r1", "ended STOPPED");
    assertThat(events.outcome().stopReason()).contains(kind);
    assertThat(events.outcome().link()).isEmpty();
    assertThat(events.outcome().notices()).containsExactly(COULD_NOT_MAKE);
    assertThat(events.outcome().tryAgain()).isTrue();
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
    return new MakeSlidesRun(slides, slides, writer, source, new RetryOnce(d -> {}), layout);
  }

  @Test
  void busyClearNotesIsRetriedOnceLikeARowWrite() {
    slides.notesFailures().failNext(Kind.ServerBusy);

    run("John 8:12");

    assertThat(slides.calls().stream().filter("clearNotes"::equals)).hasSize(2);
    assertThat(slides.calls().indexOf("writeRow"))
        .isGreaterThan(slides.calls().lastIndexOf("clearNotes"));
    assertThat(listener.events()).containsExactly("started r1", "done r1", "ended FINISHED");
  }

  @Test
  void clearNotesThatKeepsFailingStopsTheRunAndMovesTheCopyToTheTrash() {
    slides.notesFailures().failAlways(Kind.ServerBusy);

    run("John 8:12");

    assertThat(slides.calls().stream().filter("clearNotes"::equals)).hasSize(2);
    assertThat(slides.calls()).doesNotContain("writeRow", "finish", "markFinished");
    assertThat(slides.trashed()).containsExactly("copy1");
    assertMadeNothing(listener, Kind.ServerBusy);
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
  void anUnexpectedErrorAfterTheCopyStopsTheRunAndMovesTheCopyToTheTrash() {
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

    assertThat(slides.trashed()).containsExactly("copy1");
    assertMadeNothing(listener, Kind.Unexpected);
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
    assertThat(slides.trashed()).containsExactly("copy1");
    assertMadeNothing(listener, Kind.Unexpected);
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
  void aGoogleKeyRejectedFromTheRowWriteStopsTheRunAndMovesTheCopyToTheTrash() {
    slides.writeFailures().failNext(Kind.KeyRejected);

    run("John 8:12");

    assertThat(slides.calls().stream().filter("writeRow"::equals)).hasSize(1);
    assertThat(slides.calls()).doesNotContain("finish", "markFinished");
    assertThat(slides.trashed()).containsExactly("copy1");
    assertMadeNothing(listener, Kind.KeyRejected);
  }

  @Test
  void aGoogleKeyRejectedBeforeTheCopyGivesTheNewSetupFileNoticeAndAfterItTheGenericOne() {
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

      new MakeSlidesRun(google, google, google, bible, new RetryOnce(d -> {}), layout)
          .run(new RunRequest("t1", ROW, TAG, "John 8:12"), events);

      List<String> made = google.calls();
      String failedCall =
          made.getLast().equals("trashCopy") ? made.get(made.size() - 2) : made.getLast();
      assertThat(events.events())
          .as(failedCall)
          .containsExactly("started r1", "skipped r1", "ended STOPPED");
      assertThat(events.outcome().stopReason()).as(failedCall).contains(Kind.KeyRejected);
      assertThat(google.calls().stream().filter(failedCall::equals)).as(failedCall).hasSize(1);
      assertThat(google.copyState()).as(failedCall).isNotEqualTo(SlidesFile.State.FINISHED);
      assertThat(events.outcome().tryAgain()).as(failedCall).isTrue();
      if (List.of("checkAccess", "read", "copyTemplate").contains(failedCall)) {
        // Before the copy: the message as before, now with Try again (changed 2026-12-06).
        assertThat(events.outcome().notices()).as(failedCall).containsExactly(NEW_SETUP_FILE);
        assertThat(google.trashed()).as(failedCall).isEmpty();
      } else {
        assertThat(events.outcome().notices()).as(failedCall).containsExactly(COULD_NOT_MAKE);
        assertThat(google.trashed()).as(failedCall).containsExactly("copy1");
      }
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
    assertThat(listener.outcome().tryAgain()).isTrue();
  }

  // All or nothing after the copy (functional-spec SM4, changed 2026-12-06, the developer's
  // decisions): the exceptions are a lost connection and an expired sign-in.

  @Test
  void aLostConnectionAfterTheCopyKeepsItsMessageAndLeavesTheCopyInProgress() {
    slides.writeFailures().failNext(Kind.ConnectionLost);

    run("John 8:12");

    assertThat(slides.calls()).doesNotContain("trashCopy");
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.IN_PROGRESS);
    assertThat(listener.events()).containsExactly("started r1", "skipped r1", "ended STOPPED");
    assertThat(listener.outcome().stopReason()).contains(Kind.ConnectionLost);
    assertThat(listener.outcome().notices()).containsExactly("The internet connection was lost");
    assertThat(listener.outcome().tryAgain()).isFalse();
  }

  @Test
  void anExpiredSignInAfterTheCopyKeepsItsMessageAndStillMovesTheCopyToTheTrash() {
    slides.finishFailures().failNext(Kind.SignInExpired);

    run("John 8:12");

    assertThat(slides.trashed()).containsExactly("copy1");
    assertThat(listener.outcome().stopReason()).contains(Kind.SignInExpired);
    assertThat(listener.outcome().notices())
        .containsExactly("\u26a0 Please sign in with Google again.");
    assertThat(listener.outcome().tryAgain()).isFalse();
  }

  @Test
  void aTrashThatFailsAddsNothingToTheMessage() {
    slides.markFailures().failNext(Kind.ServerBusy);
    slides.trashFailures().failNext(Kind.ServerBusy);

    run("John 8:12");

    assertThat(slides.calls()).endsWith("markFinished", "trashCopy");
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.IN_PROGRESS);
    assertMadeNothing(listener, Kind.ServerBusy);
  }

  @Test
  void aTextPlaceholderWithNoFontIsARowProblemWithThePlainMessageAndNoCopy() {
    BoxSize box = new BoxSize(800, 400, 28);
    TemplateInfo noFont =
        new TemplateInfo(
            "t1",
            List.of(
                new TemplateSlide(
                    "s2",
                    List.of(TAG),
                    List.of(new Placeholder("{Text}", Optional.of(box), Optional.empty())),
                    Set.of())),
            List.of(),
            List.of());
    FakeGoogleSlides google = new FakeGoogleSlides(noFont);
    PassageLayout layout =
        new PassageLayout(
            TextMeasurer.bundled(),
            new LayoutSettings(0, 0, 0, 0, "N/A"),
            new FontMap(Map.of("Century Gothic", TextMeasurer.BUNDLED_FAMILY)));

    new MakeSlidesRun(google, google, google, bible, new RetryOnce(d -> {}), layout)
        .run(new RunRequest("t1", ROW, TAG, "John 8:12"), listener);

    assertThat(google.calls()).containsExactly("checkAccess", "read");
    assertThat(listener.events())
        .containsExactly(
            "started r1",
            "problem r1 Couldn't measure the slide. Ask the developer.",
            "ended FINISHED");
  }

  @Test
  void theLayoutLogLineNamesTheRowTheTypedReferenceTheReasonCodeAndTheTemplateDetail() {
    RunRequest request = new RunRequest("t1", ROW, TAG, "John 8:12");
    for (LayoutException.Reason reason : LayoutException.Reason.values()) {
      assertThat(MakeSlidesRun.layoutLog(request, new LayoutException(reason, "")))
          .isEqualTo(
              "run layout cannot-measure row=\"r1\" ref=\"John 8:12\" reason=" + reason.name());
    }
    assertThat(
            MakeSlidesRun.layoutLog(
                request,
                new LayoutException(LayoutException.Reason.FONT_FAMILY_UNKNOWN, "family=Arial")))
        .isEqualTo(
            "run layout cannot-measure row=\"r1\" ref=\"John 8:12\" reason=FONT_FAMILY_UNKNOWN"
                + " family=Arial");
    // The plain message goes on the row's problem line, so the layout line does not repeat it.
    assertThat(
            MakeSlidesRun.layoutLog(
                request, new LayoutException(LayoutException.Reason.BOX_SIZE_MISSING, "")))
        .doesNotContain("Couldn't");
  }

  // Log lines (FR15.4 as changed 2026-12-05): the reference the user typed may be logged; the
  // passage text the service returned never; secrets never.

  private static final String VERSE_TEXT = "UNIQUE-VERSE-TEXT-q7w9 light of life";
  private static final String SECOND_VERSE_TEXT = "UNIQUE-VERSE-TEXT-z3x5 my shepherd";
  private static final String SECRET = "esv-secret-4711";

  private final List<String> lines = new ArrayList<>();

  @AfterEach
  void clearRedactor() {
    RedactorHolder.clearForTests();
  }

  /** Runs one row with its log lines kept as {@code "LEVEL line"}. */
  private void loggedRun(BibleSource source, SlideWriterPort writer, String field) {
    PassageLayout layout =
        new PassageLayout(
            TextMeasurer.bundled(),
            new LayoutSettings(0, 0, 0, 0, "N/A"),
            new FontMap(Map.of("Century Gothic", TextMeasurer.BUNDLED_FAMILY)));
    new MakeSlidesRun(
            slides,
            slides,
            writer,
            source,
            new RetryOnce(d -> {}),
            layout,
            (level, line) -> lines.add(level + " " + line))
        .run(new RunRequest("t1", ROW, TAG, field), listener);
  }

  private FakeBibleSource uniqueVerses() {
    return new FakeBibleSource()
        .with(new Passage("John 8:12", "John 8:12", List.of(new Verse(12, VERSE_TEXT))))
        .with(new Passage("Ps 23:1", "Psalm 23:1", List.of(new Verse(1, SECOND_VERSE_TEXT))));
  }

  private void assertNoPassageTextOrSecret() {
    assertThat(lines).isNotEmpty();
    for (String line : lines) {
      assertThat(line)
          .doesNotContain(VERSE_TEXT, SECOND_VERSE_TEXT, "UNIQUE-VERSE", "light of life", SECRET);
    }
  }

  @Test
  void aNotFoundRowLogsTheTypedReferenceItsKindCodeAndThePlainReason() {
    BibleSource noText =
        new BibleSource() {
          @Override
          public Passage passage(String reference) throws PortFailure {
            throw new PortFailure(Kind.NotFound, "ESV_PASSAGE_NO_TEXT");
          }

          @Override
          public void checkKey(String candidateEsvKey) {}
        };

    loggedRun(noText, slides, "Jhon 3:16");

    assertThat(lines)
        .containsExactly(
            "INFO run start rows=1 template=t1",
            "INFO run row start row=\"r1\" ref=\"Jhon 3:16\"",
            "INFO run passage row=\"r1\" ref=\"Jhon 3:16\" code=ESV_PASSAGE_NO_TEXT kind=NotFound",
            "WARN run problem row=\"r1\" ref=\"Jhon 3:16\" kind=NotFound code=ESV_PASSAGE_NO_TEXT"
                + " reason=\"We couldn't find 'Jhon 3:16'\"",
            "INFO run end outcome=FINISHED how=nothing made");
  }

  @Test
  void aPassageTheServiceReturnedOnlyPartOfIsAProblemWithTheTooLargeReason() {
    BibleSource partial =
        new BibleSource() {
          @Override
          public Passage passage(String reference) throws PortFailure {
            throw new PortFailure(Kind.TooLarge, "ESV_PASSAGE_PARTIAL");
          }

          @Override
          public void checkKey(String candidateEsvKey) {}
        };

    loggedRun(partial, slides, "Psalms 1-100");

    assertThat(lines)
        .contains(
            "WARN run problem row=\"r1\" ref=\"Psalms 1-100\" kind=TooLarge code=ESV_PASSAGE_PARTIAL"
                + " reason=\"This passage is too long for one request. Choose a shorter passage.\"",
            "INFO run end outcome=FINISHED how=nothing made");
  }

  @Test
  void aRowIdHoldingLineBreaksIsLoggedAsOneQuotedValueOnOneLine() {
    RowId forged = new RowId("r1\nrun end outcome=FINISHED\r\u2028\u2029x\"y");
    RunRequest request = new RunRequest("t1", forged, TAG, "John 8:12");

    assertThat(MakeSlidesRun.rowRef(request))
        .isEqualTo("row=\"r1run end outcome=FINISHEDx\\\"y\" ref=\"John 8:12\"");
    assertThat(MakeSlidesRun.passageLog(forged, "John 8:12"))
        .isEqualTo("run passage row=\"r1run end outcome=FINISHEDx\\\"y\" ref=\"John 8:12\"");

    new MakeSlidesRun(
            slides,
            slides,
            slides,
            uniqueVerses(),
            new RetryOnce(d -> {}),
            new PassageLayout(
                TextMeasurer.bundled(),
                new LayoutSettings(0, 0, 0, 0, "N/A"),
                new FontMap(Map.of("Century Gothic", TextMeasurer.BUNDLED_FAMILY))),
            (level, line) -> lines.add(level + " " + line))
        .run(request, listener);

    assertThat(lines).hasSize(7);
    for (String line : lines) {
      assertThat(line).doesNotContain("\n", "\r", "\u2028", "\u2029");
    }
    assertThat(lines).filteredOn(line -> line.contains("row=")).hasSize(5);
    assertThat(lines).last().isEqualTo("INFO run end outcome=FINISHED how=finished");
  }

  @Test
  void aRowThatIsMadeLogsEachStepWithItsReferenceAndNeverThePassageText() {
    loggedRun(uniqueVerses(), slides, "John 8:12; Ps 23:1");

    assertThat(lines).hasSize(8);
    assertThat(lines.get(0)).isEqualTo("INFO run start rows=1 template=t1");
    assertThat(lines.get(1)).isEqualTo("INFO run row start row=\"r1\" ref=\"John 8:12; Ps 23:1\"");
    assertThat(lines.get(2)).isEqualTo("INFO run passage row=\"r1\" ref=\"John 8:12\" ok");
    assertThat(lines.get(3)).isEqualTo("INFO run passage row=\"r1\" ref=\"Ps 23:1\" ok");
    assertThat(lines.get(4))
        .matches("INFO run layout row=\"r1\" ref=\"John 8:12; Ps 23:1\" slides=\\d+");
    assertThat(lines.get(5))
        .matches("INFO run write row=\"r1\" ref=\"John 8:12; Ps 23:1\" slides=\\d+");
    assertThat(lines.get(6)).isEqualTo("INFO run row done row=\"r1\" ref=\"John 8:12; Ps 23:1\"");
    assertThat(lines.get(7)).isEqualTo("INFO run end outcome=FINISHED how=finished");
    assertNoPassageTextOrSecret();
  }

  @Test
  void aSecretTypedIntoTheReferenceIsRemovedFromEveryLine() {
    Redactor redactor = new Redactor();
    redactor.register(SECRET);
    RedactorHolder.set(redactor);

    loggedRun(uniqueVerses(), slides, "John 8:12 " + SECRET);

    assertThat(lines).contains("INFO run row start row=\"r1\" ref=\"John 8:12 [removed]\"");
    assertThat(lines)
        .anySatisfy(
            line ->
                assertThat(line)
                    .startsWith("WARN run problem row=\"r1\" ref=\"John 8:12 [removed]\"")
                    .endsWith("reason=\"We couldn't find 'John 8:12 [removed]'\""));
    assertNoPassageTextOrSecret();
  }

  @Test
  void aFailedWriteLogsTheWriteTheTrashAndTheStop() {
    slides.writeFailures().failAlways(Kind.ServerBusy);

    loggedRun(uniqueVerses(), slides, "John 8:12");

    assertThat(lines)
        .contains(
            "WARN run write row=\"r1\" ref=\"John 8:12\" code=ServerBusy kind=ServerBusy",
            "INFO run copy trashed",
            "INFO run row skipped row=\"r1\" ref=\"John 8:12\" kind=ServerBusy",
            "INFO run end outcome=STOPPED how=stopped ServerBusy");
    assertNoPassageTextOrSecret();
  }

  @Test
  void aSkippedRowLogsTheRowTheReferenceAndTheStopKind() {
    slides.accessFailures().failNext(Kind.AccessDenied);

    loggedRun(uniqueVerses(), slides, "John 8:12");

    assertThat(lines)
        .containsExactly(
            "INFO run start rows=1 template=t1",
            "INFO run row start row=\"r1\" ref=\"John 8:12\"",
            "WARN run template code=AccessDenied kind=AccessDenied",
            "INFO run row skipped row=\"r1\" ref=\"John 8:12\" kind=AccessDenied",
            "INFO run end outcome=STOPPED how=stopped AccessDenied");
  }

  @Test
  void aLayoutProblemLogsTheReasonCodeAndThePlainReason() {
    TemplateInfo noTag = new TemplateInfo("t1", List.of(), List.of(), List.of());
    FakeGoogleSlides google = new FakeGoogleSlides(noTag);
    PassageLayout layout =
        new PassageLayout(
            TextMeasurer.bundled(),
            new LayoutSettings(0, 0, 0, 0, "N/A"),
            new FontMap(Map.of("Century Gothic", TextMeasurer.BUNDLED_FAMILY)));

    new MakeSlidesRun(
            google,
            google,
            google,
            uniqueVerses(),
            new RetryOnce(d -> {}),
            layout,
            (level, line) -> lines.add(level + " " + line))
        .run(new RunRequest("t1", ROW, TAG, "John 8:12"), listener);

    assertThat(lines)
        .contains(
            "WARN run layout cannot-measure row=\"r1\" ref=\"John 8:12\" reason=TAG_MISSING"
                + " tag=autoppt:title-text 2",
            "WARN run problem row=\"r1\" ref=\"John 8:12\" kind=Layout code=TAG_MISSING"
                + " reason=\"Couldn't measure the slide. Ask the developer.\"");
    assertNoPassageTextOrSecret();
  }

  @Test
  void anUnexpectedErrorHoldingPassageTextLeavesItOutOfEveryLine() {
    SlideWriterPort broken =
        new SlideWriterPort() {
          @Override
          public List<SlideRef> writeRow(SlidesFile target, PlannedRow row) {
            throw new IllegalStateException("bad row " + VERSE_TEXT);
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

    loggedRun(uniqueVerses(), broken, "John 8:12");

    assertThat(lines).contains("INFO run row skipped row=\"r1\" ref=\"John 8:12\" kind=Unexpected");
    assertThat(lines).anySatisfy(line -> assertThat(line).startsWith("ERROR run unexpected"));
    assertNoPassageTextOrSecret();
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

  // Message fixes (Changed 2026-12-06, overrides item 21).

  @Test
  void aTimeoutWhileReadingTheTemplateIsTheCouldNotMakeMessageWithTryAgain() {
    slides.readFailures().failNext(Kind.TimedOut);

    run("John 8:12");

    assertThat(listener.outcome().notices()).containsExactly(COULD_NOT_MAKE);
    assertThat(listener.outcome().tryAgain()).isTrue();
    assertThat(listener.outcome().stopReason()).contains(Kind.TimedOut);
    assertThat(slides.calls()).doesNotContain("copyTemplate");
  }

  @Test
  void aTimeoutWhileCheckingAccessIsTheSameAndAnUnsharedTemplateStillSaysShare() {
    slides.accessFailures().failNext(Kind.TimedOut);
    run("John 8:12");
    assertThat(listener.outcome().notices()).containsExactly(COULD_NOT_MAKE);
    assertThat(listener.outcome().tryAgain()).isTrue();

    slides.accessFailures().failNext(Kind.AccessDenied);
    run("John 8:12");
    assertThat(listener.outcome().notices()).containsExactly(SHARE);
    assertThat(listener.outcome().tryAgain()).isFalse();
  }

  @Test
  void aFullDriveAfterTheCopyShowsTheDriveFullMessageAndStillTrashesTheCopy() {
    slides.writeFailures().failNext(Kind.DriveFull);

    run("John 8:12");

    assertThat(listener.outcome().notices()).containsExactly("Your Google Drive is full");
    assertThat(listener.outcome().tryAgain()).isFalse();
    assertThat(listener.outcome().stopReason()).contains(Kind.DriveFull);
    assertThat(slides.trashed()).containsExactly("copy1");
    assertThat(listener.outcome().link()).isEmpty();
  }

  @Test
  void aTimeoutDuringTheCopyKeepsItsOwnMessage() {
    slides.copyFailures().failNext(Kind.TimedOut);

    run("John 8:12");

    assertThat(listener.outcome().notices())
        .containsExactly("Couldn't make a copy of the slide template. Try Make slides again.");
    assertThat(slides.trashed()).isEmpty();
  }
}
