package autoppt.app;

import autoppt.core.model.Version;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * The app's own version, shown on the start-up screen and in Settings, written in the support
 * details and sent to the update check. It is read from {@code autoppt/app/version.properties},
 * which the build fills in from the one version in {@code gradle.properties}; the release tag is
 * {@code v} and this (NFR17.1; Changed 2026-12-31, u7-packaging code-generation, Step 7: was typed
 * here).
 */
public final class AppInfo {

  /** The version the app was built with. */
  public static final Version VERSION = read();

  private AppInfo() {}

  private static Version read() {
    try (InputStream in = AppInfo.class.getResourceAsStream("version.properties")) {
      if (in == null) {
        throw new IllegalStateException("version.properties is missing from the app");
      }
      Properties properties = new Properties();
      properties.load(in);
      return Version.parse(properties.getProperty("version", ""));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
