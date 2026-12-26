package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.UiText;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.TemplateInfo;
import autoppt.core.ports.PortFailure.Kind;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The schedule editor's roles against the fakes (frontend-components ScheduleEditor, D1). Added
 * 2026-12-25, u4-service-builder code-generation, Step 15. Written after the code. Changed
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: the name suggestions are
 * removed.
 */
class ScheduleRolesViewModelTest {

  private static final List<ScheduleRole> ROLES =
      List.of(new ScheduleRole("Leader", "{Leader}"), new ScheduleRole("Pianist", "{Pianist}"));

  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final FakeGoogleSlides slides =
      new FakeGoogleSlides(new TemplateInfo("t1", List.of(), ROLES, List.of()));
  private final List<ScheduleRolesViewModel.State> states = new ArrayList<>();
  private final List<String> covers = new ArrayList<>();
  private ScheduleRolesViewModel model;

  @BeforeEach
  void setUp() {
    ConnectionMonitor monitor =
        new ConnectionMonitor(new FakeConnectivityProbe(), work, duration -> {}, System::nanoTime);
    monitor.addListener(
        new ConnectionMonitor.Listener() {
          @Override
          public void lost() {
            covers.add("cover");
          }

          @Override
          public void restored() {}
        });
    model = new ScheduleRolesViewModel(work, slides, monitor, new UiText());
  }

  private void show() {
    model.show(states::add, "t1");
  }

  private long reads() {
    return slides.calls().stream().filter("read"::equals).count();
  }

  @Test
  void whileTheRolesAreReadTheEditorSaysSoThenShowsThemInTemplateOrder() {
    work.hold(TaskKind.SCHEDULE_ROLES);

    show();
    assertThat(model.state().line()).isEqualTo("Getting the roles from the slide template\u2026");
    assertThat(model.state().roles()).isEmpty();

    work.runHeld(TaskKind.SCHEDULE_ROLES);
    assertThat(model.state().roles()).isEqualTo(ROLES);
    assertThat(model.state().line()).isEmpty();
    assertThat(model.state().tryAgain()).isFalse();
    assertThat(states.getLast()).isEqualTo(model.state());
  }

  @Test
  void theRolesAreReadOnceForTheSession() {
    show();
    show();
    show();

    assertThat(reads()).isEqualTo(1);
    assertThat(model.state().roles()).isEqualTo(ROLES);
  }

  @Test
  void aFailureOffersTryAgainWhichReadsTheRolesAgain() {
    slides.readFailures().failNext(Kind.ServerBusy);

    show();
    assertThat(model.state().line()).isEqualTo("Couldn't get the roles from the slide template.");
    assertThat(model.state().tryAgain()).isTrue();
    assertThat(covers).isEmpty();

    model.tryAgain();
    assertThat(model.state().roles()).isEqualTo(ROLES);
    assertThat(model.state().tryAgain()).isFalse();
    assertThat(reads()).isEqualTo(2);
  }

  @Test
  void aLostConnectionShowsTheCoverAndTryAgain() {
    slides.readFailures().failNext(Kind.ConnectionLost);

    show();

    assertThat(covers).containsExactly("cover");
    assertThat(model.state().tryAgain()).isTrue();
  }

  @Test
  void tryAgainDoesNothingWhenNothingFailed() {
    show();
    model.tryAgain();

    assertThat(reads()).isEqualTo(1);
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8. */
  @Test
  void onceReadTheRolesShowAtOnceWithNoFurtherTask() {
    show();
    work.hold(TaskKind.SCHEDULE_ROLES);
    states.clear();

    show();

    assertThat(states).containsExactly(new ScheduleRolesViewModel.State(ROLES, "", false));
    assertThat(work.started()).containsExactly(TaskKind.SCHEDULE_ROLES);
  }

  // The preload. Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 22. Written
  // after the code.

  private static final ScheduleRolesViewModel.State LOADING =
      new ScheduleRolesViewModel.State(
          List.of(), "Getting the roles from the slide template\u2026", false);

  @Test
  void preloadedRolesShowAtOnceWhenARowOpensLater() {
    model.preload("t1");

    show();

    assertThat(states).containsExactly(new ScheduleRolesViewModel.State(ROLES, "", false));
    assertThat(reads()).isEqualTo(1);
  }

  @Test
  void aRowShownWhileThePreloadRunsWaitsForThatRead() {
    work.hold(TaskKind.SCHEDULE_ROLES);
    model.preload("t1");

    show();
    assertThat(states).containsExactly(LOADING);
    work.runHeld(TaskKind.SCHEDULE_ROLES);

    assertThat(states.getLast()).isEqualTo(new ScheduleRolesViewModel.State(ROLES, "", false));
    assertThat(reads()).isEqualTo(1);
    assertThat(work.started()).containsExactly(TaskKind.SCHEDULE_ROLES);
    assertThat(work.refused()).isEmpty();
  }

  @Test
  void aRowShownBeforeThePreloadsEndArrivesDoesNotReadAgain() {
    work.holdEnds(TaskKind.SCHEDULE_ROLES);
    model.preload("t1");

    show();
    work.deliverEnds(TaskKind.SCHEDULE_ROLES);

    assertThat(model.state().roles()).isEqualTo(ROLES);
    assertThat(reads()).isEqualTo(1);
    assertThat(work.started()).containsExactly(TaskKind.SCHEDULE_ROLES);
  }

  @Test
  void aFailedPreloadShowsNothingAndTheNextRowReadsAgain() {
    slides.readFailures().failNext(Kind.ConnectionLost);

    model.preload("t1");
    assertThat(covers).isEmpty();
    assertThat(model.state()).isEqualTo(new ScheduleRolesViewModel.State(List.of(), "", false));

    show();

    assertThat(states).containsExactly(LOADING, new ScheduleRolesViewModel.State(ROLES, "", false));
    assertThat(covers).isEmpty();
    assertThat(reads()).isEqualTo(2);
  }

  @Test
  void aRowThatFailsAfterAFailedPreloadShowsTheFailureAndTheCover() {
    slides.readFailures().failNext(Kind.ConnectionLost).failNext(Kind.ConnectionLost);
    model.preload("t1");

    show();

    assertThat(model.state().line()).isEqualTo("Couldn't get the roles from the slide template.");
    assertThat(model.state().tryAgain()).isTrue();
    assertThat(covers).containsExactly("cover");
    assertThat(reads()).isEqualTo(2);
  }

  @Test
  void aPreloadThatFailsWhileARowWaitsShowsTheFailureAndTheCover() {
    slides.readFailures().failNext(Kind.ConnectionLost);
    work.hold(TaskKind.SCHEDULE_ROLES);
    model.preload("t1");
    show();

    work.runHeld(TaskKind.SCHEDULE_ROLES);

    assertThat(states.getLast().line())
        .isEqualTo("Couldn't get the roles from the slide template.");
    assertThat(states.getLast().tryAgain()).isTrue();
    assertThat(covers).containsExactly("cover");
    assertThat(reads()).isEqualTo(1);
  }

  @Test
  void preloadingTwiceReadsOnce() {
    work.hold(TaskKind.SCHEDULE_ROLES);
    model.preload("t1");
    model.preload("t1");
    work.runHeld(TaskKind.SCHEDULE_ROLES);

    model.preload("t1");

    assertThat(reads()).isEqualTo(1);
    assertThat(work.started()).containsExactly(TaskKind.SCHEDULE_ROLES);
    assertThat(work.refused()).isEmpty();
  }

  @Test
  void aPreloadWithNoTemplateDoesNothing() {
    model.preload("");

    assertThat(work.started()).isEmpty();
  }
}
