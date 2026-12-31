package autoppt.app;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.Version;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * The app's one version number, taken from the build (NFR17.1, NFR17.3). Added 2026-12-31,
 * u7-packaging code-generation, Step 7.
 */
class AppInfoTest {

  @Test
  void theVersionIsTheBuildsVersion() {
    String build = System.getProperty("autoppt.test.buildVersion");

    assertThat(build).isNotBlank();
    assertThat(AppInfo.VERSION).isEqualTo(Version.parse(build));
  }

  @Test
  void theBuildFillsInTheVersionFile() throws IOException {
    try (InputStream in = AppInfo.class.getResourceAsStream("version.properties")) {
      assertThat(in).isNotNull();
      String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);

      assertThat(text).doesNotContain("${").contains("version=" + AppInfo.VERSION);
    }
  }
}
