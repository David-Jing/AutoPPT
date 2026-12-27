package autoppt.core.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import autoppt.core.config.AppConfig;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.config.FontMap;
import autoppt.core.config.FontMetrics;
import autoppt.core.config.LayoutSettings;
import autoppt.core.config.Preset;
import autoppt.core.config.SlideType;
import autoppt.core.dates.ServiceDate;
import autoppt.core.dates.ServiceDates;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.fakes.FakeSlidesCleaner;
import autoppt.core.fakes.RecordingRunListener;
import autoppt.core.layout.HymnLayout;
import autoppt.core.layout.PassageLayout;
import autoppt.core.layout.SimpleSlideLayout;
import autoppt.core.layout.TextBlockLayout;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.log.Redactor;
import autoppt.core.log.RedactorHolder;
import autoppt.core.model.BoxSize;
import autoppt.core.model.DriveFile;
import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBackground;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.Passage;
import autoppt.core.model.Placeholder;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.RowId;
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.SlideRef;
import autoppt.core.model.SlidesFile;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.model.Verse;
import autoppt.core.model.VerseRange;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.ports.SlidesCleanerPort;
import autoppt.core.run.RunRequest.Row;
import autoppt.core.service.ServiceBuilder;
import autoppt.core.testing.U2;
import autoppt.core.time.MonotonicClock;
import autoppt.core.time.RetryOnce;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

@U2
class MakeSlidesRunTest {

  private static final String TAG = "autoppt:title-text 2";
  private static final RowId ROW = new RowId("r1");
  private static final String PASSAGE_TYPE = "bible-passage";

  /** Sunday 20 September 2026. */
  private static final ServiceDate DATE =
      new ServiceDate(
          LocalDate.of(2026, 9, 20),
          LocalDate.of(2026, 9, 27),
          ServiceDates.text(LocalDate.of(2026, 9, 20)));

  /** The all-or-nothing message for any failure after the copy (changed 2026-12-06). */
  private static final String COULD_NOT_MAKE =
      "Couldn't make the slides. Try again. If it keeps happening, contact the developer.";

  private static final String SHARE =
      "Ask the developer to share the slide template with your Google account and allow copying.";

  private static final String SETTING_MISSING =
      "A setting is missing from the shared library. Ask the developer.";

  /** Every layout value a slide type needs; no value has a fallback (U3 plan Step 3). */
  private static final LayoutSettings LAYOUT_VALUES =
      new LayoutSettings(
          Optional.of(0.0),
          Optional.of(0.0),
          Optional.of(0.0),
          Optional.of(0.0),
          Optional.of(0.0),
          Optional.of(18.0),
          Optional.of(0.0),
          Optional.of(0.65),
          // Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33.
          Optional.of(2.0),
          Optional.of(1.0),
          Optional.of(0.4),
          Optional.of(0.8),
          Optional.of("N/A"));

  private static final FontMap FONTS =
      new FontMap(
          Map.of("Century Gothic", TextMeasurer.BUNDLED_FAMILY),
          Map.of("Century Gothic", new FontMetrics(Optional.of(1.23), Optional.of(1.0))));

  private static SlideType type(String key, String tag, String kind) {
    return new SlideType(
        key,
        Optional.of(key),
        List.of(tag),
        kind,
        Optional.empty(),
        Optional.empty(),
        OptionalInt.of(40),
        OptionalDouble.of(0.8),
        Optional.empty(),
        Optional.empty());
  }

  /**
   * The sermon type: the header on title-text 13, then the passage on {@code passageTag} (Added
   * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3).
   */
  private static SlideType sermon(String passageTag) {
    return new SlideType(
        "sermon",
        Optional.of("Sermon"),
        List.of("autoppt:title-text 13"),
        "sermon",
        Optional.of("sermon"),
        Optional.empty(),
        OptionalInt.of(120),
        OptionalDouble.of(0.8),
        Optional.empty(),
        Optional.of(passageTag));
  }

  /** One slide type of each layout kind (contract C7). */
  private static final List<SlideType> TYPES =
      List.of(
          type(PASSAGE_TYPE, TAG, "passage"),
          type("call-to-worship", "autoppt:title-text 4", "reference-passage"),
          sermon("autoppt:title-text 4"),
          type("hymn", "autoppt:hymn-background", "hymn"),
          type("announcements", "autoppt:title-text 3", "text-blocks"),
          type("spiritual-wisdom", "autoppt:title-text 5", "quote"),
          type("worship-header", "autoppt:title-text 1", "header"),
          type("chinese-monthly-scripture", "autoppt:title-text 9", "title-only"),
          type("next-week-schedule", "autoppt:schedule", "schedule"),
          type("creed", "autoppt:static creed 1", "static"));

  private static ConfigurationSnapshot config(LayoutSettings layout, List<SlideType> types) {
    // Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: pptName.
    return config(layout, types, Optional.of("Sunday Worship {date}"));
  }

  private static ConfigurationSnapshot config(
      LayoutSettings layout, List<SlideType> types, Optional<String> pptName) {
    return new ConfigurationSnapshot(
        new AppConfig(List.of(), pptName), types, new Preset(List.of(), List.of()), layout, FONTS);
  }

  private static final ConfigurationSnapshot CONFIG = config(LAYOUT_VALUES, TYPES);

  private final FakeGoogleSlides slides = new FakeGoogleSlides(template());
  private final FakeBibleSource bible =
      new FakeBibleSource()
          .with(
              new Passage(
                  "John 8:12",
                  "John 8:12",
                  List.of(new VerseRange(43008012, 43008012)),
                  List.of(new Verse(8, 12, "I am the light"))))
          .with(
              new Passage(
                  "Ps 23:1",
                  "Psalm 23:1",
                  List.of(new VerseRange(19023001, 19023001)),
                  List.of(new Verse(23, 1, "The Lord"))));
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

  private static MakeSlidesRun newRun(
      FakeGoogleSlides google,
      BibleSource source,
      SlideWriterPort writer,
      ConfigurationSnapshot config,
      BiConsumer<Level, String> log) {
    return newRun(google, source, writer, config, log, () -> 0L);
  }

  private static MakeSlidesRun newRun(
      FakeGoogleSlides google,
      BibleSource source,
      SlideWriterPort writer,
      ConfigurationSnapshot config,
      BiConsumer<Level, String> log,
      MonotonicClock clock) {
    return newRun(google, source, writer, config, log, clock, new FakeSlidesCleaner());
  }

  private static MakeSlidesRun newRun(
      FakeGoogleSlides google,
      BibleSource source,
      SlideWriterPort writer,
      ConfigurationSnapshot config,
      BiConsumer<Level, String> log,
      MonotonicClock clock,
      SlidesCleanerPort cleaner) {
    TextMeasurer measurer = TextMeasurer.bundled();
    return new MakeSlidesRun(
        google,
        google,
        writer,
        source,
        new RetryOnce(d -> {}),
        config,
        new PassageLayout(measurer, config.layout(), config.fonts()),
        new HymnLayout(measurer, config.layout(), config.fonts(), new Random(1)),
        new TextBlockLayout(measurer, config.layout(), config.fonts()),
        new SimpleSlideLayout(measurer, config.layout(), config.fonts()),
        cleaner,
        clock,
        log);
  }

  private static RunRequest request(String field) {
    return request(Row.passage(ROW, PASSAGE_TYPE, "", field));
  }

  /** A request with "Delete last week's slides when I make new ones" on, its default (C9). */
  private static RunRequest request(Row... rows) {
    return new RunRequest("t1", DATE, List.of(rows), true);
  }

  private void run(String field) {
    newRun(slides, bible, slides, CONFIG, (level, line) -> {}).run(request(field), listener);
  }

