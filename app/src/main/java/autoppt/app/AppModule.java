package autoppt.app;

import autoppt.app.editor.ScheduleRolesViewModel;
import autoppt.app.main.MainWindowViewModel;
import autoppt.app.run.RunFactory;
import autoppt.app.settings.HymnReloads;
import autoppt.app.settings.SettingsViewModel;
import autoppt.app.startup.AppSavedDataReader;
import autoppt.app.work.BackgroundWork;
import autoppt.app.work.UiThread;
import autoppt.app.work.VirtualThreadBackgroundWork;
import autoppt.core.config.Configuration;
import autoppt.core.config.DevConfigFolder;
import autoppt.core.errors.ErrorModel;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PrivateFiles;
import autoppt.core.layout.HymnLayout;
import autoppt.core.layout.PassageLayout;
import autoppt.core.layout.SimpleSlideLayout;
import autoppt.core.layout.TextBlockLayout;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.log.Redactor;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.ConnectivityProbe;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.HymnStorePort;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.ReleaseCheckerPort;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.ports.SlidesCleanerPort;
import autoppt.core.ports.TemplateCopyPort;
import autoppt.core.ports.TemplateReaderPort;
import autoppt.core.run.MakeSlidesRun;
import autoppt.core.secrets.SecretStore;
import autoppt.core.service.ServiceStore;
import autoppt.core.settings.UserSettings;
import autoppt.core.setup.SetupService;
import autoppt.core.startup.SavedDataReader;
import autoppt.core.startup.Startup;
import autoppt.core.time.MonotonicClock;
import autoppt.core.time.RetryOnce;
import autoppt.core.time.Sleeper;
import autoppt.esv.EsvClient;
import autoppt.esv.EsvEndpoints;
import autoppt.google.BrowserOpener;
import autoppt.google.GoogleAuth;
import autoppt.google.GoogleEndpoints;
import autoppt.google.HttpsConnectivityProbe;
import autoppt.google.SlideWriter;
import autoppt.google.SlidesCleaner;
import autoppt.google.TemplateReader;
import autoppt.library.FakeReleaseChecker;
import autoppt.library.HymnStore;
import autoppt.library.LibraryEndpoints;
import autoppt.library.LibrarySync;
import com.google.inject.AbstractModule;
import com.google.inject.Provides;
import com.google.inject.Singleton;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * The one injector's bindings (constraint C-T1: constructor injection only). Main builds the
 * objects that must exist before anything logs or uses a key (the app-data folder, the private
 * files, the redactor and the loaded secret store) and hands them in. Production binds only the
 * fixed production addresses (security-design S5); each adapter keeps its own timeouts as plain
 * constants (NFR2.4; Changed 2026-12-06, simplification).
 */
public final class AppModule extends AbstractModule {

  private final AppDataLocation location;
  private final PrivateFiles files;
  private final Redactor redactor;
  private final SecretStore secrets;
  private final UiThread ui;
  private final Optional<DevConfigFolder> devConfig;

  /** The production bindings, with the configuration read from the library. */
  public AppModule(
      AppDataLocation location,
      PrivateFiles files,
      Redactor redactor,
      SecretStore secrets,
      UiThread ui) {
    this(location, files, redactor, secrets, ui, Optional.empty());
  }

  /**
   * The production bindings; with {@code devConfig}, the configuration files are read from the
   * developer's folder instead of the library (added 2026-12-05, docs/layout-calibration.md).
   */
  public AppModule(
      AppDataLocation location,
      PrivateFiles files,
      Redactor redactor,
      SecretStore secrets,
      UiThread ui,
      Optional<DevConfigFolder> devConfig) {
    this.devConfig = Objects.requireNonNull(devConfig, "devConfig");
    this.location = Objects.requireNonNull(location, "location");
    this.files = Objects.requireNonNull(files, "files");
    this.redactor = Objects.requireNonNull(redactor, "redactor");
    this.secrets = Objects.requireNonNull(secrets, "secret store");
    this.ui = Objects.requireNonNull(ui, "ui");
  }

