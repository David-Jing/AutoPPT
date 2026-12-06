package autoppt.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.model.LibraryFile;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

@U2
class ConfigurationTest {

  static final String APP =
      "schemaVersion: 1\ntemplates:\n  - id: \"t1\"\n    language: en\n    presentationId: \"p1\"\n";
  static final String TYPES =
      """
      schemaVersion: 1
      types:
        - key: bible-passage
          tag: "autoppt:title-text 2"
          layoutKind: passage
          editor: passage
          defaultTitle: null
        - key: lords-prayer
          tags: ["autoppt:static lords-prayer 1", "autoppt:static lords-prayer 2"]
          layoutKind: static
          editor: null
      """;
  static final String NORMAL =
      """
      schemaVersion: 1
      rows:
        - type: bible-passage
          title: Call to Worship
        - type: no-such-type
        - type: lords-prayer
      """;
  static final String LAYOUT =
      "schemaVersion: 1\nverseGap: 2\nsafetyMargin: 3\nemptyRoleText: \"N/A\"\nsourceIndent: 4\n";
  static final String FONTS =
      "schemaVersion: 1\nfonts:\n  \"Century Gothic\": \"TeX Gyre Adventor\"\n";

  private static LibraryFile file(String path, String content) {
    return new LibraryFile(path, "sha-" + path, 1, content);
  }

  private static FakeLibrarySync library() {
    return new FakeLibrarySync()
        .withFile(file(Configuration.APP, APP))
        .withFile(file(Configuration.SLIDE_TYPES, TYPES))
        .withFile(file(Configuration.NORMAL_PRESET, NORMAL))
        .withFile(file(Configuration.LAYOUT, LAYOUT))
        .withFile(file(Configuration.FONTS, FONTS));
  }

  @Test
  void appTemplatesAreRead() throws PortFailure {
    ConfigurationSnapshot config = new Configuration(library()).load();

    assertThat(config.app().templates()).hasSize(1);
    assertThat(config.app().templates().getFirst().presentationId()).isEqualTo("p1");
    assertThat(config.app().templates().getFirst().language()).isEqualTo("en");
  }

  @Test
  void slideTypeHasATagOrAnOrderedTagList() throws PortFailure {
    ConfigurationSnapshot config = new Configuration(library()).load();

    assertThat(config.slideType("bible-passage").orElseThrow().tags())
        .containsExactly("autoppt:title-text 2");
    assertThat(config.slideType("lords-prayer").orElseThrow().tags())
        .containsExactly("autoppt:static lords-prayer 1", "autoppt:static lords-prayer 2");
    assertThat(config.slideType("lords-prayer").orElseThrow().editor()).isEmpty();
  }

  @Test
  void presetRowWithAnUnknownKeyIsSkippedAndReported() throws PortFailure {
    ConfigurationSnapshot config = new Configuration(library()).load();

    assertThat(config.normalPreset().rows())
        .extracting(PresetRow::type)
        .containsExactly("bible-passage", "lords-prayer");
    assertThat(config.normalPreset().rows().getFirst().title()).contains("Call to Worship");
    assertThat(config.normalPreset().skippedKeys()).containsExactly("no-such-type");
  }

  @Test
  void layoutAndFontsAreRead() throws PortFailure {
    ConfigurationSnapshot config = new Configuration(library()).load();

    assertThat(config.layout())
        .isEqualTo(new LayoutSettings(2, 3, LayoutSettings.DEFAULT_SIDE_INSET, 4, "N/A"));
    assertThat(config.fonts().measurementFont("Century Gothic")).contains("TeX Gyre Adventor");
  }

  // Font metrics (added 2026-12-05): how a template font renders against its measurement font.

  private static FakeLibrarySync withFonts(String fonts) {
    return library().withFile(file(Configuration.FONTS, fonts));
  }

  @Test
  void fontMetricsAreReadAndAFontWithoutThemKeepsTheMeasurementFontsOwn() throws PortFailure {
    String fonts =
        FONTS
            + "  \"Century Gothic Bold\": \"TeX Gyre Adventor Bold\"\n"
            + "metrics:\n  \"Century Gothic\":\n    lineHeight: 1.23\n    widthScale: 1.05\n"
            + "  \"Century Gothic Bold\":\n    widthScale: 0.98\n";

    FontMap map = new Configuration(withFonts(fonts)).load().fonts();

    assertThat(map.metrics("Century Gothic")).isEqualTo(new FontMetrics(Optional.of(1.23), 1.05));
    assertThat(map.metrics("Century Gothic Bold"))
        .isEqualTo(new FontMetrics(Optional.empty(), 0.98));
    assertThat(map.metrics("Arial")).isEqualTo(FontMetrics.MEASURED);
    assertThat(new Configuration(library()).load().fonts().metrics("Century Gothic"))
        .isEqualTo(FontMetrics.MEASURED);
  }

