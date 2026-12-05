package autoppt.app;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.work.BackgroundWork;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.ports.TemplateCopyPort;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.time.TimeLimits;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The one injector builds every screen's view model with the production bindings, and no window.
 */
@autoppt.core.testing.U2
class AppModuleTest {

  @TempDir Path dir;

  @Test
  void theInjectorBuildsTheScreenFlowWithOneInstanceOfEachSharedPart() {
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    Redactor redactor = new Redactor();
    Injector injector =
        Guice.createInjector(
            new AppModule(
                location,
                files,
                redactor,
                new FileSecretStore(location, files, redactor),
                TimeLimits.standard(),
                Runnable::run));

    assertThat(injector.getInstance(ScreenFlow.class)).isNotNull();
    assertThat(injector.getInstance(TimeLimits.class)).isEqualTo(TimeLimits.standard());
    assertThat(injector.getInstance(TemplateCopyPort.class))
        .isSameAs(injector.getInstance(SlideWriterPort.class));
    assertThat(injector.getInstance(GoogleAuthPort.class))
        .isSameAs(injector.getInstance(GoogleAuthPort.class));
    assertThat(injector.getInstance(LibrarySyncPort.class))
        .isSameAs(injector.getInstance(LibrarySyncPort.class));
    assertThat(injector.getInstance(BackgroundWork.class))
        .isSameAs(injector.getInstance(BackgroundWork.class));
  }
}