  @Override
  protected void configure() {
    bind(AppDataLocation.class).toInstance(location);
    bind(PrivateFiles.class).toInstance(files);
    bind(Redactor.class).toInstance(redactor);
    bind(SecretStore.class).toInstance(secrets);
    bind(UiThread.class).toInstance(ui);

    bind(MonotonicClock.class).toInstance(MonotonicClock.system());
    bind(Sleeper.class).toInstance(Sleeper.system());
    bind(Clock.class).toInstance(Clock.systemUTC());

    bind(GoogleEndpoints.class).toInstance(GoogleEndpoints.production());
    bind(EsvEndpoints.class).toInstance(EsvEndpoints.production());
    bind(LibraryEndpoints.class).toInstance(LibraryEndpoints.production());
    bind(BrowserOpener.class).toInstance(BrowserOpener.desktop());

    bind(GoogleAuthPort.class).to(GoogleAuth.class);
    bind(ConnectivityProbe.class).to(HttpsConnectivityProbe.class).in(Singleton.class);
    bind(TemplateReaderPort.class).to(TemplateReader.class).in(Singleton.class);
    bind(SlideWriter.class).in(Singleton.class);
    bind(TemplateCopyPort.class).to(SlideWriter.class);
    bind(SlideWriterPort.class).to(SlideWriter.class);
    // The clean-up after a finished run (W7), used by MakeSlidesRun.
    bind(SlidesCleanerPort.class).to(SlidesCleaner.class);
    bind(EsvClient.class).in(Singleton.class);
    bind(BibleSource.class).to(EsvClient.class);
    bind(LibrarySync.class).in(Singleton.class);
    bind(LibrarySyncPort.class).to(LibrarySync.class);
    // The hymn actions' writes (U5; Added 2026-12-30, u5-hymns-and-sharing Step 11). ShareHymn
    // and ReloadAllHymns are injected as they are.
    bind(HymnStorePort.class).to(HymnStore.class).in(Singleton.class);
    bind(ReleaseCheckerPort.class).to(FakeReleaseChecker.class);

    bind(BackgroundWork.class).to(VirtualThreadBackgroundWork.class);

    // The main window and its parts (U4; Changed 2026-12-25, u4-service-builder Step 18). One of
    // each for the session: the service, the settings dialog's state and the schedule roles,
    // which are read once per session.
    bind(MainWindowViewModel.class).in(Singleton.class);
    // Settings' Reload all hymns clears the main window's hymn edits (U5 Step 17).
    bind(HymnReloads.class).to(MainWindowViewModel.class);
    bind(SettingsViewModel.class).in(Singleton.class);
    bind(ScheduleRolesViewModel.class).in(Singleton.class);
  }

  /** The service file (W5, C9). */
  @Provides
  @Singleton
  ServiceStore serviceStore() {
    return new ServiceStore(location, files);
  }

  /** The error dialog's texts and the support details, with this app's version (R26, R28). */
  @Provides
  @Singleton
  ErrorModel errorModel() {
    return new ErrorModel(AppInfo.VERSION.toString(), redactor);
  }

  /** The configuration from the developer's folder when one is set, otherwise the library's. */
  @Provides
  Configuration configuration(LibrarySyncPort library) {
    return devConfig.map(Configuration::new).orElseGet(() -> new Configuration(library));
  }

  @Provides
  @Singleton
  UserSettings userSettings() {
    return new UserSettings(location, files);
  }

  @Provides
  @Singleton
  SetupService setupService(BibleSource bible, LibrarySyncPort library) {
    return new SetupService(bible, library, secrets, redactor);
  }

  @Provides
  @Singleton
  SavedDataReader savedData(UserSettings settings, LibrarySync library) {
    return new AppSavedDataReader(secrets, settings, library::cacheComplete);
  }

  @Provides
  @Singleton
  Startup startup(
      ConnectivityProbe probe,
      ReleaseCheckerPort releases,
      LibrarySyncPort library,
      SavedDataReader saved,
      Configuration configuration) {
    return new Startup(probe, releases, library, saved, configuration, AppInfo.VERSION);
  }

  @Provides
  RunFactory runs(
      TemplateReaderPort reader,
      TemplateCopyPort copier,
      SlideWriterPort writer,
      BibleSource bible,
      RetryOnce retry,
      SlidesCleanerPort cleaner,
      MonotonicClock clock) {
    // The layouts are made for each run; HymnLayout gets a new unseeded generator (D3).
    return snapshot -> {
      TextMeasurer measurer = TextMeasurer.bundled();
      return new MakeSlidesRun(
          reader,
          copier,
          writer,
          bible,
          retry,
          snapshot,
          new PassageLayout(measurer, snapshot.layout(), snapshot.fonts()),
          new HymnLayout(measurer, snapshot.layout(), snapshot.fonts(), hymnGenerator()),
          new TextBlockLayout(measurer, snapshot.layout(), snapshot.fonts()),
          new SimpleSlideLayout(measurer, snapshot.layout(), snapshot.fonts()),
          cleaner,
          clock);
    };
  }

  /**
   * A new unseeded generator for one run's hymn backgrounds (D3): {@code getDefault} makes a new
   * instance on every call, seeded differently each time.
   */
  static RandomGenerator hymnGenerator() {
    return RandomGenerator.getDefault();
  }
}