  private MakeSlidesRun runWith(BibleSource source, SlideWriterPort writer) {
    return newRun(slides, source, writer, CONFIG, (level, line) -> {});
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

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27. */
  @Test
  void theCopyIsNamedFromThePptNamePatternAndTheServiceDate() {
    run("John 8:12");

    assertThat(slides.copiedName()).contains("Sunday Worship 2026-09-20");
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27. */
  @Test
  void aMissingPptNameStopsTheRunBeforeAnyCopyAndLogsAppYamlAndTheKey() {
    newRun(slides, bible, slides, config(LAYOUT_VALUES, TYPES, Optional.empty()), this::keep)
        .run(request("John 8:12"), listener);

    assertThat(bible.queries()).isEmpty();
    assertThat(slides.calls()).containsExactly("checkAccess", "read");
    assertThat(slides.copiedName()).isEmpty();
    assertThat(listener.events()).containsExactly("skipped r1", "ended STOPPED");
    assertThat(listener.outcome().notices()).containsExactly(SETTING_MISSING);
    assertThat(lines)
        .contains("WARN run setting missing file=config/app.yaml type=\"\" key=\"pptName\"");
  }

  @Test
  void templateNotSharedStopsTheRunBeforeAnyCopy() {
    slides.accessFailures().failNext(Kind.AccessDenied);

    run("John 8:12");

    assertThat(slides.calls()).containsExactly("checkAccess");
    assertThat(listener.events()).containsExactly("skipped r1", "ended STOPPED");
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
    assertThat(events.events()).doesNotContain("done r1").endsWith("skipped r1", "ended STOPPED");
    assertThat(events.outcome().stopReason()).contains(kind);
    assertThat(events.outcome().link()).isEmpty();
    assertThat(events.outcome().notices()).containsExactly(COULD_NOT_MAKE, TRASHED);
    assertThat(events.outcome().tryAgain()).isTrue();
  }

  // The Trash line, the support facts, the time line and one run at a time (R19, R21, R23, R26,
  // D6; Changed 2026-12-25, u4-service-builder code-generation, Step 4).

  private static final String TRASHED = "The unfinished PPT was moved to the Trash.";

  @Test
  void aStopAfterTheCopyWhoseTrashWorkedSaysSoAfterTheStopsMessage() {
    slides.writeFailures().failAlways(Kind.SignInExpired);

    run("John 8:12");

    assertThat(slides.trashed()).containsExactly("copy1");
    assertThat(listener.outcome().notices())
        .containsExactly("\u26a0 Please sign in with Google again.", TRASHED);
  }

  @Test
  void aStopAfterTheCopyWhoseTrashFailedSaysNothingMore() {
    slides.writeFailures().failAlways(Kind.ServerBusy);
    slides.trashFailures().failNext(Kind.ServerBusy);

    run("John 8:12");

    assertThat(listener.outcome().notices()).containsExactly(COULD_NOT_MAKE);
  }

  @Test
  void aLostConnectionAfterTheCopyLeavesItAndSaysNothingAboutTheTrash() {
    slides.writeFailures().failAlways(Kind.ConnectionLost);

    run("John 8:12");

    assertThat(slides.trashed()).isEmpty();
    assertThat(listener.outcome().notices()).containsExactly("The internet connection was lost");
  }

  @Test
  void aStoppedRunCarriesTheSupportFactsOfThePortFailureAndTheRowBeingWritten() {
    slides.writeFailures().failAlways(Kind.ServerBusy);

    run("Ps 23:1");

    assertThat(listener.outcome().support())
        .contains(
            new SupportFacts(
                "ServerBusy",
                PortFailure.class.getName(),
                Optional.of(ROW),
                Optional.of("Psalm 23:1")));
  }

  @Test
  void anUnexpectedErrorGivesTheUnexpectedCodeAndTheClassNameButNoMessage() {
    SlideWriterPort throwing =
        new SlideWriterPort() {
          @Override
          public List<SlideRef> writeRow(SlidesFile target, PlannedRow row) {
            throw new IllegalStateException("secret detail");
          }

          @Override
          public void finish(SlidesFile target, List<SlideRef> orderedSlides) {}

          @Override
          public void markFinished(SlidesFile target) {}

          @Override
          public URI link(SlidesFile target) {
            return URI.create("https://example.com/p");
          }
        };

    runWith(bible, throwing).run(request("John 8:12"), listener);

    SupportFacts support = listener.outcome().support().orElseThrow();
    assertThat(support.errorCode()).isEqualTo("UNEXPECTED");
    assertThat(support.exceptionClass()).isEqualTo(IllegalStateException.class.getName());
    assertThat(support.row()).contains(ROW);
    assertThat(support.toString()).doesNotContain("secret detail");
  }

  @Test
  void aStopWhileFetchingNamesTheRowButNoReferenceAndAStopBeforeAnyRowNamesNone() {
    bible.failing("John 8:12", Kind.ConnectionLost);

    run("John 8:12");

    assertThat(listener.outcome().support())
        .contains(
            new SupportFacts(
                "ConnectionLost", PortFailure.class.getName(), Optional.of(ROW), Optional.empty()));

    RecordingRunListener template = new RecordingRunListener();
    slides.accessFailures().failNext(Kind.AccessDenied);
    newRun(slides, bible, slides, CONFIG, (level, line) -> {}).run(request("John 8:12"), template);

    assertThat(template.outcome().support())
        .contains(
            new SupportFacts(
                "AccessDenied", PortFailure.class.getName(), Optional.empty(), Optional.empty()));
  }

  @Test
  void aFinishedRunAndARunThatMadeNoPptCarryNoSupportFacts() {
    run("John 8:12");
    assertThat(listener.outcome().support()).isEmpty();

    RecordingRunListener nothing = new RecordingRunListener();
    newRun(slides, bible, slides, CONFIG, (level, line) -> {})
        .run(request("Hezekiah 1:1"), nothing);
    assertThat(nothing.outcome().support()).isEmpty();
  }

  @Test
  void theRunEndLineGivesTheRowsTheSlidesMadeAndTheWholeSeconds() {
    AtomicLong reads = new AtomicLong();
    MonotonicClock clock = () -> reads.getAndIncrement() * 6_400_000_000L;

    newRun(slides, bible, slides, CONFIG, this::keep, clock).run(request("John 8:12"), listener);

    assertThat(lines)
        .contains("INFO run end outcome=FINISHED how=finished rows=1 slides=1 seconds=6");
    assertThat(reads.get()).isEqualTo(2);
  }

  @Test
  void aStoppedRunMadeNoSlides() {
    slides.writeFailures().failAlways(Kind.ServerBusy);

    newRun(slides, bible, slides, CONFIG, this::keep).run(request("John 8:12"), listener);

    assertThat(lines).anyMatch(line -> line.startsWith("INFO run end outcome=STOPPED"));
    assertThat(lines).anyMatch(line -> line.endsWith(" rows=1 slides=0 seconds=0"));
  }

  // Clean-up after a finished run (W7, R24, D7; Changed 2026-12-25, u4-service-builder
  // code-generation, Step 7). FakeGoogleSlides's copy is "copy1".

  private static final String LAST_WEEK_TRASHED =
      "Last week's slides ('Service 20 Sep') were moved to the Trash. You can restore them from"
          + " there for 30 days.";
  private static final String LAST_WEEK_FAILED =
      "Last week's slides couldn't be moved to the Trash.";
  private static final String LEFTOVER_FAILED =
      "An unfinished PPT from an earlier run couldn't be moved to the Trash. It will be tried"
          + " again next time.";

  private final FakeSlidesCleaner cleaner =
      new FakeSlidesCleaner()
          .withFile("old0", "Service 13 Sep", SlidesFile.State.FINISHED)
          .withFile("old1", "Service 20 Sep", SlidesFile.State.FINISHED)
          .withFile("half1", "Copy of template", SlidesFile.State.IN_PROGRESS);

  private void cleanedRun(SlidesCleanerPort port, RunRequest request) {
    newRun(slides, bible, slides, CONFIG, this::keep, () -> 0L, port).run(request, listener);
  }

  private static RunRequest keepingLastWeek(String field) {
    return new RunRequest("t1", DATE, List.of(Row.passage(ROW, PASSAGE_TYPE, "", field)), false);
  }

  @Test
  void aFinishedRunMovesLastWeeksSlidesAndTheLeftoversToTheTrashAndSaysSo() {
    cleanedRun(cleaner, request("John 8:12"));

    assertThat(cleaner.trashed()).containsExactly("old1", "half1");
    assertThat(listener.outcome().kind()).isEqualTo(RunOutcome.Kind.FINISHED);
    assertThat(listener.outcome().link()).isPresent();
    assertThat(listener.outcome().notices()).containsExactly(LAST_WEEK_TRASHED);
    assertThat(listener.events()).containsExactly("started r1", "done r1", "ended FINISHED");
    // The clean-up comes after the copy is marked finished.
    assertThat(slides.calls()).endsWith("markFinished");
    for (String line : lines) {
      assertThat(line).doesNotContain("Service 20 Sep", "Copy of template");
    }
  }

  @Test
  void withTheOptionOffLastWeeksSlidesStayAndOnlyTheLeftoversGo() {
    cleanedRun(cleaner, keepingLastWeek("John 8:12"));

    assertThat(cleaner.trashed()).containsExactly("half1");
    assertThat(listener.outcome().notices()).isEmpty();
  }

  @Test
  void withNoEarlierFileAndNoLeftoverNothingIsSaid() {
    cleanedRun(new FakeSlidesCleaner(), request("John 8:12"));

    assertThat(listener.outcome().notices()).isEmpty();
    assertThat(listener.outcome().kind()).isEqualTo(RunOutcome.Kind.FINISHED);
  }

  @Test
  void aFailureToFindLastWeekSaysSoAndTheLeftoversAreStillMoved() {
    cleaner.failures().failNext(Kind.ServerBusy);

    cleanedRun(cleaner, request("John 8:12"));

    assertThat(listener.outcome().kind()).isEqualTo(RunOutcome.Kind.FINISHED);
    assertThat(listener.outcome().link()).isPresent();
    assertThat(listener.outcome().notices()).containsExactly(LAST_WEEK_FAILED);
    assertThat(cleaner.trashed()).containsExactly("half1");
  }

  @Test
  void aFailureToFindTheLeftoversSaysSoOnce() {
    cleaner.failures().failNext(Kind.ConnectionLost);

    cleanedRun(cleaner, keepingLastWeek("John 8:12"));

    assertThat(listener.outcome().kind()).isEqualTo(RunOutcome.Kind.FINISHED);
    assertThat(listener.outcome().notices()).containsExactly(LEFTOVER_FAILED);
    assertThat(cleaner.trashed()).isEmpty();
  }

  @Test
  void leftoversThatCannotBeMovedAreSaidOnceAndEachIsTriedOnce() {
    List<String> tried = new ArrayList<>();
    SlidesCleanerPort failingMoves =
        new SlidesCleanerPort() {
          @Override
          public Optional<DriveFile> mostRecentEarlier(SlidesFile justMade) {
            return Optional.empty();
          }

          @Override
          public void moveToTrash(String fileId) throws PortFailure {
            tried.add(fileId);
            throw PortFailure.of(Kind.ServerBusy);
          }

          @Override
          public List<DriveFile> leftoversInProgress(SlidesFile justMade) {
            return List.of(new DriveFile("half1", "a"), new DriveFile("half2", "b"));
          }
        };

    cleanedRun(failingMoves, request("John 8:12"));

    assertThat(tried).containsExactly("half1", "half2");
    assertThat(listener.outcome().notices()).containsExactly(LEFTOVER_FAILED);
    assertThat(listener.outcome().kind()).isEqualTo(RunOutcome.Kind.FINISHED);
  }

  @Test
  void anUnexpectedErrorInTheCleanUpIsALineAndTheRunStillFinishesWithItsLink() {
    SlidesCleanerPort throwing =
        new SlidesCleanerPort() {
          @Override
          public Optional<DriveFile> mostRecentEarlier(SlidesFile justMade) {
            throw new IllegalStateException("boom");
          }

          @Override
          public void moveToTrash(String fileId) {}

          @Override
          public List<DriveFile> leftoversInProgress(SlidesFile justMade) {
            return List.of();
          }
        };

    cleanedRun(throwing, request("John 8:12"));

    assertThat(listener.outcome().kind()).isEqualTo(RunOutcome.Kind.FINISHED);
    assertThat(listener.outcome().link()).isPresent();
    assertThat(listener.outcome().notices()).containsExactly(LAST_WEEK_FAILED);
  }

  @Test
  void aStoppedRunAndARunThatMadeNoPptCleanNothing() {
    slides.writeFailures().failAlways(Kind.ServerBusy);
    cleanedRun(cleaner, request("John 8:12"));
    assertThat(listener.outcome().kind()).isEqualTo(RunOutcome.Kind.STOPPED);

    RecordingRunListener nothing = new RecordingRunListener();
    newRun(slides, bible, slides, CONFIG, (level, line) -> {}, () -> 0L, cleaner)
        .run(request("Hezekiah 1:1"), nothing);

    // Only the run's own copy went to the Trash; last week's PPT and the leftovers are kept.
    assertThat(cleaner.trashed()).isEmpty();
    assertThat(nothing.outcome().notices()).isEmpty();
  }

  @Test
  void aSecondRunWhileOneGoesIsRefusedAndTheFirstGoesOn() throws Exception {
    CountDownLatch writing = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    SlideWriterPort waiting =
        new SlideWriterPort() {
          @Override
          public List<SlideRef> writeRow(SlidesFile target, PlannedRow row) throws PortFailure {
            writing.countDown();
            try {
              release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
            }
            return slides.writeRow(target, row);
          }

          @Override
          public void finish(SlidesFile target, List<SlideRef> orderedSlides) throws PortFailure {
            slides.finish(target, orderedSlides);
          }

          @Override
          public void markFinished(SlidesFile target) throws PortFailure {
            slides.markFinished(target);
          }

          @Override
          public URI link(SlidesFile target) {
            return slides.link(target);
          }
        };
    Thread first = new Thread(() -> runWith(bible, waiting).run(request("John 8:12"), listener));
    first.start();
    assertThat(writing.await(10, TimeUnit.SECONDS)).isTrue();

    RecordingRunListener second = new RecordingRunListener();
    newRun(slides, bible, slides, CONFIG, this::keep).run(request("Ps 23:1"), second);
    release.countDown();
    first.join(10_000);

    assertThat(second.events()).containsExactly("ended STOPPED");
    assertThat(second.outcome().notices())
        .containsExactly("Something went wrong. Try Make slides again.");
    assertThat(lines).contains("WARN run refused another run is going");
    assertThat(listener.events()).containsExactly("started r1", "done r1", "ended FINISHED");

    RecordingRunListener after = new RecordingRunListener();
    newRun(slides, bible, slides, CONFIG, (level, line) -> {}).run(request("Ps 23:1"), after);
    assertThat(after.outcome().kind()).isEqualTo(RunOutcome.Kind.FINISHED);
  }

  @Test
  void busyWriteSucceedsOnRetry() {
    slides.writeFailures().failNext(Kind.RateLimited);

    run("John 8:12");

    assertThat(listener.events()).contains("done r1");
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.FINISHED);
  }

  private static final String UNEXPECTED = "Something went wrong. Try Make slides again.";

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

    assertThatCode(() -> runWith(broken, slides).run(request("John 8:12"), listener))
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

    runWith(bible, broken).run(request("John 8:12"), listener);

    assertThat(slides.trashed()).containsExactly("copy1");
    assertMadeNothing(listener, Kind.Unexpected);
  }

