package autoppt.core.files;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * The app-data folder {@code AutoPPT}: {@code %APPDATA%\AutoPPT} on Windows and {@code
 * ~/Library/Application Support/AutoPPT} on macOS (NFR4.1). It holds secrets.json, settings.json,
 * the lock file, library/ and logs/. This is the one class that knows each system's location.
 */
public final class AppDataLocation {

  static final String FOLDER = "AutoPPT";

  private final Path root;

  private AppDataLocation(Path root) {
    this.root = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
  }

  /** The folder for this computer. */
  public static AppDataLocation forThisSystem() {
    return forSystem(
        System.getProperty("os.name"), System.getenv(), Path.of(System.getProperty("user.home")));
  }

  /** The folder for the named system; split out so each system's rule is tested. */
  static AppDataLocation forSystem(String osName, Map<String, String> environment, Path home) {
    String os = osName.toLowerCase(Locale.ROOT);
    if (os.startsWith("windows")) {
      String appData = environment.get("APPDATA");
      Path base =
          appData == null || appData.isBlank()
              ? home.resolve("AppData").resolve("Roaming")
              : Path.of(appData);
      return new AppDataLocation(base.resolve(FOLDER));
    }
    if (os.startsWith("mac")) {
      return new AppDataLocation(
          home.resolve("Library").resolve("Application Support").resolve(FOLDER));
    }
    // Not a supported system (NFR4.1); used only by a developer's build on another system.
    return new AppDataLocation(home.resolve(".local").resolve("share").resolve(FOLDER));
  }

  /** A folder at a given place, for tests. */
  public static AppDataLocation at(Path root) {
    return new AppDataLocation(root);
  }

  public Path root() {
    return root;
  }

  public Path secretsFile() {
    return root.resolve("secrets.json");
  }

  public Path settingsFile() {
    return root.resolve("settings.json");
  }

  public Path lockFile() {
    return root.resolve("autoppt.lock");
  }

  public Path libraryFolder() {
    return root.resolve("library");
  }

  public Path logsFolder() {
    return root.resolve("logs");
  }
}
