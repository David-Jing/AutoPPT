package autoppt.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.config.SettingsCheck.Missing;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.model.LibraryFile;
import autoppt.core.ports.PortFailure;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;

/**
 * An older shared configuration still loads (NFR12.2; security-design S4). The slide-types.yaml
 * under {@code src/test/resources/autopptdata-pre-u4/} is a fixed copy from before U4, never
 * updated: it has no {@code name} and no {@code numberedItems}. The other files are today's test
 * copies. A missing value never fails the load; the settings check reports it at Make slides
 * (FR13.3a). Added 2026-12-25, u4-service-builder code-generation, Step 1.
 */
class PreU4ConfigurationTest {

  private static String resource(String path) {
    try (InputStream in =
        Objects.requireNonNull(
            PreU4ConfigurationTest.class.getResourceAsStream(path), "missing " + path)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static ConfigurationSnapshot load() throws PortFailure {
    FakeLibrarySync library = new FakeLibrarySync();
    for (String path :
        List.of(
            Configuration.APP,
            Configuration.NORMAL_PRESET,
            Configuration.LAYOUT,
            Configuration.FONTS)) {
      library.withFile(new LibraryFile(path, "sha-" + path, 1, resource("/autopptdata/" + path)));
    }
    library.withFile(
        new LibraryFile(
            Configuration.SLIDE_TYPES,
            "sha-pre-u4",
            1,
            resource("/autopptdata-pre-u4/" + Configuration.SLIDE_TYPES)));
    return new Configuration(library).load();
  }

  @Test
  void thePreU4SlideTypesLoadWithNoNamesAndNoNumberedItems() throws PortFailure {
    ConfigurationSnapshot config = load();

    assertThat(config.slideTypes()).hasSize(20);
    assertThat(config.slideType("reference-titled-passage")).isPresent();
    assertThat(config.slideTypes()).allMatch(type -> type.name().isEmpty(), "has no name");
    assertThat(config.slideTypes())
        .allMatch(type -> type.numberedItems().isEmpty(), "has no numberedItems");
    assertThat(config.slideType("catechism").orElseThrow().editor()).contains("text-blocks");
    assertThat(config.slideType("sermon-header").orElseThrow().editor()).contains("header");
  }

  @Test
  void theSettingsCheckReportsEveryMissingNameAndTheMissingNumberedItems() throws PortFailure {
    ConfigurationSnapshot config = load();

    List<Missing> expected = new ArrayList<>();
    for (SlideType type : config.slideTypes()) {
      expected.add(new Missing(Configuration.SLIDE_TYPES, type.key(), "name"));
      // Before U4 sermon-header's editor and layout kind are header, so it is an ordinary header
      // here, whose measured title needs titleSmallScale (Changed 2026-12-25, u4-service-builder
      // code-generation, Step 20 feedback 3: the sermon-header editor is gone).
      if (type.key().equals("sermon-header")) {
        expected.add(new Missing(Configuration.SLIDE_TYPES, type.key(), "titleSmallScale"));
      }
      if (type.editor().filter("text-blocks"::equals).isPresent()) {
        expected.add(new Missing(Configuration.SLIDE_TYPES, type.key(), "numberedItems"));
      }
    }

    assertThat(SettingsCheck.missing(config, config.slideTypes()))
        .containsExactlyElementsOf(expected);
    assertThat(expected)
        .filteredOn(missing -> missing.key().equals("numberedItems"))
        .extracting(Missing::slideTypeKey)
        .containsExactly("announcements", "supplications", "catechism");
  }

  @Test
  void theFixedCopyIsKeptApartFromTheSharedTestCopy() {
    String preU4 = resource("/autopptdata-pre-u4/" + Configuration.SLIDE_TYPES);
    String shared = resource("/autopptdata/" + Configuration.SLIDE_TYPES);

    assertThat(preU4).contains("key: reference-titled-passage").doesNotContain("name:");
    assertThat(shared).doesNotContain("reference-titled-passage").contains("name:");
  }
}
