package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.UiText;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.TemplateInfo;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.settings.UserSettings;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The schedule editor's roles and suggestions against the fakes (frontend-components
 * ScheduleEditor, R27, D1). Added 2026-12-25, u4-service-builder code-generation, Step 15. Written
 * after the code.
 */
class ScheduleRolesViewModelTest {

  private static final List<ScheduleRole> ROLES =
      List.of(new ScheduleRole("Leader", "{Leader}"), new ScheduleRole("Pianist", "{Pianist}"));

  @TempDir Path dir;

  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final FakeGoogleSlides slides =
      new FakeGoogleSlides(new TemplateInfo("t1", List.of(), ROLES, List.of()));
  private final List<ScheduleRolesViewModel.State> states = new ArrayList<>();
  private final List<String> covers = new ArrayList<>();
  private UserSettings settings;
  private ScheduleRolesViewModel model;

  @BeforeEach
  void setUp() throws Exception {
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    settings = new UserSettings(location, files);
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
    model = new ScheduleRolesViewModel(work, slides, settings, monitor, new UiText());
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

  @Test
  void theSuggestionsAreReadEachTimeSoNamesFromTheLastRunAreOffered() throws Exception {
    settings.addSuggestions(List.of("Grace"));
    show();
    assertThat(model.state().suggestions()).containsExactly("Grace");

    settings.addSuggestions(List.of("Peter"));
    show();

    assertThat(model.state().suggestions()).containsExactly("Peter", "Grace");
    assertThat(reads()).isEqualTo(1);
  }
}
