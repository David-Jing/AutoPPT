package autoppt.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import autoppt.core.testing.ConfigFiles;
import autoppt.core.testing.U2;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.event.Level;

/**
 * The developer's configuration folder (added 2026-12-05, the developer's request): with {@code
 * autoppt.dev.configDir} set, the five configuration files are read from that folder on every start
 * instead of from the library cache.
 */
@U2
class DevConfigFolderTest {

  @TempDir Path dir;

  private final List<String> lines = new ArrayList<>();

  /** A folder holding the five files of {@link ConfigFiles}, laid out as the library's config/. */
  private Path folder() throws IOException {
    Path config = dir.resolve("config");
    Files.createDirectories(config.resolve("presets"));
    Files.writeString(config.resolve("app.yaml"), ConfigFiles.APP);
    Files.writeString(config.resolve("slide-types.yaml"), ConfigFiles.TYPES);
    Files.writeString(config.resolve("presets/normal.yaml"), ConfigFiles.NORMAL);
    Files.writeString(
        config.resolve("layout.yaml"), ConfigFiles.LAYOUT.replace("verseGap: 0", "verseGap: 9"));
    Files.writeString(config.resolve("fonts.yaml"), ConfigFiles.FONTS);
    return config;
  }

  private Optional<DevConfigFolder> open(String value) throws DevConfigProblem {
    return DevConfigFolder.open(value, (level, line) -> lines.add(level + " " + line));
  }

  @Test
  void noPropertyOrABlankOneMeansTheLibraryAndLogsNothing() throws DevConfigProblem {
    assertThat(open(null)).isEmpty();
    assertThat(open("  ")).isEmpty();
    assertThat(lines).isEmpty();
  }

  @Test
  void theFolderIsCheckedReadInsteadOfTheLibraryAndNamedInOneWarning() throws Exception {
    Path config = folder();

    DevConfigFolder dev = open(config.toString()).orElseThrow();

    assertThat(dev.folder()).isEqualTo(config.toAbsolutePath().normalize());
    assertThat(new Configuration(dev).load().layout().verseGap()).isEqualTo(9);
    assertThat(lines)
        .containsExactly(
            "WARN app dev config folder=\""
                + dev.folder().toString().replace("\\", "\\\\")
                + "\" reads the configuration files from this folder, not the library");
  }

  @Test
  void anEditIsReadOnTheNextLoad() throws Exception {
    Path config = folder();
    DevConfigFolder dev = open(config.toString()).orElseThrow();

    Files.writeString(
        config.resolve("layout.yaml"), ConfigFiles.LAYOUT.replace("verseGap: 0", "verseGap: 4"));

    assertThat(new Configuration(dev).load().layout().verseGap()).isEqualTo(4);
  }

  @Test
  void aRelativeFolderIsResolvedAgainstTheWorkingFolder() throws Exception {
    DevConfigFolder dev = DevConfigFolder.at("some/../config");

    assertThat(dev.folder()).isEqualTo(Path.of("config").toAbsolutePath());
  }

  @Test
  void aMissingFolderStopsStartUpWithAMessageNamingIt() {
    Path missing = dir.resolve("nowhere");

    assertThatThrownBy(() -> open(missing.toString()))
        .isInstanceOf(DevConfigProblem.class)
        .hasMessage(
            "The developer configuration folder "
                + missing.toAbsolutePath()
                + " does not exist or is not a folder.");
  }

  @Test
  void aMissingFileStopsStartUpWithAMessageNamingTheFile() throws Exception {
    Path config = folder();
    Files.delete(config.resolve("presets/normal.yaml"));

    assertThatThrownBy(() -> open(config.toString()))
        .isInstanceOf(DevConfigProblem.class)
        .hasMessage(
            "presets/normal.yaml is missing from the developer configuration folder "
                + config.toAbsolutePath()
                + ".");
  }

  @Test
  void aFileThatCannotBeReadStopsStartUpWithAMessageNamingTheFile() throws Exception {
    assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
    Path config = folder();
    Path fonts = config.resolve("fonts.yaml");
    Files.setPosixFilePermissions(fonts, PosixFilePermissions.fromString("---------"));
    assumeTrue(!Files.isReadable(fonts), "the test runs as a user who can read any file");
    try {
      assertThatThrownBy(() -> open(config.toString()))
          .isInstanceOf(DevConfigProblem.class)
          .hasMessage(
              "fonts.yaml in the developer configuration folder "
                  + config.toAbsolutePath()
                  + " cannot be read.");
    } finally {
      Files.setPosixFilePermissions(fonts, PosixFilePermissions.fromString("rw-------"));
    }
  }

  @Test
  void anInvalidFileStopsStartUpWithAMessageNamingTheFileAndTheCode() throws Exception {
    Path config = folder();
    Files.writeString(config.resolve("layout.yaml"), "schemaVersion: 1\nverseGap: -3\n");

    assertThatThrownBy(() -> open(config.toString()))
        .isInstanceOf(DevConfigProblem.class)
        .hasMessage(
            "layout.yaml in the developer configuration folder "
                + config.toAbsolutePath()
                + " is not valid (CONFIG_FIELD_MISSING).");
  }

  @Test
  void aFolderNameWithALineBreakIsLoggedOnOneLine() throws Exception {
    // Windows does not allow a line break in a file name.
    assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
    Path config = folder();
    Path odd = Files.createDirectories(dir.resolve("a\nb"));
    for (String name : List.of("app.yaml", "slide-types.yaml", "layout.yaml", "fonts.yaml")) {
      Files.copy(config.resolve(name), odd.resolve(name));
    }
    Files.createDirectories(odd.resolve("presets"));
    Files.copy(config.resolve("presets/normal.yaml"), odd.resolve("presets/normal.yaml"));

    open(odd.toString());

    assertThat(lines).hasSize(1);
    assertThat(lines.getFirst()).doesNotContain("\n").startsWith(Level.WARN + " ");
  }
}
