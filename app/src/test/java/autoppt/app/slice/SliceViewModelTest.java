package autoppt.app.slice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import autoppt.app.RecordingAuth;
import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.run.RunFactory;
import autoppt.app.ui.UiText;
import autoppt.app.work.BackgroundWork;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.app.work.TestUiThread;
import autoppt.app.work.VirtualThreadBackgroundWork;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.fakes.FakeSlidesCleaner;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.layout.HymnLayout;
import autoppt.core.layout.PassageLayout;
import autoppt.core.layout.SimpleSlideLayout;
import autoppt.core.layout.TextBlockLayout;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Passage;
import autoppt.core.model.Placeholder;
import autoppt.core.model.SlidesFile;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.model.Verse;
import autoppt.core.model.VerseRange;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.run.MakeSlidesRun;
import autoppt.core.run.RunRequest;
import autoppt.core.settings.UserSettings;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.testing.U2;
import autoppt.core.time.MonotonicClock;
import autoppt.core.time.RetryOnce;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@U2
class SliceViewModelTest {

  private static final String TAG = "autoppt:title-text 2";
  private static final URI COPY_LINK =
      URI.create("https://docs.google.com/presentation/d/copy1/edit");
  private static final String COULD_NOT_MAKE =
      "Couldn't make the slides. Try again. If it keeps happening, contact the developer.";

  @TempDir Path dir;

  private final FakeGoogleSlides slides = new FakeGoogleSlides(template());
  private final FakeBibleSource bible =
      new FakeBibleSource()
          .with(
              new Passage(
                  "John 8:12",
                  "John 8:12",
                  List.of(new VerseRange(43008012, 43008012)),
                  List.of(new Verse(8, 12, "I am the light"))));
  private final RecordingAuth auth = new RecordingAuth(new FakeGoogleAuth());
  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final List<SliceViewModel.State> states = new CopyOnWriteArrayList<>();
  private final List<String> events = new CopyOnWriteArrayList<>();
  private final AtomicReference<SliceViewModel.State> latest = new AtomicReference<>();
  private ConfigurationSnapshot configuration;
  private UserSettings settings;
  private final FakeSlidesCleaner cleaner = new FakeSlidesCleaner();

  private static TemplateInfo template() {
    Placeholder text =
        new Placeholder(
            "{Text}", Optional.of(new BoxSize(800, 400, 28)), Optional.of("Century Gothic"));
    return new TemplateInfo(
        "t1",
        List.of(new TemplateSlide("s2", List.of(TAG), List.of(text), Set.of())),
        List.of(),
        List.of());
  }

  @BeforeEach
  void setUp() throws Exception {
    configuration = new Configuration(ConfigFiles.libraryWithConfig(new FakeLibrarySync())).load();
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    settings = new UserSettings(location, files);
    settings.saveName("Grace");
  }