  /** The fake's writer, except that link throws on its first {@code failures} calls. */
  private SlideWriterPort linkFailing(int failures, int[] linkCalls) {
    return new SlideWriterPort() {
      @Override
      public List<SlideRef> writeRow(SlidesFile target, PlannedRow row) throws PortFailure {
        return slides.writeRow(target, row);
      }

      @Override
      public void finish(SlidesFile target, List<SlideRef> orderedSlides) throws PortFailure {
        slides.finish(target, orderedSlides);
      }

      @Override
      public void markFinished(SlidesFile target) throws PortFailure {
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

    runWith(bible, linkFailing(1, linkCalls)).run(request("John 8:12"), listener);

    assertStoppedBeforeFinishing(linkCalls);
  }

  @Test
  void aLinkThatAlwaysFailsIsAskedForOnceAndTheRowStillGetsOneEnd() {
    int[] linkCalls = {0};

    runWith(bible, linkFailing(Integer.MAX_VALUE, linkCalls)).run(request("John 8:12"), listener);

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

    runWith(bible, slides).run(request("John 8:12"), throwingOnDone);

    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.FINISHED);
    assertThat(throwingOnDone.events()).containsExactly("started r1", "done r1", "ended FINISHED");
    assertThat(throwingOnDone.outcome().link()).isPresent();
  }

  // An error that reaches the run's own catch after markFinished. The clean-up still runs, once.
  // (Changed 2026-12-26, u4-service-builder code-generation, review-02 answers.)

  private static final String LATE_ERROR = "UNIQUE-ERROR-MESSAGE-r5d1";

  /** A screen whose rowDone always throws. */
  private static RecordingRunListener throwingOnDone() {
    return new RecordingRunListener() {
      @Override
      public synchronized void rowDone(RowId row) {
        super.rowDone(row);
        throw new IllegalStateException("screen bug");
      }
    };
  }

  /** A log sink that keeps each line and throws once, on the first line starting {@code start}. */
  private BiConsumer<Level, String> throwingOnceOn(String start) {
    AtomicBoolean thrown = new AtomicBoolean();
    return (level, line) -> {
      keep(level, line);
      if (line.startsWith(start) && thrown.compareAndSet(false, true)) {
        throw new IllegalStateException(LATE_ERROR);
      }
    };
  }

  /**
   * A cleaner that notes each call before it passes it on, so a test can see that none is made
   * twice. Added 2026-12-26, u4-service-builder code-generation, review-02 answers.
   */
  private static class CountingCleaner implements SlidesCleanerPort {
    final List<String> calls = new ArrayList<>();
    private final SlidesCleanerPort real;

    CountingCleaner(SlidesCleanerPort real) {
      this.real = real;
    }

    @Override
    public Optional<DriveFile> mostRecentEarlier(SlidesFile justMade) throws PortFailure {
      calls.add("mostRecentEarlier");
      return real.mostRecentEarlier(justMade);
    }

    @Override
    public void moveToTrash(String fileId) throws PortFailure {
      calls.add("moveToTrash " + fileId);
      real.moveToTrash(fileId);
    }

    @Override
    public List<DriveFile> leftoversInProgress(SlidesFile justMade) throws PortFailure {
      calls.add("leftoversInProgress");
      return real.leftoversInProgress(justMade);
    }
  }

  private static final String[] EVERY_CLEAN_UP_CALL = {
    "mostRecentEarlier", "moveToTrash old1", "leftoversInProgress", "moveToTrash half1"
  };

  /**
   * Two rows, a screen that throws on each rowDone and a log sink that throws once on the line of
   * that failure, so the error reaches the run's own catch with the second row not yet ended and
   * the clean-up not yet started.
   */
  private RecordingRunListener runWithAnErrorBeforeTheCleanUp(SlidesCleanerPort port) {
    RecordingRunListener screen = throwingOnDone();
    RunRequest twoRows =
        request(
            Row.passage(new RowId("r1"), PASSAGE_TYPE, "", "John 8:12"),
            Row.passage(new RowId("r2"), PASSAGE_TYPE, "", "Ps 23:1"));
    newRun(
            slides,
            uniqueVerses(),
            slides,
            CONFIG,
            throwingOnceOn("run listener failed"),
            () -> 0L,
            port)
        .run(twoRows, screen);
    return screen;
  }

  private void assertOneUnexpectedLineWithoutTheErrorMessage() {
    assertThat(lines)
        .filteredOn(line -> line.startsWith("ERROR run unexpected\n"))
        .singleElement()
        .asString()
        .contains(IllegalStateException.class.getName())
        .doesNotContain(LATE_ERROR);
    for (String line : lines) {
      assertThat(line).doesNotContain("Service 20 Sep", "Copy of template");
    }
    assertNoPassageTextOrSecret();
  }

  @Test
  void anErrorThatReachesTheRunAfterTheCopyIsFinishedEndsFinishedWithOneEventForEachRow() {
    CountingCleaner counting = new CountingCleaner(cleaner);

    RecordingRunListener screen = runWithAnErrorBeforeTheCleanUp(counting);

    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.FINISHED);
    assertThat(screen.events())
        .containsExactly("started r1", "started r2", "done r1", "done r2", "ended FINISHED");
    assertThat(screen.outcome().link()).isPresent();
    assertThat(screen.outcome().notices()).containsExactly(LAST_WEEK_TRASHED);
    assertThat(counting.calls).containsExactly(EVERY_CLEAN_UP_CALL);
    assertThat(cleaner.trashed()).containsExactly("old1", "half1");
    assertOneUnexpectedLineWithoutTheErrorMessage();
  }

