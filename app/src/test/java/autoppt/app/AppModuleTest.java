package autoppt.app;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.editor.ScheduleRolesViewModel;
import autoppt.app.main.MainWindowViewModel;
import autoppt.app.run.RunFactory;
import autoppt.app.settings.SettingsViewModel;
import autoppt.app.work.BackgroundWork;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.config.DevConfigFolder;
import autoppt.core.errors.ErrorModel;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.hymns.ReloadAllHymns;
import autoppt.core.hymns.ShareHymn;
import autoppt.core.log.Redactor;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.HymnStorePort;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.ports.SlidesCleanerPort;
import autoppt.core.ports.TemplateCopyPort;
import autoppt.core.run.MakeSlidesRun;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.service.ServiceStore;
import autoppt.core.testing.ConfigFiles;
import autoppt.google.SlidesCleaner;
import autoppt.library.HymnStore;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;
import java.util.stream.LongStream;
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
                Runnable::run));

    assertThat(injector.getInstance(ScreenFlow.class)).isNotNull();
    assertThat(injector.getInstance(TemplateCopyPort.class))
        .isSameAs(injector.getInstance(SlideWriterPort.class));
    assertThat(injector.getInstance(GoogleAuthPort.class))
        .isSameAs(injector.getInstance(GoogleAuthPort.class));
    assertThat(injector.getInstance(LibrarySyncPort.class))
        .isSameAs(injector.getInstance(LibrarySyncPort.class));
    assertThat(injector.getInstance(BackgroundWork.class))
        .isSameAs(injector.getInstance(BackgroundWork.class));
    // U4 Step 6: the clean-up port is the Google one (Changed 2026-12-25).
    assertThat(injector.getInstance(SlidesCleanerPort.class)).isInstanceOf(SlidesCleaner.class);
    // U5 Step 11: the hymn actions can be built (Added 2026-12-30).
    assertThat(injector.getInstance(HymnStorePort.class)).isInstanceOf(HymnStore.class);
    assertThat(injector.getInstance(ShareHymn.class)).isNotNull();
    assertThat(injector.getInstance(ReloadAllHymns.class)).isNotNull();
  }

  @Test
  void theMainWindowsViewModelsTheServiceFileAndTheErrorModelAreOneEachForTheSession() {
    // Added 2026-12-25, u4-service-builder code-generation, Step 18.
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
                Runnable::run));

    for (Class<?> type :
        List.of(
            MainWindowViewModel.class,
            SettingsViewModel.class,
            ScheduleRolesViewModel.class,
            ServiceStore.class,
            ErrorModel.class)) {
      assertThat(injector.getInstance(type)).as(type.getSimpleName()).isNotNull();
      assertThat(injector.getInstance(type)).isSameAs(injector.getInstance(type));
    }
    assertThat(injector.getInstance(ErrorModel.class).supportText("CODE", new RuntimeException()))
        .startsWith("AutoPPT " + AppInfo.VERSION);
  }

  @Test
  void eachHymnGeneratorIsANewUnseededOne() {
    RandomGenerator first = AppModule.hymnGenerator();
    RandomGenerator second = AppModule.hymnGenerator();

    assertThat(first).isNotSameAs(second);
    // Unseeded: two generators do not start the same sequence (a chance of about 2 to the -256).
    assertThat(LongStream.generate(first::nextLong).limit(4).boxed().toList())
        .isNotEqualTo(LongStream.generate(second::nextLong).limit(4).boxed().toList());
  }

  @Test
  void theRunFactoryMakesANewRunWithItsOwnLayoutsForEachRun() throws Exception {
    Injector injector = injectorWithDevConfig();
    ConfigurationSnapshot snapshot = injector.getInstance(Configuration.class).load();
    RunFactory runs = injector.getInstance(RunFactory.class);

    MakeSlidesRun first = runs.create(snapshot);
    MakeSlidesRun second = runs.create(snapshot);

    assertThat(first).isNotNull().isNotSameAs(second);
  }

  @Test
  void aDevConfigFolderIsWhereTheInjectedConfigurationReadsItsFiles() throws Exception {
    Injector injector = injectorWithDevConfig();

    // The library cache is empty: only the folder can give these values.
    assertThat(injector.getInstance(Configuration.class).load().layout().safetyMargin())
        .contains(12.0);
    assertThat(injector.getInstance(ScreenFlow.class)).isNotNull();
  }

  private Injector injectorWithDevConfig() throws Exception {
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
    return Guice.createInjector(
        new AppModule(
            location,
            files,
            redactor,
            new FileSecretStore(location, files, redactor),
            Runnable::run,
            dev));
  }
}
