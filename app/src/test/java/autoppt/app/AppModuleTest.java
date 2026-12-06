package autoppt.app;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.work.BackgroundWork;
import autoppt.core.config.Configuration;
import autoppt.core.config.DevConfigFolder;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.ports.TemplateCopyPort;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.time.TimeLimits;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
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

  @Test
  void aDevConfigFolderIsWhereTheInjectedConfigurationReadsItsFiles() throws Exception {
    Path config = dir.resolve("dev-config");
    Files.createDirectories(config.resolve("presets"));
    Files.writeString(config.resolve("app.yaml"), ConfigFiles.APP);
    Files.writeString(config.resolve("slide-types.yaml"), ConfigFiles.TYPES);
    Files.writeString(config.resolve("presets/normal.yaml"), ConfigFiles.NORMAL);
    Files.writeString(
        config.resolve("layout.yaml"),
        ConfigFiles.LAYOUT.replace("safetyMargin: 0", "safetyMargin: 12"));
    Files.writeString(config.resolve("fonts.yaml"), ConfigFiles.FONTS);
    Optional<DevConfigFolder> dev = DevConfigFolder.open(config.toString(), (level, line) -> {});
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
                Runnable::run,
                dev));

    // The library cache is empty: only the folder can give these values.
    assertThat(injector.getInstance(Configuration.class).load().layout().safetyMargin())
        .isEqualTo(12);
    assertThat(injector.getInstance(ScreenFlow.class)).isNotNull();
  }
}