  @Test
  void aFontMetricThatIsNotAPositiveNumberOrNamesAnUnmappedFontIsMalformed() {
    for (String metrics :
        List.of(
            "metrics:\n  \"Century Gothic\":\n    lineHeight: 0\n",
            "metrics:\n  \"Century Gothic\":\n    lineHeight: -1.2\n",
            "metrics:\n  \"Century Gothic\":\n    widthScale: \"wide\"\n",
            "metrics:\n  \"Century Gothic\":\n    widthScale: 6\n",
            "metrics:\n  \"Century Gothic\": 1.23\n",
            "metrics:\n  \"Comic Sans MS\":\n    lineHeight: 1.1\n",
            "metrics: [1, 2]\n")) {
      assertThatThrownBy(() -> new Configuration(withFonts(FONTS + metrics)).load())
          .as(metrics)
          .isInstanceOfSatisfying(
              PortFailure.class, f -> assertThat(f.code()).isEqualTo("CONFIG_BAD_FONTS"));
    }
  }

  @Test
  void theConfigurationCanBeReadFromAnySourceOfFiles() throws PortFailure {
    java.util.Map<String, String> files =
        java.util.Map.of(
            Configuration.APP, APP,
            Configuration.SLIDE_TYPES, TYPES,
            Configuration.NORMAL_PRESET, NORMAL,
            Configuration.LAYOUT, LAYOUT.replace("verseGap: 2", "verseGap: 9"),
            Configuration.FONTS, FONTS);

    ConfigurationSnapshot config =
        new Configuration(path -> Optional.ofNullable(files.get(path))).load();

    assertThat(config.layout().verseGap()).isEqualTo(9);
  }

  @Test
  void sideInsetIsReadWhenGivenAndDefaultsToATenthOfAnInch() throws PortFailure {
    FakeLibrarySync library =
        library().withFile(file(Configuration.LAYOUT, LAYOUT + "sideInset: 5.5\n"));

    assertThat(new Configuration(library).load().layout().sideInset()).isEqualTo(5.5);
    assertThat(LayoutSettings.DEFAULT_SIDE_INSET).isEqualTo(7.2);
  }

  @Test
  void referenceRightIndentIsReadWhenGivenAndDefaultsToEighteen() throws PortFailure {
    FakeLibrarySync library =
        library().withFile(file(Configuration.LAYOUT, LAYOUT + "referenceRightIndent: 24\n"));

    assertThat(new Configuration(library).load().layout().referenceRightIndent()).isEqualTo(24);
    assertThat(new Configuration(library()).load().layout().referenceRightIndent()).isEqualTo(18);
  }

  @Test
  void negativeSideInsetIsMalformed() {
    FakeLibrarySync library =
        library().withFile(file(Configuration.LAYOUT, LAYOUT + "sideInset: -1\n"));

    assertThatThrownBy(() -> new Configuration(library).load())
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.Malformed));
  }

  @Test
  void tooNewSlideTypesNeedAnAppUpdate() {
    FakeLibrarySync library =
        library()
            .withFile(
                file(
                    Configuration.SLIDE_TYPES,
                    TYPES.replace("schemaVersion: 1", "schemaVersion: 2")));

    assertThatThrownBy(() -> new Configuration(library).load())
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.NeedsAppUpdate));
  }

  @Test
  void missingAppFileIsMalformed() {
    FakeLibrarySync library =
        new FakeLibrarySync().withFile(file(Configuration.SLIDE_TYPES, TYPES));

    assertThatThrownBy(() -> new Configuration(library).load())
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.Malformed));
  }

  @Test
  void slideTypeWithNeitherTagNorTagsIsMalformed() {
    String broken = "schemaVersion: 1\ntypes:\n  - key: x\n    layoutKind: passage\n";
    FakeLibrarySync library = library().withFile(file(Configuration.SLIDE_TYPES, broken));

    assertThatThrownBy(() -> new Configuration(library).load())
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.Malformed));
  }

  @Test
  void unknownFieldsAreIgnored() throws PortFailure {
    FakeLibrarySync library =
        library().withFile(file(Configuration.LAYOUT, LAYOUT + "futureField: 9\n"));

    assertThat(new Configuration(library).load().layout().verseGap()).isEqualTo(2);
  }
}