  @Test
  void aCleanUpThatFailsAfterSuchAnErrorIsStillSaidInTheOutcome() {
    cleaner.failures().failNext(Kind.ServerBusy);

    RecordingRunListener screen = runWithAnErrorBeforeTheCleanUp(cleaner);

    assertThat(screen.outcome().kind()).isEqualTo(RunOutcome.Kind.FINISHED);
    assertThat(screen.outcome().link()).isPresent();
    assertThat(screen.outcome().notices()).containsExactly(LAST_WEEK_FAILED);
    assertThat(cleaner.trashed()).containsExactly("half1");
    assertOneUnexpectedLineWithoutTheErrorMessage();
  }

  @Test
  void anErrorThatEscapesTheCleanUpDoesNotStartItAgainAndKeepsItsNotices() {
    CountingCleaner counting =
        new CountingCleaner(cleaner) {
          @Override
          public List<DriveFile> leftoversInProgress(SlidesFile justMade) throws PortFailure {
            calls.add("leftoversInProgress");
            throw PortFailure.of(Kind.ServerBusy);
          }
        };

    // The log line of the failed leftover search throws, from inside the clean-up's own catch.
    newRun(
            slides,
            uniqueVerses(),
            slides,
            CONFIG,
            throwingOnceOn("run clean leftovers failed"),
            () -> 0L,
            counting)
        .run(request("John 8:12"), listener);

    assertThat(counting.calls)
        .containsExactly("mostRecentEarlier", "moveToTrash old1", "leftoversInProgress");
    assertThat(listener.events()).containsExactly("started r1", "done r1", "ended FINISHED");
    assertThat(listener.outcome().link()).isPresent();
    assertThat(listener.outcome().notices()).containsExactly(LAST_WEEK_TRASHED);
    assertOneUnexpectedLineWithoutTheErrorMessage();
  }

  @Test
  void anErrorOnTheRunEndLineStillSendsRunEndedOnceWithTheCleanUpNotices() {
    CountingCleaner counting = new CountingCleaner(cleaner);

    newRun(slides, uniqueVerses(), slides, CONFIG, throwingOnceOn("run end "), () -> 0L, counting)
        .run(request("John 8:12"), listener);

    assertThat(counting.calls).containsExactly(EVERY_CLEAN_UP_CALL);
    assertThat(listener.events()).containsExactly("started r1", "done r1", "ended FINISHED");
    assertThat(listener.outcome().link()).isPresent();
    assertThat(listener.outcome().notices()).containsExactly(LAST_WEEK_TRASHED);
    assertOneUnexpectedLineWithoutTheErrorMessage();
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

      newRun(google, bible, google, CONFIG, (level, line) -> {}).run(request("John 8:12"), events);

      List<String> made = google.calls();
      String failedCall =
          made.getLast().equals("trashCopy") ? made.get(made.size() - 2) : made.getLast();
      assertThat(events.events())
          .as(failedCall)
          .doesNotContain("done r1")
          .endsWith("skipped r1", "ended STOPPED");
      assertThat(events.outcome().stopReason()).as(failedCall).contains(Kind.KeyRejected);
      assertThat(google.calls().stream().filter(failedCall::equals)).as(failedCall).hasSize(1);
      assertThat(google.copyState()).as(failedCall).isNotEqualTo(SlidesFile.State.FINISHED);
      assertThat(events.outcome().tryAgain()).as(failedCall).isTrue();
      if (List.of("checkAccess", "read", "copyTemplate").contains(failedCall)) {
        // Before the copy: the message as before, now with Try again (changed 2026-12-06).
        assertThat(events.outcome().notices()).as(failedCall).containsExactly(NEW_SETUP_FILE);
        assertThat(google.trashed()).as(failedCall).isEmpty();
      } else {
        assertThat(events.outcome().notices())
            .as(failedCall)
            .containsExactly(COULD_NOT_MAKE, TRASHED);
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
        .containsExactly("\u26a0 Please sign in with Google again.", TRASHED);
    assertThat(listener.outcome().tryAgain()).isFalse();
  }

  @Test
  void aTrashThatFailsAddsNothingToTheMessage() {
    slides.markFailures().failNext(Kind.ServerBusy);
    slides.trashFailures().failNext(Kind.ServerBusy);

    run("John 8:12");

    assertThat(slides.calls()).endsWith("markFinished", "trashCopy");
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.IN_PROGRESS);
    assertThat(listener.outcome().stopReason()).contains(Kind.ServerBusy);
    assertThat(listener.outcome().notices()).containsExactly(COULD_NOT_MAKE);
    assertThat(listener.outcome().tryAgain()).isTrue();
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

    newRun(google, bible, google, CONFIG, (level, line) -> {}).run(request("John 8:12"), listener);

    assertThat(google.calls()).containsExactly("checkAccess", "read");
    assertThat(listener.events())
        .containsExactly(
            "started r1",
            "problem r1 Couldn't measure the slide. Ask the developer.",
            "ended FINISHED");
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

  private void keep(Level level, String line) {
    lines.add(level + " " + line);
  }

  /** Runs one row with its log lines kept as {@code "LEVEL line"}. */
  private void loggedRun(BibleSource source, SlideWriterPort writer, String field) {
    newRun(slides, source, writer, CONFIG, this::keep).run(request(field), listener);
  }

  private FakeBibleSource uniqueVerses() {
    return new FakeBibleSource()
        .with(
            new Passage(
                "John 8:12",
                "John 8:12",
                List.of(new VerseRange(43008012, 43008012)),
                List.of(new Verse(8, 12, VERSE_TEXT))))
        .with(
            new Passage(
                "Ps 23:1",
                "Psalm 23:1",
                List.of(new VerseRange(19023001, 19023001)),
                List.of(new Verse(23, 1, SECOND_VERSE_TEXT))));
  }

  private void assertNoPassageTextOrSecret() {
    assertThat(lines).isNotEmpty();
    for (String line : lines) {
      assertThat(line)
          .doesNotContain(VERSE_TEXT, SECOND_VERSE_TEXT, "UNIQUE-VERSE", "light of life", SECRET);
    }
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
            "WARN run problem row=\"r1\" ref=\"Psalms 1-100\" kind=TooLarge"
                + " code=ESV_PASSAGE_PARTIAL reason=\"This passage is too long for one request."
                + " Choose a shorter passage.\"",
            "INFO run end outcome=FINISHED how=nothing made rows=1 slides=0 seconds=0");
  }

  @Test
  void aRowIdHoldingLineBreaksIsLoggedAsOneQuotedValueOnOneLine() {
    RowId forged = new RowId("r1\nrun end outcome=FINISHED\r\u2028\u2029x\"y");
    Row row = Row.passage(forged, PASSAGE_TYPE, "", "John 8:12");

    assertThat(MakeSlidesRun.rowRef(row))
        .isEqualTo("row=\"r1run end outcome=FINISHEDx\\\"y\" ref=\"John 8:12\"");
    assertThat(MakeSlidesRun.passageLog(forged, "John 8:12"))
        .isEqualTo("run passage row=\"r1run end outcome=FINISHEDx\\\"y\" ref=\"John 8:12\"");

    newRun(slides, uniqueVerses(), slides, CONFIG, this::keep).run(request(row), listener);

    // Two clean-up lines come before the end line (Step 7).
    assertThat(lines).hasSize(9);
    for (String line : lines) {
      assertThat(line).doesNotContain("\n", "\r", "\u2028", "\u2029");
    }
    assertThat(lines).filteredOn(line -> line.contains("row=")).hasSize(5);
    assertThat(lines)
        .last()
        .asString()
        .matches("INFO run end outcome=FINISHED how=finished rows=1 slides=\\d+ seconds=0");
  }

  @Test
  void aRowThatIsMadeLogsEachStepWithItsReferenceAndNeverThePassageText() {
    loggedRun(uniqueVerses(), slides, "John 8:12; Ps 23:1");

    assertThat(lines).hasSize(10);
    assertThat(lines.get(0)).isEqualTo("INFO run start rows=1 template=t1");
    // The row starts before its passage is fetched (Q14).
    assertThat(lines.get(1)).isEqualTo("INFO run row start row=\"r1\" ref=\"John 8:12; Ps 23:1\"");
    assertThat(lines.get(2)).isEqualTo("INFO run passage row=\"r1\" ref=\"John 8:12\" ok");
    assertThat(lines.get(3)).isEqualTo("INFO run passage row=\"r1\" ref=\"Ps 23:1\" ok");
    assertThat(lines.get(4))
        .matches(
            "INFO run layout row=\"r1\" ref=\"John 8:12; Ps 23:1\" type=bible-passage slides=\\d+");
    assertThat(lines.get(5))
        .matches("INFO run write row=\"r1\" ref=\"John 8:12; Ps 23:1\" slides=\\d+");
    assertThat(lines.get(6)).isEqualTo("INFO run row done row=\"r1\" ref=\"John 8:12; Ps 23:1\"");
    // The clean-up after a finished run (Step 7): no file name, only what happened.
    assertThat(lines.get(7)).isEqualTo("INFO run clean last-week none");
    assertThat(lines.get(8)).isEqualTo("INFO run clean leftovers=0 trashed=0");
    assertThat(lines.get(9))
        .matches("INFO run end outcome=FINISHED how=finished rows=1 slides=\\d+ seconds=0");
    assertNoPassageTextOrSecret();
  }

