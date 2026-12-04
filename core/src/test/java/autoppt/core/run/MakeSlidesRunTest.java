package autoppt.core.run;

import static org.assertj.core.api.Assertions.assertThat;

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
import autoppt.core.model.RowId;
import autoppt.core.model.SlideRef;
import autoppt.core.model.SlidesFile;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.model.Verse;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import autoppt.core.time.RetryPolicy;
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
            new LayoutSettings(0, 0, 0, "N/A"),
            new FontMap(Map.of("Century Gothic", TextMeasurer.BUNDLED_FAMILY)));
    MakeSlidesRun run =
        new MakeSlidesRun(slides, slides, slides, bible, new RetryPolicy(d -> {}, () -> 0), layout);
    run.run(new RunRequest("t1", ROW, TAG, field), listener);
  }

  @Test
  void onePassageRowIsReadPreparedCopiedWrittenAndFinished() {
    run("John 8:12");

    assertThat(slides.calls())
        .containsExactly(
            "checkAccess", "read", "copyTemplate", "writeRow", "finish", "markFinished");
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

  @Test
  void expiredSignInAndLostConnectionStopTheRun() {
    slides.readFailures().failNext(Kind.SignInExpired);
    run("John 8:12");
    assertThat(listener.outcome().stopReason()).contains(Kind.SignInExpired);

    bible.failing("Ps 23:1", Kind.ConnectionLost);
    run("Ps 23:1");
    assertThat(listener.outcome().stopReason()).contains(Kind.ConnectionLost);
    assertThat(slides.calls()).doesNotContain("copyTemplate");
  }
}