  private SliceViewModel model(BackgroundWork background) {
    ConnectionMonitor monitor =
        new ConnectionMonitor(
            new FakeConnectivityProbe(), background, duration -> {}, System::nanoTime);
    monitor.addListener(
        new ConnectionMonitor.Listener() {
          @Override
          public void lost() {
            events.add("cover");
          }

          @Override
          public void restored() {
            events.add("uncover");
          }
        });
    RunFactory runs =
        snapshot ->
            new MakeSlidesRun(
                slides,
                slides,
                slides,
                bible,
                new RetryOnce(duration -> {}),
                snapshot,
                new PassageLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()),
                new HymnLayout(
                    TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts(), new Random(1)),
                new TextBlockLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()),
                new SimpleSlideLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()),
                cleaner,
                MonotonicClock.system());
    return new SliceViewModel(background, runs, auth, settings, monitor, new UiText());
  }

  private final SliceViewModel.Listener listener =
      new SliceViewModel.Listener() {
        @Override
        public void changed(SliceViewModel.State state) {
          states.add(state);
          latest.set(state);
        }

        @Override
        public void openLink(URI link) {
          events.add("open " + link);
        }

        @Override
        public void copyLink(URI link) {
          events.add("copy " + link);
        }

        @Override
        public void focusPassage() {
          events.add("focus passage");
        }

        @Override
        public void openSignInAgain() {
          events.add("sign in again on " + Thread.currentThread().getName());
        }
      };

  private SliceViewModel opened() {
    SliceViewModel model = model(work);
    model.open(listener, configuration, List.of("Couldn't check for hymn updates"));
    return model;
  }

  private SliceViewModel.State last() {
    return states.getLast();
  }

  @Test
  void withoutTheS2PropertyTheRequestIsTheOneTypedPassageRow() {
    SliceViewModel model = opened();
    model.passageChanged("Psalm 119:9-10; Psalm 119:97-104");

    RunRequest request = model.request().orElseThrow();

    assertThat(request.rows())
        .extracting(row -> row.id().value(), RunRequest.Row::slideType, RunRequest.Row::passage)
        .containsExactly(tuple("slice-1", "bible-passage", "Psalm 119:9-10; Psalm 119:97-104"));
  }

  @Test
  void withTheS2PropertyTheAnnouncementsAndSpiritualWisdomRowsFollowThePassageRow() {
    SliceViewModel model = opened();
    model.passageChanged("Psalm 119:9-10; Psalm 119:97-104");
    System.setProperty(S2Rows.PROPERTY, "true");
    RunRequest request;
    try {
      request = model.request().orElseThrow();
    } finally {
      System.clearProperty(S2Rows.PROPERTY);
    }

    assertThat(request.rows())
        .extracting(RunRequest.Row::slideType, RunRequest.Row::title)
        .containsExactly(
            tuple("bible-passage", ""),
            tuple("announcements", "Announcements"),
            tuple("spiritual-wisdom", "Spiritual Wisdom and Profound Sayings"));
    assertThat(request.rows().get(1).text())
        .contains("9. Bible study meets", "10. The church picnic", "so we know how many people");
    assertThat(request.rows().get(2).text()).isEqualTo(S2Rows.QUOTE);
    assertThat(request.rows().get(2).source()).isEqualTo("Martin Luther King Jr.");
  }

  @Test
  void itGreetsBySavedNameAndShowsStartUpsNote() {
    opened();

    assertThat(last().greeting()).isEqualTo("Hi Grace");
    assertThat(last().notices()).containsExactly("Couldn't check for hymn updates");
    assertThat(last().makeSlidesEnabled()).isTrue();
    assertThat(work.started()).containsExactly(TaskKind.LOAD);
  }

  @Test
  void anEmptyPassageShowsChooseAPassageAndNothingRuns() {
    SliceViewModel model = opened();

    model.passageChanged("  ");
    model.makeSlides();

    assertThat(last().fieldWarning()).isEqualTo("\u26a0 Choose a passage");
    assertThat(work.started()).doesNotContain(TaskKind.RUN);
    assertThat(slides.calls()).isEmpty();
  }

  @Test
  void aRunGoesOffTheUiThreadShowsItsRowAndOpensAndCopiesTheLink() {
    SliceViewModel model = opened();
    model.passageChanged("John 8:12");

    model.makeSlides();

    assertThat(states)
        .anySatisfy(
            state -> {
              assertThat(state.running()).isTrue();
              assertThat(state.makeSlidesEnabled()).isFalse();
              assertThat(state.rowLine()).isEqualTo("\u27f3 In progress");
            });
    assertThat(last().rowLine()).isEqualTo("\u2714 Done");
    assertThat(last().link()).contains(COPY_LINK);
    assertThat(last().makeSlidesEnabled()).isTrue();
    assertThat(last().notices()).isEmpty();
    assertThat(work.started()).containsExactly(TaskKind.LOAD, TaskKind.RUN);
    model.copyLink();
    assertThat(events).containsExactly("open " + COPY_LINK, "focus passage", "copy " + COPY_LINK);
  }

  // U4 Step 7 (Changed 2026-12-25): until the main window (Step 18), a slice run also runs the
  // clean-up, with the saved "Delete last week's slides when I make new ones" option.

  @Test
  void aFinishedRunMovesLastWeeksSlidesToTheTrashWhileTheOptionIsOnItsDefault() {
    cleaner.withFile("old1", "Service 20 Sep", SlidesFile.State.FINISHED);
    SliceViewModel model = opened();
    model.passageChanged("John 8:12");

    model.makeSlides();

    assertThat(cleaner.trashed()).containsExactly("old1");
    assertThat(last().notices())
        .containsExactly(
            "Last week's slides ('Service 20 Sep') were moved to the Trash. You can restore them"
                + " from there for 30 days.");
  }

  @Test
  void withTheOptionSavedOffLastWeeksSlidesAreKept() throws Exception {
    settings.saveDeleteLastWeeks(false);
    cleaner.withFile("old1", "Service 20 Sep", SlidesFile.State.FINISHED);
    SliceViewModel model = opened();
    model.passageChanged("John 8:12");

    model.makeSlides();

    assertThat(cleaner.trashed()).isEmpty();
    assertThat(last().notices()).isEmpty();
  }

  @Test
  void aPassageThatCannotBeFoundIsARowProblemUnderTheFieldAndNothingOpens() {
    SliceViewModel model = opened();
    model.passageChanged("Jhon 3:16");

    model.makeSlides();

    assertThat(last().rowLine()).isEqualTo("\u26a0 Problem: We couldn't find 'Jhon 3:16'");
    assertThat(last().fieldWarning()).isEqualTo("\u26a0 We couldn't find 'Jhon 3:16'");
    assertThat(last().link()).isEmpty();
    assertThat(events).containsExactly("focus passage");
    assertThat(slides.calls()).containsExactly("checkAccess", "read");
  }

  @Test
  void aRowThatFailsAfterTheCopyMakesNothingAndOffersTryAgain() {
    // All or nothing (changed 2026-12-06): the copy goes to the Trash and no link is shown.
    slides.writeFailures().failAlways(Kind.AccessDenied);
    SliceViewModel model = opened();
    model.passageChanged("John 8:12");

    model.makeSlides();

    assertThat(last().rowLine()).isEqualTo("\u2013 Skipped");
    // The copy was moved to the Trash, so the run says so (R19; Changed 2026-12-25, U4 Step 4).
    assertThat(last().notices())
        .containsExactly(COULD_NOT_MAKE, "The unfinished PPT was moved to the Trash.");
    assertThat(last().link()).isEmpty();
    assertThat(last().tryAgainShown()).isTrue();
    assertThat(last().tryAgainEnabled()).isTrue();
    assertThat(last().signInAgainShown()).isFalse();
    assertThat(slides.trashed()).containsExactly("copy1");
    assertThat(events).containsExactly("focus passage");
  }

  @Test
  void tryAgainRunsMakeSlidesAgainWithTheSamePassage() {
    slides.writeFailures().failAlways(Kind.AccessDenied);
    SliceViewModel model = opened();
    model.passageChanged("John 8:12");
    model.makeSlides();
    slides.writeFailures().clear();

    model.tryAgain();

    assertThat(work.started()).containsExactly(TaskKind.LOAD, TaskKind.RUN, TaskKind.RUN);
    assertThat(last().rowLine()).isEqualTo("\u2714 Done");
    assertThat(last().passage()).isEqualTo("John 8:12");
    assertThat(last().notices()).isEmpty();
    assertThat(last().tryAgainShown()).isFalse();
    URI second = URI.create("https://docs.google.com/presentation/d/copy2/edit");
    assertThat(last().link()).contains(second);
    assertThat(events).containsExactly("focus passage", "open " + second, "focus passage");
  }

  @Test
  void tryAgainRunsWhatIsInTheFieldNowLikeMakeSlides() {
    // Item 15.3 (2026-12-06): Try again is the same as pressing Make slides.
    slides.writeFailures().failAlways(Kind.AccessDenied);
    SliceViewModel model = opened();
    model.passageChanged("John 8:12");
    model.makeSlides();
    slides.writeFailures().clear();
    model.passageChanged("Jhon 3:16");

    model.tryAgain();

    assertThat(last().passage()).isEqualTo("Jhon 3:16");
    assertThat(last().rowLine()).isEqualTo("\u26a0 Problem: We couldn't find 'Jhon 3:16'");
    assertThat(slides.calls().stream().filter("copyTemplate"::equals)).hasSize(1);
  }

  @Test
  void theNewSetupFileMessageOffersTryAgainWithTheSamePassage() {
    slides.accessFailures().failNext(Kind.KeyRejected);
    SliceViewModel model = opened();
    model.passageChanged("John 8:12");
    model.makeSlides();
    assertThat(last().notices()).anySatisfy(notice -> assertThat(notice).contains("setup file"));
    assertThat(last().tryAgainShown()).isTrue();
    assertThat(last().signInAgainShown()).isFalse();

    model.tryAgain();

    assertThat(work.started()).containsExactly(TaskKind.LOAD, TaskKind.RUN, TaskKind.RUN);
    assertThat(last().rowLine()).isEqualTo("\u2714 Done");
    assertThat(last().link()).contains(COPY_LINK);
  }

  @Test
  void aLostConnectionOffersNoTryAgainAndTryAgainThenDoesNothing() {
    bible.failing("John 8:12", Kind.ConnectionLost);
    SliceViewModel model = opened();
    model.passageChanged("John 8:12");
    model.makeSlides();
    assertThat(last().tryAgainShown()).isFalse();
    assertThat(last().tryAgainEnabled()).isFalse();

    model.tryAgain();

    assertThat(work.started()).containsExactly(TaskKind.LOAD, TaskKind.RUN);
  }

  @Test
  void anExpiredSignInStopsTheRunAndSignInAgainSignsOutFirstKeepingThePassage() {
    slides.accessFailures().failNext(Kind.SignInExpired);
    SliceViewModel model = opened();
    model.passageChanged("John 8:12");

    model.makeSlides();
    assertThat(last().rowLine()).isEqualTo("\u2013 Skipped");
    assertThat(last().notices()).containsExactly("\u26a0 Please sign in with Google again.");
    assertThat(last().signInAgainShown()).isTrue();
    assertThat(last().signInAgainEnabled()).isTrue();
    assertThat(last().tryAgainShown()).isFalse();

    model.signInAgain();
    assertThat(work.started()).containsExactly(TaskKind.LOAD, TaskKind.RUN, TaskKind.SIGN_OUT);
    assertThat(events).contains("sign in again on " + Thread.currentThread().getName());
    assertThat(auth.calls()).hasSize(1).first().asString().startsWith("signOut");
    model.signedInAgain();
    assertThat(last().signInAgainShown()).isFalse();
    assertThat(last().passage()).isEqualTo("John 8:12");
    assertThat(events).endsWith("focus passage");
  }

  @Test
  void aSignOutThatBlocksNeverBlocksTheUiThreadAndItsEndArrivesThroughTheListener()
      throws Exception {
    slides.accessFailures().failNext(Kind.SignInExpired);
    CountDownLatch release = new CountDownLatch(1);
    auth.blockSignOutUntil(release);
    try (TestUiThread ui = new TestUiThread()) {
      VirtualThreadBackgroundWork background = new VirtualThreadBackgroundWork(ui);
      SliceViewModel model = model(background);
      ui.call(
          () -> {
            model.open(listener, configuration, List.of());
            model.passageChanged("John 8:12");
            model.makeSlides();
          },
          Duration.ofSeconds(5));
      await(SliceViewModel.State::signInAgainEnabled);

      // The call returns on the UI thread although the sign-out stays blocked until released, so
      // it must not wait for it; the 5 s is room for a slow runner.
      ui.call(model::signInAgain, Duration.ofSeconds(5));
      assertThat(auth.awaitSignOutEntered(Duration.ofSeconds(5))).isTrue();
      ui.call(() -> events.add("ui still answers"), Duration.ofSeconds(5));
      assertThat(latest.get().signInAgainEnabled()).isFalse();
      assertThat(events).doesNotContain("sign in again on " + TestUiThread.NAME);

      release.countDown();
      awaitEvent("sign in again on " + TestUiThread.NAME);
      assertThat(events).containsSubsequence("ui still answers", "sign in again on test-ui");
      assertThat(auth.calls()).containsExactly("signOut on autoppt-sign_out");
      background.shutdown();
    }
  }

  @Test
  void aLostConnectionStopsTheRunShowsTheCoverAndTurnsMakeSlidesBackOn() {
    bible.failing("John 8:12", Kind.ConnectionLost);
    SliceViewModel model = opened();
    model.passageChanged("John 8:12");

    model.makeSlides();

    assertThat(events).containsExactly("cover", "focus passage");
    assertThat(last().notices()).containsExactly("The internet connection was lost");
    assertThat(last().rowLine()).isEqualTo("\u2013 Skipped");
    assertThat(last().makeSlidesEnabled()).isTrue();
    assertThat(slides.calls()).doesNotContain("copyTemplate");
  }

  @Test
  void aClickAfterTheRunSentItsEndButBeforeTheTaskIsFreedChangesNothing() throws Exception {
    // R8-03: the run has sent runEnded from inside the task, but RUN is still marked active.
    SteppedWork stepped = new SteppedWork();
    SliceViewModel model = model(stepped);
    model.open(listener, configuration, List.of());
    model.passageChanged("John 8:12");
    model.makeSlides();
    assertThat(stepped.runTask(TaskKind.RUN)).isTrue();
    SliceViewModel.State before = model.state();
    int changes = states.size();

    model.makeSlides();

    assertThat(model.state()).isEqualTo(before);
    assertThat(states).hasSize(changes);
    assertThat(stepped.started()).containsExactly(TaskKind.LOAD, TaskKind.RUN);

    stepped.free(TaskKind.RUN);
    stepped.deliver(TaskKind.RUN);
    assertThat(last().rowLine()).isEqualTo("\u2714 Done");
    assertThat(last().link()).contains(COPY_LINK);
    assertThat(last().makeSlidesEnabled()).isTrue();
    assertThat(events).containsExactly("open " + COPY_LINK, "focus passage");
  }

  @Test
  void makeSlidesIsRefusedWhileTheRunKindIsStillRunningEvenAfterItsEnd() throws Exception {
    slides.writeFailures().failAlways(Kind.AccessDenied);
    SteppedWork stepped = new SteppedWork();
    SliceViewModel model = model(stepped);
    model.open(listener, configuration, List.of());
    model.passageChanged("John 8:12");
    model.makeSlides();
    assertThat(stepped.runTask(TaskKind.RUN)).isTrue();
    // A work that delivers the end before it frees the kind: the click must still be refused.
    stepped.deliver(TaskKind.RUN);
    SliceViewModel.State ended = model.state();
    assertThat(ended.notices())
        .containsExactly(COULD_NOT_MAKE, "The unfinished PPT was moved to the Trash.");
    assertThat(ended.tryAgainEnabled()).isTrue();
    int changes = states.size();

    model.makeSlides();

    assertThat(model.state()).isEqualTo(ended);
    assertThat(states).hasSize(changes);
    assertThat(stepped.started()).containsExactly(TaskKind.LOAD, TaskKind.RUN);

    stepped.free(TaskKind.RUN);
    model.makeSlides();
    assertThat(stepped.started()).containsExactly(TaskKind.LOAD, TaskKind.RUN, TaskKind.RUN);
  }

  @Test
  void whileARunIsInProgressMakeSlidesIsDisabledAndASecondClickStartsNoRun() throws Exception {
    // AC3.5.1: the run has started but has not reached its end.
    SteppedWork stepped = new SteppedWork();
    SliceViewModel model = model(stepped);
    model.open(listener, configuration, List.of());
    model.passageChanged("John 8:12");
    model.makeSlides();
    SliceViewModel.State inProgress = model.state();
    assertThat(inProgress.running()).isTrue();
    assertThat(inProgress.makeSlidesEnabled()).isFalse();
    assertThat(last()).isEqualTo(inProgress);
    int changes = states.size();

    model.makeSlides();

    assertThat(model.state()).isEqualTo(inProgress);
    assertThat(states).hasSize(changes);
    assertThat(stepped.started()).containsExactly(TaskKind.LOAD, TaskKind.RUN);
    assertThat(slides.calls()).isEmpty();
  }

  /**
   * A background work driven step by step: a task runs only when asked (its events reach the
   * listener at once), and the end is delivered and the kind freed in separate steps.
   */
  private static final class SteppedWork implements BackgroundWork {
    private record Pending(Task<?> task, TaskListener<?> listener) {}

    private final java.util.Map<TaskKind, Pending> pending =
        new java.util.EnumMap<>(TaskKind.class);
    private final java.util.Map<TaskKind, Object> results = new java.util.EnumMap<>(TaskKind.class);
    private final Set<TaskKind> active = java.util.EnumSet.noneOf(TaskKind.class);
    private final List<TaskKind> started = new java.util.ArrayList<>();

    @Override
    public <T> boolean run(TaskKind kind, Task<T> task, TaskListener<T> listener) {
      if (kind == TaskKind.LOAD) {
        started.add(kind);
        try {
          listener.succeeded(task.run(Runnable::run));
        } catch (Exception e) {
          throw new AssertionError(e);
        }
        return true;
      }
      if (!active.add(kind)) {
        return false;
      }
      started.add(kind);
      pending.put(kind, new Pending(task, listener));
      return true;
    }

    boolean runTask(TaskKind kind) throws Exception {
      Pending one = pending.get(kind);
      if (one == null) {
        return false;
      }
      results.put(kind, one.task().run(Runnable::run));
      return true;
    }

    @SuppressWarnings("unchecked")
    void deliver(TaskKind kind) {
      Pending one = pending.remove(kind);
      ((TaskListener<Object>) one.listener()).succeeded(results.remove(kind));
    }

    void free(TaskKind kind) {
      active.remove(kind);
    }

    List<TaskKind> started() {
      return List.copyOf(started);
    }

    @Override
    public boolean isRunning(TaskKind kind) {
      return active.contains(kind);
    }

    @Override
    public void shutdown() {}
  }

  private void await(Predicate<SliceViewModel.State> wanted) throws InterruptedException {
    long end = System.nanoTime() + Duration.ofSeconds(5).toNanos();
    while (System.nanoTime() < end) {
      SliceViewModel.State state = latest.get();
      if (state != null && wanted.test(state)) {
        return;
      }
      Thread.sleep(5);
    }
    throw new AssertionError("no such state; last was " + latest.get());
  }

  private void awaitEvent(String event) throws InterruptedException {
    long end = System.nanoTime() + Duration.ofSeconds(5).toNanos();
    while (System.nanoTime() < end) {
      if (events.contains(event)) {
        return;
      }
      Thread.sleep(5);
    }
    throw new AssertionError("no event " + event + "; events were " + events);
  }
}