  @Test
  void aSecretTypedIntoTheReferenceIsRemovedFromEveryLine() {
    Redactor redactor = new Redactor();
    redactor.register(SECRET);
    RedactorHolder.set(redactor);

    loggedRun(uniqueVerses(), slides, "John 8:12 " + SECRET);

    assertThat(lines)
        .anySatisfy(
            line ->
                assertThat(line)
                    .startsWith("WARN run problem row=\"r1\" ref=\"John 8:12 [removed]\"")
                    .endsWith("reason=\"We couldn't find 'John 8:12 [removed]'\""));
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

    assertThat(listener.outcome().notices()).containsExactly("Your Google Drive is full", TRASHED);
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

  // The whole service (U3 plan Step 11): the settings check, one layout per kind, Q10 to Q12.

  private static final String LYRIC = "UNIQUE-LYRIC-k2p8 love divine";
  private static final String NOTICE_TEXT = "UNIQUE-NOTICE-m4t6 bring a friend";
  private static final String QUOTE_TEXT = "UNIQUE-QUOTE-v9c1 be humble";
  private static final String TITLE_TEXT = "UNIQUE-TITLE-h3d5";

  private static Placeholder box(String name) {
    return new Placeholder(
        name, Optional.of(new BoxSize(800, 400, 28)), Optional.of("Century Gothic"));
  }

  private static TemplateSlide titled(String id, String tag) {
    return new TemplateSlide(id, List.of(tag), List.of(box("{Title}"), box("{Text}")), Set.of());
  }

  /** A slide for every type of {@link #TYPES}, one hymn background and two schedule roles. */
  private static TemplateInfo serviceTemplate() {
    return new TemplateInfo(
        "t1",
        List.of(
            new TemplateSlide("s2", List.of(TAG), List.of(box("{Text}")), Set.of()),
            titled("s4", "autoppt:title-text 4"),
            titled("bg0", "autoppt:hymn-background"),
            titled("s3", "autoppt:title-text 3"),
            titled("s5", "autoppt:title-text 5"),
            titled("s1", "autoppt:title-text 1"),
            titled("s9", "autoppt:title-text 9"),
            titled("s13", "autoppt:title-text 13"),
            new TemplateSlide("sch", List.of("autoppt:schedule"), List.of(), Set.of()),
            new TemplateSlide("cr", List.of("autoppt:static creed 1"), List.of(), Set.of())),
        List.of(new ScheduleRole("Presider", "{Presider}")),
        List.of(new HymnBackground(0, "bg0")));
  }

  private static Row row(String id, String type) {
    return new Row(new RowId(id), type, "", "", Optional.empty(), "", "", Map.of(), "", List.of());
  }

  private static Row hymnRow(String id) {
    Hymn hymn =
        new Hymn(
            "love",
            TITLE_TEXT,
            "en",
            List.of(),
            List.of(new HymnBlock(List.of(LYRIC))),
            Optional.empty(),
            Optional.empty(),
            "sha");
    return new Row(
        new RowId(id), "hymn", "", "", Optional.of(hymn), "", "", Map.of(), "", List.of());
  }

  private static Row textRow(String id, String type, String text, String source) {
    return new Row(
        new RowId(id),
        type,
        TITLE_TEXT,
        "",
        Optional.empty(),
        text,
        source,
        Map.of(),
        "",
        List.of());
  }

  /** One row of each kind, in list order. */
  private static RunRequest wholeService() {
    return request(
        Row.passage(new RowId("p"), PASSAGE_TYPE, TITLE_TEXT, "John 8:12"),
        Row.passage(new RowId("rp"), "call-to-worship", "", "Ps 23:1"),
        hymnRow("h"),
        textRow("a", "announcements", NOTICE_TEXT, ""),
        textRow("q", "spiritual-wisdom", QUOTE_TEXT, "Thomas Kempis"),
        new Row(
            new RowId("w"),
            "worship-header",
            "Worship",
            "",
            Optional.empty(),
            "",
            "",
            Map.of(),
            "",
            List.of()),
        new Row(
            new RowId("c"),
            "chinese-monthly-scripture",
            "\u672C\u6708\u91D1\u53E5",
            "",
            Optional.empty(),
            "",
            "",
            Map.of(),
            "",
            List.of()),
        new Row(
            new RowId("s"),
            "next-week-schedule",
            "",
            "",
            Optional.empty(),
            "",
            "",
            Map.of("{Presider}", "Grace"),
            "",
            List.of()),
        row("cr", "creed"));
  }

  @Test
  void aServiceOfOneRowPerKindIsMadeInListOrderWithOneLayoutPerKind() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());

    newRun(google, bible, google, CONFIG, (level, line) -> {}).run(wholeService(), listener);

