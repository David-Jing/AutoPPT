package autoppt.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.model.LibraryFile;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import java.time.LocalDate;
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

  // The name of each PPT made. Added 2026-12-26, u4-service-builder code-generation, Step 20
  // feedback 26-27.

  @Test
  void pptNameIsReadAsWritten() throws PortFailure {
    FakeLibrarySync library =
        library().withFile(file(Configuration.APP, APP + "pptName: \"Sunday Worship {date}\"\n"));

    AppConfig app = new Configuration(library).load().app();

    assertThat(app.pptName()).contains("Sunday Worship {date}");
  }

  @Test
  void aMissingOrBlankPptNameStillLoadsAndIsReadAsMissing() throws PortFailure {
    assertThat(new Configuration(library()).load().app().pptName()).isEmpty();

    FakeLibrarySync blank = library().withFile(file(Configuration.APP, APP + "pptName: \"  \"\n"));

    assertThat(new Configuration(blank).load().app().pptName()).isEmpty();
  }

  @Test
  void everyDateInThePptNameIsTheServiceDateAsYearMonthDay() {
    LocalDate date = LocalDate.of(2026, 12, 27);

    assertThat(AppConfig.pptName("Sunday Worship {date}", date))
        .isEqualTo("Sunday Worship 2026-12-27");
    assertThat(AppConfig.pptName("Sunday Worship", date)).isEqualTo("Sunday Worship");
    assertThat(AppConfig.pptName("{date} Worship {date}", date))
        .isEqualTo("2026-12-27 Worship 2026-12-27");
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

    assertThat(config.layout().verseGap()).contains(2.0);
    assertThat(config.layout().safetyMargin()).contains(3.0);
    assertThat(config.layout().emptyRoleText()).contains("N/A");
    assertThat(config.fonts().measurementFont("Century Gothic")).contains("TeX Gyre Adventor");
  }

  // No layout or font value has a fallback any more (BR8.1, plan Step 3): an absent value is
  // read as missing, and the settings check reports it at Make slides.

  @Test
  void aLayoutFileWithNoValuesStillLoadsWithEveryValueMissing() throws PortFailure {
    FakeLibrarySync library = library().withFile(file(Configuration.LAYOUT, "schemaVersion: 1\n"));

    LayoutSettings layout = new Configuration(library).load().layout();

    assertThat(layout)
        .isEqualTo(
            new LayoutSettings(
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty()));
  }

  @Test
  void everyLayoutValueIsReadAsGiven() throws PortFailure {
    String all =
        LAYOUT
            + "blockGap: 5\nparagraphGap: 6\nsideInset: 7.2\nreferenceRightIndent: 36\n"
            + "verseTextStart: 0\nverseNumberScale: 0.65\nhymnSplitFrom: 0.4\nhymnSplitTo: 0.8\n"
            // Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback
            // 32-33.
            + "verseNumberGap: 2\nwideVerseNumberGap: 1\n";

    LayoutSettings layout =
        new Configuration(library().withFile(file(Configuration.LAYOUT, all))).load().layout();

    assertThat(layout)
        .isEqualTo(
            new LayoutSettings(
                Optional.of(2.0),
                Optional.of(5.0),
                Optional.of(6.0),
                Optional.of(3.0),
                Optional.of(7.2),
                Optional.of(36.0),
                Optional.of(0.0),
                Optional.of(0.65),
                Optional.of(2.0),
                Optional.of(1.0),
                Optional.of(0.4),
                Optional.of(0.8),
                Optional.of("N/A")));
  }

  @Test
  void aLayoutValueThatIsNotANumberOrBelowItsMinimumIsMalformed() {
    for (String bad :
        List.of(
            "verseGap: wide\n",
            "blockGap: -1\n",
            "paragraphGap: -0.5\n",
            "sideInset: [1]\n",
            "referenceRightIndent: -1\n",
            "verseTextStart: -2\n",
            "verseNumberScale: 0\n",
            "verseNumberScale: -0.5\n",
            "verseNumberScale: 1.2\n",
            "verseNumberScale: small\n",
            "verseNumberGap: -1\n",
            "wideVerseNumberGap: two\n",
            "hymnSplitFrom: -0.1\n",
            "hymnSplitTo: 1.2\n",
            "hymnSplitFrom: 0.9\nhymnSplitTo: 0.5\n")) {
      FakeLibrarySync library =
          library().withFile(file(Configuration.LAYOUT, LAYOUT.replace("verseGap: 2\n", "") + bad));

      assertThatThrownBy(() -> new Configuration(library).load())
          .as(bad)
          .isInstanceOfSatisfying(
              PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.Malformed));
    }
  }

  @Test
  void sourceIndentIsNotReadWhetherPresentAbsentOrNotANumber() throws PortFailure {
    for (String layout :
        List.of(
            LAYOUT.replace("sourceIndent: 4\n", ""),
            LAYOUT.replace("sourceIndent: 4", "sourceIndent: wide"))) {
      FakeLibrarySync library = library().withFile(file(Configuration.LAYOUT, layout));

      assertThat(new Configuration(library).load().layout().verseGap()).as(layout).contains(2.0);
    }
  }

  @Test
  void titleMaxLengthIsReadWhenGivenAndMissingOtherwise() throws PortFailure {
    String types = TYPES.replace("    defaultTitle: null\n", "    titleMaxLength: 40\n");
    ConfigurationSnapshot config =
        new Configuration(library().withFile(file(Configuration.SLIDE_TYPES, types))).load();

    assertThat(config.slideType("bible-passage").orElseThrow().titleMaxLength()).hasValue(40);
    assertThat(config.slideType("lords-prayer").orElseThrow().titleMaxLength()).isEmpty();
  }

  @Test
  void titleSmallScaleIsReadWhenGivenAndMissingOtherwise() throws PortFailure {
    for (String given : List.of("0.8", "1", "0.05")) {
      String types =
          TYPES.replace("    defaultTitle: null\n", "    titleSmallScale: " + given + "\n");
      ConfigurationSnapshot config =
          new Configuration(library().withFile(file(Configuration.SLIDE_TYPES, types))).load();

      assertThat(config.slideType("bible-passage").orElseThrow().titleSmallScale())
          .as(given)
          .hasValue(Double.parseDouble(given));
    }
    ConfigurationSnapshot plain = new Configuration(library()).load();
    assertThat(plain.slideType("bible-passage").orElseThrow().titleSmallScale()).isEmpty();
  }

  @Test
  void aTitleSmallScaleNotAboveZeroOrAboveOneOrNotANumberIsMalformed() {
    for (String bad : List.of("0", "-0.2", "1.01", "2", "small")) {
      String types =
          TYPES.replace("    defaultTitle: null\n", "    titleSmallScale: " + bad + "\n");
      FakeLibrarySync library = library().withFile(file(Configuration.SLIDE_TYPES, types));

      assertThatThrownBy(() -> new Configuration(library).load())
          .as(bad)
          .isInstanceOfSatisfying(
              PortFailure.class,
              f -> {
                assertThat(f.kind()).isEqualTo(Kind.Malformed);
                assertThat(f.code()).isEqualTo("CONFIG_BAD_SLIDE_TYPE");
              });
    }
  }

  // A slide type's name and numberedItems (Changed 2026-12-25, u4-service-builder
  // code-generation, Step 1; Q9 A, Q10 A): both optional when read, so an older file still loads.

  @Test
  void aNameIsReadWhenGivenAndMissingWhenAbsentOrBlank() throws PortFailure {
    String types =
        TYPES
            .replace("    defaultTitle: null\n", "    name: \"Bible Passage\"\n")
            .replace("    editor: null\n", "    editor: null\n    name: \"  \"\n");
    ConfigurationSnapshot config =
        new Configuration(library().withFile(file(Configuration.SLIDE_TYPES, types))).load();

    assertThat(config.slideType("bible-passage").orElseThrow().name()).contains("Bible Passage");
    assertThat(config.slideType("lords-prayer").orElseThrow().name()).isEmpty();
    assertThat(new Configuration(library()).load().slideType("bible-passage").orElseThrow().name())
        .isEmpty();
  }

  @Test
  void numberedItemsIsReadWhenGivenAndMissingOtherwise() throws PortFailure {
    for (boolean given : List.of(true, false)) {
      String types =
          TYPES.replace("    defaultTitle: null\n", "    numberedItems: " + given + "\n");
      ConfigurationSnapshot config =
          new Configuration(library().withFile(file(Configuration.SLIDE_TYPES, types))).load();

      assertThat(config.slideType("bible-passage").orElseThrow().numberedItems())
          .as("%s", given)
          .contains(given);
      assertThat(config.slideType("lords-prayer").orElseThrow().numberedItems()).isEmpty();
    }
  }

  @Test
  void aNumberedItemsThatIsNotTrueOrFalseIsMalformed() {
    for (String bad : List.of("yes please", "1", "[true]")) {
      String types = TYPES.replace("    defaultTitle: null\n", "    numberedItems: " + bad + "\n");
      FakeLibrarySync library = library().withFile(file(Configuration.SLIDE_TYPES, types));

      assertThatThrownBy(() -> new Configuration(library).load())
          .as(bad)
          .isInstanceOfSatisfying(
              PortFailure.class, f -> assertThat(f.code()).isEqualTo("CONFIG_BAD_SLIDE_TYPE"));
    }
  }

  @Test
  void aTitleMaxLengthBelowOneOrNotAWholeNumberIsMalformed() {
    for (String bad : List.of("0", "-3", "12.5", "long")) {
      String types = TYPES.replace("    defaultTitle: null\n", "    titleMaxLength: " + bad + "\n");
      FakeLibrarySync library = library().withFile(file(Configuration.SLIDE_TYPES, types));

      assertThatThrownBy(() -> new Configuration(library).load())
          .as(bad)
          .isInstanceOfSatisfying(
              PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.Malformed));
    }
  }

  // Font metrics (added 2026-12-05): how a template font renders against its measurement font.

  private static FakeLibrarySync withFonts(String fonts) {
    return library().withFile(file(Configuration.FONTS, fonts));
  }

  @Test
  void fontMetricsAreReadAndAnAbsentValueIsMissing() throws PortFailure {
    String fonts =
        FONTS
            + "  \"Century Gothic Bold\": \"TeX Gyre Adventor Bold\"\n"
            + "metrics:\n  \"Century Gothic\":\n    lineHeight: 1.23\n    widthScale: 1.05\n"
            + "  \"Century Gothic Bold\":\n    widthScale: 0.98\n";

    FontMap map = new Configuration(withFonts(fonts)).load().fonts();

    assertThat(map.metrics("Century Gothic"))
        .isEqualTo(new FontMetrics(Optional.of(1.23), Optional.of(1.05)));
    assertThat(map.metrics("Century Gothic Bold"))
        .isEqualTo(new FontMetrics(Optional.empty(), Optional.of(0.98)));
    assertThat(map.metrics("Arial")).isEqualTo(FontMetrics.MISSING);
    assertThat(new Configuration(library()).load().fonts().metrics("Century Gothic"))
        .isEqualTo(FontMetrics.MISSING);
    assertThat(FontMetrics.MISSING.lineHeight()).isEmpty();
    assertThat(FontMetrics.MISSING.widthScale()).isEmpty();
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

    assertThat(config.layout().verseGap()).contains(9.0);
  }

  @Test
  void sideInsetIsReadWhenGivenAndMissingOtherwise() throws PortFailure {
    FakeLibrarySync library =
        library().withFile(file(Configuration.LAYOUT, LAYOUT + "sideInset: 5.5\n"));

    assertThat(new Configuration(library).load().layout().sideInset()).contains(5.5);
    assertThat(new Configuration(library()).load().layout().sideInset()).isEmpty();
  }

  @Test
  void referenceRightIndentIsReadWhenGivenAndMissingOtherwise() throws PortFailure {
    FakeLibrarySync library =
        library().withFile(file(Configuration.LAYOUT, LAYOUT + "referenceRightIndent: 24\n"));

    assertThat(new Configuration(library).load().layout().referenceRightIndent()).contains(24.0);
    assertThat(new Configuration(library()).load().layout().referenceRightIndent()).isEmpty();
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

    assertThat(new Configuration(library).load().layout().verseGap()).contains(2.0);
  }
}
