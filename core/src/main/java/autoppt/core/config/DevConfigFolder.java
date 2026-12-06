package autoppt.core.config;

import autoppt.core.log.LogRef;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import org.slf4j.event.Level;

/**
 * The developer's configuration folder (added 2026-12-05, the developer's request; see
 * docs/layout-calibration.md). When the JVM property {@value #PROPERTY} names a folder, the five
 * configuration files are read from it on every start instead of from the library cache, so a
 * change to {@code layout.yaml} or {@code fonts.yaml} is tried with no commit to the shared
 * library. The folder is laid out like the library's {@code config/} folder: {@code app.yaml},
 * {@code slide-types.yaml}, {@code presets/normal.yaml}, {@code layout.yaml} and {@code
 * fonts.yaml}. The first start, the library download and the hymns are unchanged.
 *
 * <p>Only the Gradle {@code run} task sets the property, from {@code -PdevConfigDir}; the packaged
 * app's launch options never do.
 */
public final class DevConfigFolder implements ConfigSource {

  /** The JVM property that names the folder. */
  public static final String PROPERTY = "autoppt.dev.configDir";

  private static final String LIBRARY_FOLDER = "config/";

  private static final List<String> FILES =
      List.of(
          Configuration.APP,
          Configuration.SLIDE_TYPES,
          Configuration.NORMAL_PRESET,
          Configuration.LAYOUT,
          Configuration.FONTS);

  private final Path folder;

  /** The file read last, to name the file in a message when a file is not valid. */
  private volatile String lastRead = "";

  private DevConfigFolder(Path folder) {
    this.folder = folder;
  }

  /** The folder at {@code path}, a relative path resolved against the working folder. */
  static DevConfigFolder at(String path) {
    return new DevConfigFolder(Path.of(path).toAbsolutePath().normalize());
  }

  /**
   * The folder the property value names, checked, after one WARN naming it; empty when the value is
   * null or blank, which is the normal app.
   *
   * @throws DevConfigProblem when the folder or a file is missing, cannot be read or is not valid
   */
  public static Optional<DevConfigFolder> open(String value, BiConsumer<Level, String> log)
      throws DevConfigProblem {
    if (value == null || value.isBlank()) {
      return Optional.empty();
    }
    DevConfigFolder dev = at(value.strip());
    log.accept(
        Level.WARN,
        "app dev config folder="
            + LogRef.quoted(dev.folder.toString())
            + " reads the configuration files from this folder, not the library");
    dev.check();
    return Optional.of(dev);
  }

  /** The folder, absolute. */
  public Path folder() {
    return folder;
  }

  @Override
  public Optional<String> read(String path) throws PortFailure {
    String name = name(path);
    lastRead = name;
    Path file = folder.resolve(name);
    if (!Files.isRegularFile(file)) {
      return Optional.empty();
    }
    try {
      return Optional.of(Files.readString(file));
    } catch (IOException e) {
      throw new PortFailure(Kind.Malformed, "CONFIG_DEV_UNREADABLE", e);
    }
  }

  /** Checks the folder and each file, then reads them all as the app will. */
  void check() throws DevConfigProblem {
    if (!Files.isDirectory(folder)) {
      throw new DevConfigProblem(
          "The developer configuration folder " + folder + " does not exist or is not a folder.");
    }
    for (String path : FILES) {
      String name = name(path);
      Path file = folder.resolve(name);
      if (!Files.isRegularFile(file)) {
        throw new DevConfigProblem(
            name + " is missing from the developer configuration folder " + folder + ".");
      }
      if (!Files.isReadable(file)) {
        throw new DevConfigProblem(
            name + " in the developer configuration folder " + folder + " cannot be read.");
      }
    }
    try {
      new Configuration(this).load();
    } catch (PortFailure failure) {
      String problem =
          failure.code().equals("CONFIG_DEV_UNREADABLE")
              ? " cannot be read."
              : " is not valid (" + failure.code() + ").";
      throw new DevConfigProblem(
          lastRead + " in the developer configuration folder " + folder + problem);
    }
  }

  /** The file's path inside the folder: the library path without its {@code config/}. */
  private static String name(String path) {
    Objects.requireNonNull(path, "path");
    if (!path.startsWith(LIBRARY_FOLDER) || path.contains("..")) {
      throw new IllegalArgumentException("not a configuration file: " + path);
    }
    return path.substring(LIBRARY_FOLDER.length());
  }
}
