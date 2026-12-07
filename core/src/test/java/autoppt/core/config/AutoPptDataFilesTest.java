package autoppt.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.model.LibraryFile;
import autoppt.core.ports.PortFailure;
import autoppt.core.testing.U2;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * The initial AutoPPTData configuration files parse (plan Step 11). The files under {@code
 * src/test/resources/autopptdata/} are byte-identical copies of the files in the AutoPPTData
 * repository's {@code config/} folder.
 */
@U2
class AutoPptDataFilesTest {

  private static final String ROOT = "/autopptdata/";
  private static final String TEMPLATE_ID = "1Njchznjkd2toS1DqIvAStjP0w4gyMNq9S8j1q8v9U_E";

  /**
   * Contract C10: {@code autoppt:<kind>} or {@code autoppt:<kind> <name>}, one space before the
   * name. A name may itself hold single spaces, as the approved static names do ({@code
   * lords-prayer 1}); no double, leading or trailing space and no capitals.
   */
  private static final Pattern TAG =
      Pattern.compile("autoppt:[a-z]+(-[a-z]+)*( [a-z0-9]+(-[a-z0-9]+)*)*");

  private static final String HYMN_POOL = "autoppt:hymn-background";

  private static String resource(String path) {
    try (InputStream in =
        Objects.requireNonNull(
            AutoPptDataFilesTest.class.getResourceAsStream(ROOT + path), "missing " + path)) {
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
            Configuration.SLIDE_TYPES,
            Configuration.NORMAL_PRESET,
            Configuration.LAYOUT,
            Configuration.FONTS)) {
      library.withFile(new LibraryFile(path, "sha-" + path, 1, resource(path)));
    }
    return new Configuration(library).load();
  }

  @Test
  void theSixFilesParseWithTheSpecifiedValues() throws PortFailure {
    ConfigurationSnapshot config = load();

    assertThat(config.app().templates())
        .containsExactly(new TemplateRef(TEMPLATE_ID, "en", TEMPLATE_ID));
    assertThat(config.slideTypes())
        .extracting(SlideType::key)
        .containsExactly(
            "opening-passage",
            "bible-passage",
            "offering",
            "sunday-service-header",
            "worship-header",
            "sermon-header",
            "announcements",
            "supplications",
            "catechism",
            "spiritual-wisdom",
            "chinese-monthly-scripture",
            "title-only",
            "hymn",
            "next-week-schedule",
            "lords-prayer",
            "holy-communion",
            "apostles-creed",
            "doxology",
            "benediction");
    assertThat(config.slideType("bible-passage").orElseThrow().tags())
        .containsExactly("autoppt:title-text 2");
    assertThat(config.slideType("holy-communion").orElseThrow().tags())
        .containsExactly(
            "autoppt:static holy-communion 1",
            "autoppt:static holy-communion 2",
            "autoppt:static holy-communion 3");
    assertThat(config.slideType("holy-communion").orElseThrow().editor()).isEmpty();
    assertThat(config.slideType("spiritual-wisdom").orElseThrow().defaultTitle())
        .contains("SPIRITUAL WISDOM AND PROFOUND SAYINGS");
    assertThat(config.slideType("chinese-monthly-scripture").orElseThrow().defaultTitle())
        .contains("本月金句");

    assertThat(config.normalPreset().skippedKeys()).isEmpty();
    assertThat(config.normalPreset().rows()).hasSize(25);
    assertThat(config.normalPreset().rows().getFirst().type()).isEqualTo("opening-passage");
    assertThat(config.normalPreset().rows().get(11))
        .isEqualTo(new PresetRow("bible-passage", Optional.of("Call to Worship")));
    assertThat(config.normalPreset().rows().getLast().type()).isEqualTo("next-week-schedule");
    assertThat(config.normalPreset().rows())
        .extracting(PresetRow::type)
        .doesNotContain("holy-communion");

    assertThat(config.layout())
        .isEqualTo(new LayoutSettings(6, 12, LayoutSettings.DEFAULT_SIDE_INSET, 0, "N/A", 18));
    assertThat(resource(Configuration.LAYOUT)).contains("referenceRightIndent: 18");
    // Provisional font metrics (2026-12-05): Century Gothic's line is 1.23 times its size.
    for (String font : List.of("Century Gothic", "Century Gothic Bold")) {
      assertThat(config.fonts().metrics(font))
          .as(font)
          .isEqualTo(new FontMetrics(Optional.of(1.23), 1.0));
    }
    assertThat(config.fonts().fonts())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "Century Gothic", TextMeasurer.BUNDLED_FAMILY,
                "Century Gothic Bold", TextMeasurer.BUNDLED_BOLD_FAMILY));
    assertThat(config.fonts().fonts().values()).allMatch(TextMeasurer.bundled()::supports);
  }

  @Test
  void tagsFollowTheTemplateContractAndEveryPresetRowNamesAKnownType() throws PortFailure {
    ConfigurationSnapshot config = load();

    List<String> tags = config.slideTypes().stream().flatMap(t -> t.tags().stream()).toList();
    assertThat(tags).allMatch(tag -> TAG.matcher(tag).matches(), "follows contract C10");
    Map<String, Set<String>> typesByTag = new HashMap<>();
    for (SlideType type : config.slideTypes()) {
      assertThat(type.tags()).doesNotHaveDuplicates();
      for (String tag : type.tags()) {
        typesByTag.computeIfAbsent(tag, t -> new HashSet<>()).add(type.key());
      }
    }
    // A static slide belongs to one type only; layout tags may be shared (contract C7).
    config.slideTypes().stream()
        .filter(t -> t.layoutKind().equals("static"))
        .flatMap(t -> t.tags().stream())
        .forEach(tag -> assertThat(typesByTag.get(tag)).hasSize(1));
    assertThat(typesByTag.get(HYMN_POOL)).containsExactly("hymn");

    Set<String> keys = config.slideTypes().stream().map(SlideType::key).collect(Collectors.toSet());
    assertThat(config.normalPreset().rows()).extracting(PresetRow::type).allMatch(keys::contains);

    assertThat(resource("config/README.md"))
        .contains("`hymns/`", "`config/`", "5-minute time limit", "no size limit")
        .doesNotContain("50 MB")
        .contains("app.yaml", "slide-types.yaml", "presets/normal.yaml", "layout.yaml")
        .contains("fonts.yaml");
  }
}