    assertThat(google.writtenRows())
        .extracting(planned -> planned.row().value())
        .containsExactly("p", "rp", "h", "a", "q", "w", "c", "s", "cr");
    assertThat(google.writtenRows())
        .extracting(planned -> planned.slides().getFirst().templateTag())
        .containsExactly(
            TAG,
            "autoppt:title-text 4",
            "autoppt:hymn-background",
            "autoppt:title-text 3",
            "autoppt:title-text 5",
            "autoppt:title-text 1",
            "autoppt:title-text 9",
            "autoppt:schedule",
            "autoppt:static creed 1");
    assertThat(google.writtenRows().get(2).slides().getFirst().replacements().get("{Text}"))
        .isEqualTo(LYRIC);
    assertThat(google.writtenRows().get(5).slides().getFirst().replacements().get("{Text}"))
        .isEqualTo("September 20th, 2026");
    assertThat(google.writtenRows().get(7).slides().getFirst().replacements())
        .containsEntry("{Date}", "September 27th, 2026");
    assertThat(google.writtenRows())
        .flatExtracting(planned -> planned.slides())
        .extracting(slide -> slide.notes())
        .filteredOn(notes -> !notes.isEmpty())
        .containsExactly(SimpleSlideLayout.CHINESE_REMINDER);
    assertThat(google.finishedOrder()).hasSize(9);
    assertThat(listener.outcome().link()).isPresent();
  }

  /**
   * The Chinese Monthly Scripture row is Done like any other; its reminder is only in its speaker
   * notes. Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27.
   */
  @Test
  void everyRowIsStartedAndEndedInOrderAndTheChineseRowIsDoneWithItsReminderInTheNotes() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());

    newRun(google, bible, google, CONFIG, (level, line) -> {}).run(wholeService(), listener);

    assertThat(listener.events())
        .containsExactly(
            "started p",
            "started rp",
            "started h",
            "started a",
            "started q",
            "started w",
            "started c",
            "started s",
            "started cr",
            "done p",
            "done rp",
            "done h",
            "done a",
            "done q",
            "done w",
            "done c",
            "done s",
            "done cr",
            "ended FINISHED");
    assertThat(google.writtenRows().get(6).row().value()).isEqualTo("c");
    assertThat(google.writtenRows().get(6).slides())
        .extracting(slide -> slide.notes())
        .containsExactly(SimpleSlideLayout.CHINESE_REMINDER);
  }

  // The sermon (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3): one
  // row makes the Sermon Header slide, then the passage slides when the field is not empty.

  private static Row sermonRow(String id, String passage) {
    return new Row(
        new RowId(id),
        "sermon",
        "The Light of the World",
        passage,
        Optional.empty(),
        "",
        "",
        Map.of(),
        "Pastor Lee",
        List.of());
  }

  @Test
  void aSermonRowWithAPassageMakesTheHeaderSlideThenThePassageSlidesOnTheirOwnTags() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());

    newRun(google, bible, google, CONFIG, (level, line) -> {})
        .run(request(sermonRow("s", "John 8:12; Ps 23:1")), listener);

    assertThat(listener.events()).containsExactly("started s", "done s", "ended FINISHED");
    assertThat(bible.queries()).containsExactly("John 8:12", "Ps 23:1");
    assertThat(google.writtenRows()).hasSize(1);
    PlannedRow planned = google.writtenRows().getFirst();
    assertThat(planned.slides())
        .extracting(slide -> slide.templateTag())
        .containsExactly("autoppt:title-text 13", "autoppt:title-text 4", "autoppt:title-text 4");
    assertThat(planned.slides().get(0).replacements())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of("{Title}", "THE LIGHT OF THE WORLD", "{Text}", "Pastor Lee"));
    // Each chapter is titled with its reference and has no reference line.
    assertThat(planned.slides().get(1).replacements())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of("{Title}", "JOHN 8:12", "{Text}", "12\tI am the light"));
    assertThat(planned.slides().get(2).replacements())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of("{Title}", "PSALM 23:1", "{Text}", "1\tThe Lord"));
    assertThat(google.finishedOrder()).hasSize(3);
  }

  @Test
  void aSermonRowWithAnEmptyPassageMakesOnlyTheHeaderSlideAndAsksTheEsvNothing() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());

    newRun(google, bible, google, CONFIG, this::keep)
        .run(request(sermonRow("s", "  ;  ")), listener);

    assertThat(listener.events()).containsExactly("started s", "done s", "ended FINISHED");
    assertThat(listener.outcome().link()).isPresent();
    assertThat(bible.queries()).isEmpty();
    assertThat(google.writtenRows().getFirst().slides())
        .extracting(slide -> slide.templateTag())
        .containsExactly("autoppt:title-text 13");
    assertThat(lines).noneMatch(line -> line.startsWith("WARN run problem"));
  }

  @Test
  void aSermonPassageThatIsNotFoundIsARowProblemAndNoPptIsMade() {
    newRun(slides, bible, slides, CONFIG, (level, line) -> {})
        .run(request(sermonRow("s", "Hezekiah 1:1")), listener);

    assertThat(listener.events())
        .containsExactly(
            "started s", "problem s We couldn't find 'Hezekiah 1:1'", "ended FINISHED");
    assertThat(slides.calls()).containsExactly("checkAccess", "read");
  }

  @Test
  void aPassageTagThatIsNotInTheTemplateMakesTheSermonRowAProblem() {
    List<SlideType> types = new ArrayList<>(TYPES);
    types.set(2, sermon("autoppt:title-text 7"));
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());

    newRun(google, bible, google, config(LAYOUT_VALUES, types), this::keep)
        .run(request(sermonRow("s", "John 8:12")), listener);

    assertThat(listener.events())
        .containsExactly(
            "started s",
            "problem s Couldn't measure the slide. Ask the developer.",
            "ended FINISHED");
    assertThat(lines)
        .contains(
            "WARN run layout cannot-measure row=\"s\" ref=\"John 8:12\" reason=TAG_MISSING"
                + " tag=autoppt:title-text 7");
  }

  @Test
  void aStopWhileWritingASermonRowNamesItsFetchedReferenceForSupport() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());
    google.writeFailures().failNext(Kind.DriveFull);

    newRun(google, bible, google, CONFIG, (level, line) -> {})
        .run(request(sermonRow("s", "Ps 23:1")), listener);

    assertThat(listener.outcome().support().orElseThrow().canonicalReference())
        .contains("Psalm 23:1");
  }

  @Test
  void whenOneRowIsAProblemTheRowsThatCheckedOutFineAreSkippedAndNoPptIsMade() {
    RunRequest service =
        request(
            Row.passage(new RowId("r1"), PASSAGE_TYPE, "", "John 8:12"),
            Row.passage(new RowId("r2"), PASSAGE_TYPE, "", "Hezekiah 1:1"),
            Row.passage(new RowId("r3"), PASSAGE_TYPE, "", "Ps 23:1"));

    runWith(bible, slides).run(service, listener);

    assertThat(bible.queries()).containsExactly("John 8:12", "Hezekiah 1:1", "Ps 23:1");
    assertThat(slides.calls()).containsExactly("checkAccess", "read");
    assertThat(listener.events())
        .containsExactly(
            "started r1",
            "started r2",
            "problem r2 We couldn't find 'Hezekiah 1:1'",
            "started r3",
            "skipped r1",
            "skipped r3",
            "ended FINISHED");
    assertThat(listener.outcome().link()).isEmpty();
  }

  @Test
  void aMissingSettingStopsTheRunBeforeAnyEsvCallAndLogsEachMissingKey() {
    LayoutSettings noGaps =
        new LayoutSettings(
            Optional.empty(),
            Optional.empty(),
            Optional.of(0.0),
            Optional.of(0.0),
            Optional.of(0.0),
            Optional.of(18.0),
            Optional.of(0.0),
            Optional.of(0.65),
            Optional.of(2.0),
            Optional.of(1.0),
            Optional.of(0.4),
            Optional.of(0.8),
            Optional.of("N/A"));

    newRun(slides, bible, slides, config(noGaps, TYPES), this::keep)
        .run(request(Row.passage(ROW, PASSAGE_TYPE, "", "John 8:12"), hymnRow("h")), listener);

    assertThat(bible.queries()).isEmpty();
    assertThat(slides.calls()).containsExactly("checkAccess", "read");
    assertThat(listener.events()).containsExactly("skipped r1", "skipped h", "ended STOPPED");
    assertThat(listener.outcome().notices()).containsExactly(SETTING_MISSING);
    assertThat(listener.outcome().tryAgain()).isFalse();
    // No port failed and nothing was thrown: the run's own code, no class (Step 4, R26).
    assertThat(listener.outcome().support())
        .contains(new SupportFacts("SETTING_MISSING", "", Optional.empty(), Optional.empty()));
    assertThat(lines)
        .contains(
            "WARN run setting missing file=config/layout.yaml type=\"bible-passage\""
                + " key=\"verseGap\"",
            "WARN run setting missing file=config/layout.yaml type=\"hymn\" key=\"blockGap\"");
  }

  @Test
  void aLayoutKindThatIsNotKnownStopsTheRunTheSameWay() {
    List<SlideType> types = new ArrayList<>(TYPES);
    types.set(0, type(PASSAGE_TYPE, TAG, "Passage"));

    newRun(slides, bible, slides, config(LAYOUT_VALUES, types), this::keep)
        .run(request("John 8:12"), listener);

    assertThat(bible.queries()).isEmpty();
    assertThat(listener.outcome().notices()).containsExactly(SETTING_MISSING);
    assertThat(lines)
        .contains(
            "WARN run setting missing file=config/slide-types.yaml type=\"bible-passage\""
                + " key=\"Passage\"");
  }

  // Rows that can't be made are found first, before the settings check (R22, Q7 A; Changed
  // 2026-12-25, u4-service-builder code-generation, Step 3). A slide type that is gone was a stop
  // of the whole run; it is now a Problem of that row only.

  private static final String TYPE_GONE =
      "This slide type is no longer available. Remove this row.";

  /** The passage type, with no name in the shared library. */
  private static SlideType unnamed(String key) {
    return new SlideType(
        key,
        Optional.empty(),
        List.of(TAG),
        "passage",
        Optional.empty(),
        Optional.empty(),
        OptionalInt.of(40),
        OptionalDouble.of(0.8),
        Optional.empty(),
        Optional.empty());
  }

  @Test
  void aRowWhoseSlideTypeIsGoneIsAProblemOfThatRowOnlyAndTheOtherRowsAreStillChecked() {
    newRun(slides, bible, slides, CONFIG, this::keep)
        .run(
            request(
                Row.passage(new RowId("gone"), "no-such-type", "Old title", "John 3:16"),
                Row.passage(ROW, PASSAGE_TYPE, "", "John 8:12")),
            listener);

    assertThat(listener.events())
        .containsExactly("problem gone " + TYPE_GONE, "started r1", "skipped r1", "ended FINISHED");
    assertThat(bible.queries()).containsExactly("John 8:12");
    assertThat(slides.calls()).containsExactly("checkAccess", "read");
    assertThat(listener.outcome().link()).isEmpty();
    assertThat(listener.outcome().notices()).isEmpty();
    assertThat(lines)
        .contains(
            "WARN run problem row=\"gone\" ref=\"John 3:16\" kind=Row code=TYPE_GONE"
                + " reason=\""
                + TYPE_GONE
                + "\"")
        .noneMatch(line -> line.contains("run setting missing"));
  }

  @Test
  void aRowWhoseTypeHasNoNameIsAProblemLoggedWithTheFileTheTypeAndTheKey() {
    List<SlideType> types = new ArrayList<>(TYPES);
    types.add(unnamed("nameless"));

    newRun(slides, bible, slides, config(LAYOUT_VALUES, types), this::keep)
        .run(request(Row.passage(new RowId("n"), "nameless", "", "John 3:16")), listener);

    assertThat(listener.events()).containsExactly("problem n " + SETTING_MISSING, "ended FINISHED");
    assertThat(listener.outcome().kind()).isEqualTo(RunOutcome.Kind.FINISHED);
    assertThat(bible.queries()).isEmpty();
    assertThat(lines)
        .contains(
            "WARN run setting missing file=config/slide-types.yaml type=\"nameless\""
                + " key=\"name\"");
  }

  @Test
  void aHymnRowWithNoHymnChosenIsAProblemNotAnUnexpectedStop() {
    newRun(slides, bible, slides, CONFIG, this::keep)
        .run(request(row("h", "hymn"), Row.passage(ROW, PASSAGE_TYPE, "", "John 8:12")), listener);

    assertThat(listener.events())
        .containsExactly("problem h Choose a hymn", "started r1", "skipped r1", "ended FINISHED");
    assertThat(listener.outcome().kind()).isEqualTo(RunOutcome.Kind.FINISHED);
    assertThat(lines).noneMatch(line -> line.contains("unexpected"));
  }

  @Test
  void aPassageRowWithAnEmptyFieldIsAProblemAndAsksTheEsvNothingForIt() {
    newRun(slides, bible, slides, CONFIG, this::keep)
        .run(
            request(
                Row.passage(new RowId("e1"), PASSAGE_TYPE, "", ""),
                Row.passage(new RowId("e2"), "call-to-worship", "", "  ;  "),
                Row.passage(ROW, PASSAGE_TYPE, "", "John 8:12")),
            listener);

    assertThat(listener.events())
        .containsExactly(
            "problem e1 Choose a passage",
            "problem e2 Choose a passage",
            "started r1",
            "skipped r1",
            "ended FINISHED");
    assertThat(bible.queries()).containsExactly("John 8:12");
  }

  @Test
  void everyProblemShowsAtOnceTheEarlyOnesAndThoseFoundWhenTheRowsAreFetched() {
    newRun(slides, bible, slides, CONFIG, this::keep)
        .run(
            request(
                Row.passage(new RowId("ok"), PASSAGE_TYPE, "", "John 8:12"),
                row("h", "hymn"),
                Row.passage(new RowId("bad"), PASSAGE_TYPE, "", "Hezekiah 1:1"),
                Row.passage(new RowId("gone"), "no-such-type", "", "")),
            listener);

    assertThat(listener.events())
        .containsExactly(
            "problem h Choose a hymn",
            "problem gone " + TYPE_GONE,
            "started ok",
            "started bad",
            "problem bad We couldn't find 'Hezekiah 1:1'",
            "skipped ok",
            "ended FINISHED");
    assertThat(slides.calls()).containsExactly("checkAccess", "read");
  }

  @Test
  void aMissingSettingOfTheOtherRowsStopsTheRunAndTheRowsAlreadyMarkedKeepProblem() {
    LayoutSettings noBlockGap =
        new LayoutSettings(
            Optional.of(0.0),
            Optional.empty(),
            Optional.of(0.0),
            Optional.of(0.0),
            Optional.of(0.0),
            Optional.of(18.0),
            Optional.of(0.0),
            Optional.of(0.65),
            Optional.of(2.0),
            Optional.of(1.0),
            Optional.of(0.4),
            Optional.of(0.8),
            Optional.of("N/A"));

    newRun(slides, bible, slides, config(noBlockGap, TYPES), this::keep)
        .run(
            request(
                Row.passage(new RowId("e"), PASSAGE_TYPE, "", ""),
                hymnRow("h"),
                Row.passage(ROW, PASSAGE_TYPE, "", "John 8:12")),
            listener);

    assertThat(bible.queries()).isEmpty();
    assertThat(listener.events())
        .containsExactly("problem e Choose a passage", "skipped h", "skipped r1", "ended STOPPED");
    assertThat(listener.outcome().notices()).containsExactly(SETTING_MISSING);
    assertThat(lines)
        .contains(
            "WARN run setting missing file=config/layout.yaml type=\"hymn\" key=\"blockGap\"");
  }

  @Test
  void aRowAlreadyMarkedIsNotCheckedForSettingsSoItsMissingSettingDoesNotStopTheRun() {
    // The hymn row has no hymn, so it is a Problem first, and the hymn type's missing blockGap
    // is never looked at: the passage row is still fetched (R22: the check covers the others).
    LayoutSettings noBlockGap =
        new LayoutSettings(
            Optional.of(0.0),
            Optional.empty(),
            Optional.of(0.0),
            Optional.of(0.0),
            Optional.of(0.0),
            Optional.of(18.0),
            Optional.of(0.0),
            Optional.of(0.65),
            Optional.of(2.0),
            Optional.of(1.0),
            Optional.of(0.4),
            Optional.of(0.8),
            Optional.of("N/A"));

    newRun(slides, bible, slides, config(noBlockGap, TYPES), this::keep)
        .run(request(row("h", "hymn"), Row.passage(ROW, PASSAGE_TYPE, "", "John 8:12")), listener);

    assertThat(listener.events())
        .containsExactly("problem h Choose a hymn", "started r1", "skipped r1", "ended FINISHED");
    assertThat(bible.queries()).containsExactly("John 8:12");
  }

  // Rows that still need something typed are Problems too, found with the other early ones (Added
  // 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9; written before the code).

  private static SlideType edited(String key, String tag, String kind, String editor) {
    return new SlideType(
        key,
        Optional.of(key),
        List.of(tag),
        kind,
        Optional.of(editor),
        Optional.empty(),
        OptionalInt.of(50),
        OptionalDouble.of(0.8),
        "text-blocks".equals(editor) ? Optional.of(false) : Optional.empty(),
        Optional.empty());
  }

  /** The types whose rows need something typed, with their editors, and a passage type. */
  private static final List<SlideType> EDITED_TYPES =
      List.of(
          type(PASSAGE_TYPE, TAG, "passage"),
          edited("catechism", "autoppt:title-text 3", "text-blocks", "catechism"),
          edited("spiritual-wisdom", "autoppt:title-text 5", "quote", "quote"),
          sermon("autoppt:title-text 4"),
          edited("announcements", "autoppt:title-text 3", "text-blocks", "text-blocks"),
          // Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11.
          edited("supplications", "autoppt:title-text 3", "text-blocks", "text-blocks"),
          edited("next-week-schedule", "autoppt:schedule", "schedule", "schedule"));

  /** A row of this type with these typed settings; the others empty. */
  private static Row typed(
      String id,
      String type,
      String title,
      String text,
      String speaker,
      Map<String, String> names,
      List<String> items) {
    return new Row(
        new RowId(id), type, title, "", Optional.empty(), text, "", names, speaker, items);
  }

  @Test
  void rowsThatStillNeedSomethingTypedAreProblemsAndTheOthersAreSkippedWithNoCopy() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());

    newRun(google, bible, google, config(LAYOUT_VALUES, EDITED_TYPES), this::keep)
        .run(
            request(
                typed("k", "catechism", "Catechism", " \n ", "", Map.of(), List.of()),
                typed("q", "spiritual-wisdom", "Wisdom", "", "", Map.of(), List.of()),
                typed("s", "sermon", " ", "", "Pastor Lee", Map.of(), List.of()),
                typed("w", "next-week-schedule", "", "", "", Map.of("{Presider}", "  "), List.of()),
                Row.passage(ROW, PASSAGE_TYPE, "", "John 8:12")),
            listener);

    assertThat(listener.events())
        .containsExactly(
            "problem k Type the catechism.",
            "problem q Type the quote.",
            "problem s Type the sermon title and speaker.",
            "problem w Type at least one name.",
            "started r1",
            "skipped r1",
            "ended FINISHED");
    assertThat(google.calls()).containsExactly("checkAccess", "read");
    assertThat(listener.outcome().link()).isEmpty();
    assertThat(lines)
        .contains(
            "WARN run problem row=\"k\" kind=Row code=CATECHISM_EMPTY"
                + " reason=\"Type the catechism.\"",
            "WARN run problem row=\"q\" kind=Row code=QUOTE_EMPTY reason=\"Type the quote.\"",
            "WARN run problem row=\"s\" kind=Row code=SERMON_INCOMPLETE"
                + " reason=\"Type the sermon title and speaker.\"",
            "WARN run problem row=\"w\" kind=Row code=NAMES_EMPTY"
                + " reason=\"Type at least one name.\"");
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 review answers. */
  @Test
  void aCatechismOrQuoteWithNothingToSeeIsAProblemWithNoCopy() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());

    newRun(google, bible, google, config(LAYOUT_VALUES, EDITED_TYPES), this::keep)
        .run(
            request(
                typed("k", "catechism", "Catechism", "****", "", Map.of(), List.of()),
                typed("q", "spiritual-wisdom", "Wisdom", "** **", "", Map.of(), List.of()),
                typed("d", "spiritual-wisdom", "Wisdom", "---", "", Map.of(), List.of()),
                Row.passage(ROW, PASSAGE_TYPE, "", "John 8:12")),
            listener);

    assertThat(listener.events())
        .containsExactly(
            "problem k Type the catechism.",
            "problem q Type the quote.",
            "problem d Type the quote.",
            "started r1",
            "skipped r1",
            "ended FINISHED");
    assertThat(google.calls()).containsExactly("checkAccess", "read");
  }

  /**
   * The items as the service builder hands them: a Supplications item that already starts with a
   * typed number shows the app's number only. Added 2026-12-26, u4-service-builder code-generation,
   * Step 20 review answers; written before the code.
   */
  @Test
  void aSupplicationsItemWithATypedNumberShowsOneNumberOnItsSlide() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());
    SlideType numbered =
        new SlideType(
            "supplications",
            Optional.of("Supplications"),
            List.of("autoppt:title-text 3"),
            "text-blocks",
            Optional.of("text-blocks"),
            Optional.empty(),
            OptionalInt.of(50),
            OptionalDouble.of(0.8),
            Optional.of(true),
            Optional.empty());
    ConfigurationSnapshot config = config(LAYOUT_VALUES, List.of(numbered));
    ServiceBuilder builder =
        new ServiceBuilder(
            config, Clock.fixed(Instant.parse("2026-09-23T14:00:00Z"), ZoneOffset.UTC));
    RowId prayers = builder.add("supplications", Optional.empty());
    builder.setItems(prayers, List.of("1. For the sick", "1) For the church"));

    newRun(google, bible, google, config, (level, line) -> {})
        .run(builder.toRunRequest(builder.snapshot(), "t1", true), listener);

    assertThat(google.writtenRows().getFirst().slides())
        .extracting(slide -> slide.replacements().get("{Text}"))
        .containsExactly("1.\tFor the sick", "2.\tFor the church");
  }

  // A text-blocks row with no item that has text makes no slides and ends Done: it needs no
  // template slide, layout or write (Added 2026-12-25, u4-service-builder code-generation, Step 20
  // feedback 10-11; written before the code). The template here has a slide for the passage only.

  @Test
  void anEmptyAnnouncementsRowBesideAPassageRowIsDoneWithNoSlidesAndNoWrite() {
    assertAnEmptyRowMakesNoSlides("announcements", List.of());
  }

  @Test
  void anEmptySupplicationsRowBesideAPassageRowIsDoneWithNoSlidesAndNoWrite() {
    assertAnEmptyRowMakesNoSlides("supplications", List.of("", "  \n "));
  }

  private void assertAnEmptyRowMakesNoSlides(String type, List<String> items) {
    newRun(slides, bible, slides, config(LAYOUT_VALUES, EDITED_TYPES), this::keep)
        .run(
            request(
                typed("e", type, "Title", "", "", Map.of(), items),
                Row.passage(ROW, PASSAGE_TYPE, "", "John 8:12")),
            listener);

    assertThat(listener.events())
        .containsExactly("started e", "started r1", "done e", "done r1", "ended FINISHED");
    assertThat(slides.calls())
        .containsExactly(
            "checkAccess",
            "read",
            "copyTemplate",
            "clearNotes",
            "writeRow",
            "finish",
            "markFinished");
    assertThat(slides.writtenRows()).extracting(PlannedRow::row).containsExactly(ROW);
    assertThat(listener.outcome().link()).isPresent();
    assertThat(lines).contains("INFO run layout row=\"e\" type=" + type + " slides=0");
  }

  /**
   * Items whose Markdown shows nothing are empty. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes; written before the code.
   */
  @Test
  void anAnnouncementsRowOfItemsWithNothingToSeeIsDoneWithNoSlides() {
    assertAnEmptyRowMakesNoSlides("announcements", List.of("---", "**", "> ", "\u00a0"));
  }

  /**
   * The template has the Presider role only, so a name saved under another role does not count.
   * Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes; written before the
   * code.
   */
  @Test
  void aScheduleWhoseOnlyNamesAreForRolesNotInTheTemplateIsAProblem() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());

    newRun(google, bible, google, config(LAYOUT_VALUES, EDITED_TYPES), (level, line) -> {})
        .run(
            request(
                typed(
                    "w", "next-week-schedule", "", "", "", Map.of("{Usher}", "Peter"), List.of())),
            listener);

    assertThat(listener.events())
        .containsExactly("problem w Type at least one name.", "ended FINISHED");
    assertThat(google.calls()).containsExactly("checkAccess", "read");
  }

  // A run in which every row checks out and no row has anything to make ends before the copy: no
  // PPT is made, nothing moves to the Trash and every row is Done (Added 2026-12-25,
  // u4-service-builder code-generation, Step 20 feedback 12; written before the code).

  @Test
  void aServiceOfOnlyEmptyTextBlocksRowsEndsWithNoPptAndNothingCopiedOrTrashed() {
    newRun(
            slides,
            bible,
            slides,
            config(LAYOUT_VALUES, EDITED_TYPES),
            this::keep,
            () -> 0L,
            cleaner)
        .run(
            request(
                typed("e", "announcements", "Title", "", "", Map.of(), List.of()),
                typed("p", "supplications", "Title", "", "", Map.of(), List.of("", "  \n "))),
            listener);

    assertThat(listener.events())
        .containsExactly("started e", "started p", "done e", "done p", "ended FINISHED");
    // No copy, so no clean notes, write, finish or mark finished either.
    assertThat(slides.calls()).containsExactly("checkAccess", "read");
    assertThat(slides.writtenRows()).isEmpty();
    // "Delete last week's slides" is on in this request: still nothing is moved.
    assertThat(cleaner.trashed()).isEmpty();
    RunOutcome outcome = listener.outcome();
    assertThat(outcome.kind()).isEqualTo(RunOutcome.Kind.FINISHED);
    assertThat(outcome.link()).isEmpty();
    assertThat(outcome.notices()).isEmpty();
    assertThat(outcome.tryAgain()).isFalse();
    assertThat(lines)
        .filteredOn(line -> line.contains("nothing to make"))
        .containsExactly(
            "INFO run end outcome=FINISHED how=nothing to make rows=2 slides=0 seconds=0");
  }

  @Test
  void aProblemInTheChecksStillWinsOverNothingToMake() {
    newRun(slides, bible, slides, config(LAYOUT_VALUES, EDITED_TYPES), this::keep)
        .run(
            request(
                typed("e", "announcements", "Title", "", "", Map.of(), List.of()),
                typed("g", "retired-type", "Old", "", "", Map.of(), List.of())),
            listener);

    assertThat(listener.events())
        .containsExactly(
            "problem g This slide type is no longer available. Remove this row.",
            "started e",
            "skipped e",
            "ended FINISHED");
    assertThat(slides.calls()).containsExactly("checkAccess", "read");
  }

  @Test
  void aMissingSettingStillStopsARunWithNothingToMake() {
    SlideType unnumbered =
        new SlideType(
            "announcements",
            Optional.of("Announcements"),
            List.of("autoppt:title-text 3"),
            "text-blocks",
            Optional.of("text-blocks"),
            Optional.empty(),
            OptionalInt.of(50),
            OptionalDouble.of(0.8),
            Optional.empty(),
            Optional.empty());

    newRun(slides, bible, slides, config(LAYOUT_VALUES, List.of(unnumbered)), this::keep)
        .run(request(typed("e", "announcements", "Title", "", "", Map.of(), List.of())), listener);

    assertThat(listener.events()).containsExactly("skipped e", "ended STOPPED");
    assertThat(listener.outcome().notices()).containsExactly(SETTING_MISSING);
  }

  @Test
  void aSermonRowWithABlankSpeakerIsAProblemBeforeItsPassageIsFetched() {
    newRun(slides, bible, slides, config(LAYOUT_VALUES, EDITED_TYPES), (level, line) -> {})
        .run(request(sermonRowWithoutSpeaker("s", "John 8:12")), listener);

    assertThat(listener.events())
        .containsExactly("problem s Type the sermon title and speaker.", "ended FINISHED");
    assertThat(bible.queries()).isEmpty();
  }

  private static Row sermonRowWithoutSpeaker(String id, String passage) {
    return new Row(
        new RowId(id),
        "sermon",
        "The Light",
        passage,
        Optional.empty(),
        "",
        "",
        Map.of(),
        "",
        List.of());
  }

  @Test
  void aFilledRowOfEachOfThoseKindsIsMade() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());

    newRun(google, bible, google, config(LAYOUT_VALUES, EDITED_TYPES), (level, line) -> {})
        .run(
            request(
                typed("k", "catechism", "Catechism", "Q1. What?", "", Map.of(), List.of()),
                typed("q", "spiritual-wisdom", "Wisdom", "Be humble", "", Map.of(), List.of()),
                typed("s", "sermon", "The Light", "", "Pastor Lee", Map.of(), List.of()),
                typed(
                    "a",
                    "announcements",
                    "Announcements",
                    "Choir at 9\n\n  ",
                    "",
                    Map.of(),
                    List.of("Choir at 9", "  ")),
                typed(
                    "w",
                    "next-week-schedule",
                    "",
                    "",
                    "",
                    Map.of("{Presider}", "Grace"),
                    List.of())),
            listener);

    assertThat(listener.events())
        .containsExactly(
            "started k",
            "started q",
            "started s",
            "started a",
            "started w",
            "done k",
            "done q",
            "done s",
            "done a",
            "done w",
            "ended FINISHED");
    assertThat(listener.outcome().link()).isPresent();
  }

  @Test
  void aPieceTheEsvLeavesOutIsARowProblemLoggedWithItsOwnReason() {
    FakeBibleSource omits =
        new FakeBibleSource()
            .with(
                new Passage(
                    "Matthew 18:11",
                    "Matthew 18:10\u201312",
                    List.of(new VerseRange(40018011, 40018011)),
                    List.of(new Verse(18, 10, "a"), new Verse(18, 12, "b"))));

    loggedRun(omits, slides, "Matthew 18:11");

    assertThat(listener.events())
        .containsExactly(
            "started r1",
            "problem r1 The ESV leaves out 'Matthew 18:11'. Choose another verse.",
            "ended FINISHED");
    assertThat(lines)
        .contains("WARN run layout esv-omits row=\"r1\" ref=\"Matthew 18:11\"")
        .noneMatch(line -> line.contains("cannot-measure"));
  }

  @Test
  void aPieceThatRunsIntoTheNextBookIsARowProblemLoggedWithItsOwnReason() {
    FakeBibleSource crosses =
        new FakeBibleSource()
            .with(
                new Passage(
                    "Genesis 50-Exodus 1",
                    "Genesis 50\u2013Exodus 1",
                    List.of(new VerseRange(1050001, 2001022)),
                    List.of(new Verse(50, 1, "a"), new Verse(1, 1, "b"))));

    loggedRun(crosses, slides, "Genesis 50-Exodus 1");

    assertThat(listener.events())
        .containsExactly(
            "started r1",
            "problem r1 A passage can't run from one book into the next. Split it with ';' (for"
                + " example 'Genesis 50; Exodus 1').",
            "ended FINISHED");
    assertThat(lines)
        .contains("WARN run layout crosses-books row=\"r1\" ref=\"Genesis 50-Exodus 1\"")
        .noneMatch(line -> line.contains("cannot-measure") || line.contains("esv-omits"));
  }

  @Test
  void theLogLinesOfAWholeServiceHoldNoTitleLyricTextOrQuote() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());

    newRun(google, uniqueVerses(), google, CONFIG, this::keep).run(wholeService(), listener);

    assertThat(lines).contains("INFO run start rows=9 template=t1");
    assertThat(lines)
        .filteredOn(line -> line.startsWith("INFO run layout "))
        .hasSize(9)
        .anySatisfy(line -> assertThat(line).startsWith("INFO run layout row=\"h\" type=hymn"));
    for (String line : lines) {
      assertThat(line)
          .doesNotContain(
              LYRIC, NOTICE_TEXT, QUOTE_TEXT, TITLE_TEXT, "UNIQUE", "Kempis", "Grace", "Worship");
    }
    assertNoPassageTextOrSecret();
  }

  @Test
  void aTwoLineTitleIsNamedOnTheRowsLayoutLine() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());
    String longTitle = "a title much too long for one line " + "and more words ".repeat(4);

    newRun(google, bible, google, CONFIG, this::keep)
        .run(request(textRow("a", "announcements", "x", ""), textRowTitled(longTitle)), listener);

    assertThat(lines)
        .anySatisfy(line -> assertThat(line).matches("INFO run layout row=\"b\" .* title=small.*"));
    assertThat(lines)
        .anySatisfy(line -> assertThat(line).matches("INFO run layout row=\"a\" .*slides=1"));
  }

  private static Row textRowTitled(String title) {
    return new Row(
        new RowId("b"),
        "announcements",
        title,
        "",
        Optional.empty(),
        "x",
        "",
        Map.of(),
        "",
        List.of());
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5. */
  @Test
  void eachItemOfATextBlocksRowIsWrittenOnItsOwnSlideWithTheRowsTitle() {
    FakeGoogleSlides google = new FakeGoogleSlides(serviceTemplate());
    Row notices =
        new Row(
            new RowId("a"),
            "announcements",
            "Announcements",
            "",
            Optional.empty(),
            "Choir at 9\n\nBring a friend",
            "",
            Map.of(),
            "",
            List.of("Choir at 9", "Bring a friend"));

    newRun(google, bible, google, CONFIG, (level, line) -> {}).run(request(notices), listener);

    PlannedRow planned = google.writtenRows().getFirst();
    assertThat(planned.slides())
        .extracting(slide -> slide.replacements().get("{Text}"))
        .containsExactly("Choir at 9", "Bring a friend");
    assertThat(planned.slides())
        .extracting(slide -> slide.replacements().get("{Title}"))
        .containsExactly("ANNOUNCEMENTS", "ANNOUNCEMENTS");
    assertThat(google.finishedOrder()).hasSize(2);
    assertThat(listener.events()).containsExactly("started a", "done a", "ended FINISHED");
  }
}
