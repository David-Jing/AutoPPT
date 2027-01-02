package autoppt.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.config.SettingsCheck.Missing;
import autoppt.core.ports.PortFailure;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The settings check: for each slide type the service uses, every setting that type needs is
 * present, and every layout kind is known.
 */
class SettingsCheckTest {

  private static final String TYPES_FILE = Configuration.SLIDE_TYPES;
  private static final String LAYOUT_FILE = Configuration.LAYOUT;
  private static final String FONTS_FILE = Configuration.FONTS;

  private static final String APP =
      "schemaVersion: 1\ntemplates:\n  - id: \"t1\"\n    language: en\n"
          + "pptName: \"Sunday Worship {date}\"\n";
  private static final String NORMAL = "schemaVersion: 1\nrows: []\n";

  /**
   * One type of each layout kind; every titleMaxLength and name line is different so one can be
   * removed. The Catechism is laid out as text blocks but has its own editor, so it needs no
   * numberedItems. The sermon type has a passageTag, and the reference-titled passage is Call to
   * Worship. Every type but the static and schedule ones has hasTitle, false for the Opening
   * Passage alone.
   */
  private static final String TYPES =
      """
      schemaVersion: 1
      types:
        - key: opening-passage
          name: "Opening Passage"
          tag: "autoppt:opening-passage"
          layoutKind: passage
          hasTitle: false
        - key: bible-passage
          name: "Bible Passage"
          tag: "autoppt:title-text 2"
          layoutKind: passage
          hasTitle: true
          titleMaxLength: 31
          titleSmallScale: 0.81
        - key: call-to-worship
          name: "Call to Worship"
          tag: "autoppt:title-text 4"
          layoutKind: reference-passage
          hasTitle: true
          titleMaxLength: 32
          titleSmallScale: 0.82
        - key: worship-header
          name: "Worship Header"
          tag: "autoppt:title-text 1"
          layoutKind: header
          hasTitle: true
          titleMaxLength: 33
          titleSmallScale: 0.83
        - key: sermon
          name: "Sermon"
          tag: "autoppt:title-text 13"
          passageTag: "autoppt:title-text 4"
          layoutKind: sermon
          hasTitle: true
          editor: sermon
          titleMaxLength: 120
          titleSmallScale: 0.79
        - key: announcements
          name: "Announcements"
          tag: "autoppt:title-text 3"
          layoutKind: text-blocks
          hasTitle: true
          editor: text-blocks
          titleMaxLength: 34
          titleSmallScale: 0.84
          numberedItems: false
        - key: catechism
          name: "Catechism"
          tag: "autoppt:title-text 4"
          layoutKind: text-blocks
          hasTitle: true
          editor: catechism
          titleMaxLength: 38
          titleSmallScale: 0.88
        - key: spiritual-wisdom
          name: "Spiritual Wisdom"
          tag: "autoppt:title-text 5"
          layoutKind: quote
          hasTitle: true
          titleMaxLength: 35
          titleSmallScale: 0.85
        - key: chinese-monthly-scripture
          name: "Chinese Monthly Scripture"
          tag: "autoppt:title-text 2"
          layoutKind: title-only
          hasTitle: true
          titleMaxLength: 36
          titleSmallScale: 0.86
        - key: hymn
          name: "Hymn"
          tag: "autoppt:hymn-background"
          layoutKind: hymn
          hasTitle: true
          titleMaxLength: 37
          titleSmallScale: 0.87
        - key: next-week-schedule
          name: "Next Week's Schedule"
          tag: "autoppt:schedule"
          layoutKind: schedule
        - key: lords-prayer
          name: "Lord's Prayer"
          tag: "autoppt:static lords-prayer 1"
          layoutKind: static
      """;

  private static final String LAYOUT =
      """
      schemaVersion: 1
      verseGap: 12
      blockGap: 13
      paragraphGap: 14
      safetyMargin: 0
      sideInset: 7.2
      referenceRightIndent: 36
      verseTextStart: 0.5
      verseNumberScale: 0.65
      verseNumberGap: 2
      wideVerseNumberGap: 1
      hymnSplitFrom: 0.4
      hymnSplitTo: 0.8
      titleSplit: 0.7
      emptyRoleText: "N/A"
      """;

  private static final String FONTS =
      """
      schemaVersion: 1
      fonts:
        "Century Gothic": "TeX Gyre Adventor"
        "Century Gothic Bold": "TeX Gyre Adventor Bold"
      metrics:
        "Century Gothic":
          lineHeight: 1.23
          widthScale: 1.0
        "Century Gothic Bold":
          lineHeight: 1.24
          widthScale: 1.01
      """;

  private static Map<String, String> files() {
    Map<String, String> files = new HashMap<>();
    files.put(Configuration.APP, APP);
    files.put(TYPES_FILE, TYPES);
    files.put(Configuration.NORMAL_PRESET, NORMAL);
    files.put(LAYOUT_FILE, LAYOUT);
    files.put(FONTS_FILE, FONTS);
    return files;
  }

  private static ConfigurationSnapshot load(Map<String, String> files) throws PortFailure {
    return new Configuration(path -> Optional.ofNullable(files.get(path))).load();
  }

  /** The full configuration, where every setting is present. */
  private static ConfigurationSnapshot config() throws PortFailure {
    return load(files());
  }

  /** The full configuration with one line taken out of one file. */
  private static ConfigurationSnapshot configWithout(String file, String line) throws PortFailure {
    Map<String, String> files = files();
    String before = files.get(file);
    String after =
        before
            .lines()
            .filter(each -> !each.strip().equals(line))
            .collect(Collectors.joining("\n", "", "\n"));
    assertThat(after).as("the line '%s' is in %s", line, file).isNotEqualTo(before);
    files.put(file, after);
    return load(files);
  }

  /** The slide types of the service's rows, by key, in row order. */
  private static List<SlideType> service(ConfigurationSnapshot config, String... keys) {
    return Stream.of(keys).map(key -> config.slideType(key).orElseThrow()).toList();
  }

  private static Arguments required(String type, String file, String key, String line) {
    return Arguments.of(type, file, key, line);
  }

  /** The values every type whose body text is paged needs: height and width, for every font. */
  private static Stream<Arguments> paged(String type) {
    return Stream.of(
        required(type, LAYOUT_FILE, "safetyMargin", "safetyMargin: 0"),
        required(type, FONTS_FILE, "metrics.Century Gothic.lineHeight", "lineHeight: 1.23"),
        required(type, LAYOUT_FILE, "sideInset", "sideInset: 7.2"),
        required(type, FONTS_FILE, "metrics.Century Gothic Bold.widthScale", "widthScale: 1.01"));
  }

  /** The values a type whose only measured text is its title needs: width only, every font. */
  private static Stream<Arguments> titleMeasured(String type) {
    return Stream.of(
        required(type, LAYOUT_FILE, "sideInset", "sideInset: 7.2"),
        required(type, FONTS_FILE, "metrics.Century Gothic.widthScale", "widthScale: 1.0"),
        required(type, FONTS_FILE, "metrics.Century Gothic Bold.widthScale", "widthScale: 1.01"));
  }

  /**
   * The spaces after a verse number, which every type that lays out passages needs, both of them.
   */
  private static Stream<Arguments> verseNumberGaps(String type) {
    return Stream.of(
        required(type, LAYOUT_FILE, "verseNumberGap", "verseNumberGap: 2"),
        required(type, LAYOUT_FILE, "wideVerseNumberGap", "wideVerseNumberGap: 1"));
  }

  /** Each slide type and each setting it needs. */
  static Stream<Arguments> requiredSettings() {
    return Stream.of(
            verseNumberGaps("bible-passage"),
            verseNumberGaps("opening-passage"),
            verseNumberGaps("call-to-worship"),
            verseNumberGaps("sermon"),
            Stream.of(
                required("bible-passage", TYPES_FILE, "hasTitle", "hasTitle: true"),
                required("opening-passage", TYPES_FILE, "hasTitle", "hasTitle: false"),
                required("worship-header", TYPES_FILE, "hasTitle", "hasTitle: true"),
                required("bible-passage", TYPES_FILE, "titleMaxLength", "titleMaxLength: 31"),
                required("bible-passage", TYPES_FILE, "titleSmallScale", "titleSmallScale: 0.81"),
                required("bible-passage", LAYOUT_FILE, "titleSplit", "titleSplit: 0.7"),
                required("bible-passage", LAYOUT_FILE, "verseTextStart", "verseTextStart: 0.5"),
                required(
                    "bible-passage", LAYOUT_FILE, "verseNumberScale", "verseNumberScale: 0.65"),
                required(
                    "bible-passage",
                    LAYOUT_FILE,
                    "referenceRightIndent",
                    "referenceRightIndent: 36"),
                required("bible-passage", LAYOUT_FILE, "verseGap", "verseGap: 12")),
            paged("bible-passage"),
            Stream.of(
                required("opening-passage", LAYOUT_FILE, "verseTextStart", "verseTextStart: 0.5"),
                required(
                    "opening-passage", LAYOUT_FILE, "verseNumberScale", "verseNumberScale: 0.65"),
                required(
                    "opening-passage",
                    LAYOUT_FILE,
                    "referenceRightIndent",
                    "referenceRightIndent: 36"),
                required("opening-passage", LAYOUT_FILE, "verseGap", "verseGap: 12")),
            paged("opening-passage"),
            Stream.of(
                required("call-to-worship", TYPES_FILE, "titleMaxLength", "titleMaxLength: 32"),
                required("call-to-worship", TYPES_FILE, "titleSmallScale", "titleSmallScale: 0.82"),
                required("call-to-worship", LAYOUT_FILE, "titleSplit", "titleSplit: 0.7"),
                required("call-to-worship", LAYOUT_FILE, "verseTextStart", "verseTextStart: 0.5"),
                required(
                    "call-to-worship", LAYOUT_FILE, "verseNumberScale", "verseNumberScale: 0.65"),
                required("call-to-worship", LAYOUT_FILE, "verseGap", "verseGap: 12")),
            paged("call-to-worship"),
            // The sermon needs its passageTag and what its passage slides need.
            Stream.of(
                required(
                    "sermon", TYPES_FILE, "passageTag", "passageTag: \"autoppt:title-text 4\""),
                required("sermon", TYPES_FILE, "titleMaxLength", "titleMaxLength: 120"),
                required("sermon", TYPES_FILE, "titleSmallScale", "titleSmallScale: 0.79"),
                required("sermon", LAYOUT_FILE, "titleSplit", "titleSplit: 0.7"),
                required("sermon", LAYOUT_FILE, "verseTextStart", "verseTextStart: 0.5"),
                required("sermon", LAYOUT_FILE, "verseNumberScale", "verseNumberScale: 0.65"),
                required("sermon", LAYOUT_FILE, "verseGap", "verseGap: 12")),
            paged("sermon"),
            Stream.of(
                required("hymn", TYPES_FILE, "titleMaxLength", "titleMaxLength: 37"),
                required("hymn", TYPES_FILE, "titleSmallScale", "titleSmallScale: 0.87"),
                required("hymn", LAYOUT_FILE, "titleSplit", "titleSplit: 0.7"),
                required("hymn", LAYOUT_FILE, "blockGap", "blockGap: 13"),
                required("hymn", LAYOUT_FILE, "hymnSplitFrom", "hymnSplitFrom: 0.4"),
                required("hymn", LAYOUT_FILE, "hymnSplitTo", "hymnSplitTo: 0.8")),
            paged("hymn"),
            Stream.of(
                required("announcements", TYPES_FILE, "titleMaxLength", "titleMaxLength: 34"),
                required("announcements", TYPES_FILE, "titleSmallScale", "titleSmallScale: 0.84"),
                required("announcements", LAYOUT_FILE, "titleSplit", "titleSplit: 0.7"),
                required("announcements", TYPES_FILE, "numberedItems", "numberedItems: false"),
                required("announcements", LAYOUT_FILE, "paragraphGap", "paragraphGap: 14")),
            paged("announcements"),
            Stream.of(
                required("catechism", TYPES_FILE, "titleMaxLength", "titleMaxLength: 38"),
                required("catechism", TYPES_FILE, "titleSmallScale", "titleSmallScale: 0.88"),
                required("catechism", LAYOUT_FILE, "titleSplit", "titleSplit: 0.7"),
                required("catechism", LAYOUT_FILE, "paragraphGap", "paragraphGap: 14")),
            paged("catechism"),
            Stream.of(
                required("spiritual-wisdom", TYPES_FILE, "titleMaxLength", "titleMaxLength: 35"),
                required(
                    "spiritual-wisdom", TYPES_FILE, "titleSmallScale", "titleSmallScale: 0.85"),
                required("spiritual-wisdom", LAYOUT_FILE, "titleSplit", "titleSplit: 0.7"),
                required(
                    "spiritual-wisdom",
                    LAYOUT_FILE,
                    "referenceRightIndent",
                    "referenceRightIndent: 36"),
                required("spiritual-wisdom", LAYOUT_FILE, "paragraphGap", "paragraphGap: 14")),
            paged("spiritual-wisdom"),
            Stream.of(
                required("worship-header", TYPES_FILE, "titleMaxLength", "titleMaxLength: 33"),
                required("worship-header", TYPES_FILE, "titleSmallScale", "titleSmallScale: 0.83"),
                required("worship-header", LAYOUT_FILE, "titleSplit", "titleSplit: 0.7")),
            titleMeasured("worship-header"),
            Stream.of(
                required(
                    "chinese-monthly-scripture",
                    TYPES_FILE,
                    "titleMaxLength",
                    "titleMaxLength: 36"),
                required(
                    "chinese-monthly-scripture",
                    TYPES_FILE,
                    "titleSmallScale",
                    "titleSmallScale: 0.86"),
                required(
                    "chinese-monthly-scripture", LAYOUT_FILE, "titleSplit", "titleSplit: 0.7")),
            titleMeasured("chinese-monthly-scripture"),
            Stream.of(
                required(
                    "next-week-schedule", LAYOUT_FILE, "emptyRoleText", "emptyRoleText: \"N/A\"")))
        .flatMap(each -> each);
  }

  @Test
  void aServiceWithEverySettingPresentGivesNothing() throws PortFailure {
    ConfigurationSnapshot config = config();

    assertThat(SettingsCheck.missing(config, config.slideTypes())).isEmpty();
  }

  @Test
  void bothVerseNumberGapsAreReportedForAPassageTypeAndASermon() throws PortFailure {
    Map<String, String> files = files();
    files.put(LAYOUT_FILE, LAYOUT.replace("verseNumberGap: 2\nwideVerseNumberGap: 1\n", ""));
    ConfigurationSnapshot config = load(files);

    assertThat(SettingsCheck.missing(config, service(config, "bible-passage", "sermon")))
        .containsExactly(
            new Missing(LAYOUT_FILE, "bible-passage", "verseNumberGap"),
            new Missing(LAYOUT_FILE, "bible-passage", "wideVerseNumberGap"),
            new Missing(LAYOUT_FILE, "sermon", "verseNumberGap"),
            new Missing(LAYOUT_FILE, "sermon", "wideVerseNumberGap"));
  }

  @Test
  void aTypeThatLaysOutNoPassageNeedsNoVerseNumberGap() throws PortFailure {
    Map<String, String> files = files();
    files.put(LAYOUT_FILE, LAYOUT.replace("verseNumberGap: 2\nwideVerseNumberGap: 1\n", ""));
    ConfigurationSnapshot config = load(files);

    assertThat(
            SettingsCheck.missing(
                config,
                service(
                    config,
                    "worship-header",
                    "announcements",
                    "catechism",
                    "spiritual-wisdom",
                    "chinese-monthly-scripture",
                    "hymn",
                    "next-week-schedule",
                    "lords-prayer")))
        .isEmpty();
  }

  @ParameterizedTest(name = "{0} needs {2} in {1}")
  @MethodSource("requiredSettings")
  void eachSettingATypeNeedsIsReportedWhenItIsMissing(
      String type, String file, String key, String line) throws PortFailure {
    ConfigurationSnapshot config = configWithout(file, line);

    assertThat(SettingsCheck.missing(config, service(config, type)))
        .containsExactly(new Missing(file, type, key));
  }

  @Test
  void aMissingOrBlankPptNameIsReportedWithAppYamlAndNoType() throws PortFailure {
    ConfigurationSnapshot missing =
        configWithout(Configuration.APP, "pptName: \"Sunday Worship {date}\"");

    assertThat(SettingsCheck.missing(missing, service(missing, "lords-prayer")))
        .containsExactly(new Missing(Configuration.APP, "", "pptName"));

    Map<String, String> files = files();
    files.put(Configuration.APP, APP.replace("\"Sunday Worship {date}\"", "\" \""));
    ConfigurationSnapshot blank = load(files);

    assertThat(SettingsCheck.missing(blank, service(blank, "lords-prayer", "hymn")))
        .containsExactly(new Missing(Configuration.APP, "", "pptName"));
  }

  @Test
  void aLayoutKindThatIsNotKnownIsReportedAsWrittenAndNothingElseIsCheckedForIt()
      throws PortFailure {
    Map<String, String> files = files();
    files.put(TYPES_FILE, TYPES.replace("layoutKind: hymn", "layoutKind: Hymn"));
    files.put(LAYOUT_FILE, "schemaVersion: 1\n");
    ConfigurationSnapshot config = load(files);

    assertThat(SettingsCheck.missing(config, service(config, "hymn")))
        .containsExactly(new Missing(TYPES_FILE, "hymn", "Hymn"));
  }

  @Test
  void aTypeNoRowOfTheServiceUsesIsNotChecked() throws PortFailure {
    ConfigurationSnapshot config = configWithout(LAYOUT_FILE, "blockGap: 13");

    assertThat(SettingsCheck.missing(config, service(config, "bible-passage", "announcements")))
        .isEmpty();
    assertThat(SettingsCheck.missing(config, service(config, "bible-passage", "hymn")))
        .containsExactly(new Missing(LAYOUT_FILE, "hymn", "blockGap"));
  }

  @Test
  void aTypeUsedByTwoRowsIsReportedOnce() throws PortFailure {
    ConfigurationSnapshot config = configWithout(LAYOUT_FILE, "blockGap: 13");

    assertThat(SettingsCheck.missing(config, service(config, "hymn", "hymn")))
        .containsExactly(new Missing(LAYOUT_FILE, "hymn", "blockGap"));
  }

  @Test
  void staticAndScheduleTypesNeedNoHasTitle() throws PortFailure {
    ConfigurationSnapshot config = config();

    assertThat(config.slideType("lords-prayer").orElseThrow().hasTitle()).isEmpty();
    assertThat(config.slideType("next-week-schedule").orElseThrow().hasTitle()).isEmpty();
    assertThat(SettingsCheck.missing(config, service(config, "lords-prayer", "next-week-schedule")))
        .isEmpty();
  }

  @Test
  void aPassageWithATitleNeedsTheTitleValuesWhateverItsTag() throws PortFailure {
    Map<String, String> files = files();
    files.put(TYPES_FILE, TYPES.replace("hasTitle: false", "hasTitle: true"));
    ConfigurationSnapshot config = load(files);

    assertThat(SettingsCheck.missing(config, service(config, "opening-passage")))
        .contains(
            new Missing(TYPES_FILE, "opening-passage", "titleMaxLength"),
            new Missing(TYPES_FILE, "opening-passage", "titleSmallScale"));
  }

  @Test
  void hasTitleFalseIsReportedOnEveryKindButPassage() throws PortFailure {
    // Only a passage can leave out its {Title}; every other kind always writes one.
    Map<String, String> files = files();
    files.put(
        TYPES_FILE,
        TYPES.replace(
            "    layoutKind: header\n    hasTitle: true\n    titleMaxLength: 33",
            "    layoutKind: header\n    hasTitle: false\n    titleMaxLength: 33"));
    ConfigurationSnapshot config = load(files);

    assertThat(config.slideType("worship-header").orElseThrow().hasTitle()).contains(false);
    assertThat(SettingsCheck.missing(config, service(config, "worship-header")))
        .contains(new Missing(TYPES_FILE, "worship-header", "hasTitle"));
  }

  @Test
  void theOpeningPassageNeedsNoTitleValues() throws PortFailure {
    // It has no titleSmallScale line in TYPES.
    ConfigurationSnapshot config = config();

    assertThat(config.slideType("opening-passage").orElseThrow().titleSmallScale()).isEmpty();
    assertThat(SettingsCheck.missing(config, service(config, "opening-passage"))).isEmpty();
  }

  @Test
  void titleSplitIsNotAskedOfATypeWhoseTitleIsNotMeasured() throws PortFailure {
    Map<String, String> files = files();
    files.put(LAYOUT_FILE, LAYOUT.replace("titleSplit: 0.7\n", ""));
    ConfigurationSnapshot config = load(files);

    // A static slide, the schedule and a passage with no {Title}.
    List<SlideType> unmeasured =
        config.slideTypes().stream()
            .filter(
                type ->
                    type.layoutKind().equals("static")
                        || type.layoutKind().equals("schedule")
                        || type.key().equals("opening-passage"))
            .toList();

    assertThat(unmeasured)
        .extracting(SlideType::layoutKind)
        .contains("static", "schedule", "passage");
    assertThat(SettingsCheck.missing(config, unmeasured)).isEmpty();
    assertThat(SettingsCheck.missing(config, service(config, "worship-header")))
        .containsExactly(new Missing(LAYOUT_FILE, "worship-header", "titleSplit"));
  }

  // The sermon's second tag. Whether each tag is in the template is checked by the layout when the
  // row is made.

  @Test
  void aSermonWithoutItsPassageTagIsReportedWithTheFileTheTypeAndTheKey() throws PortFailure {
    ConfigurationSnapshot config =
        configWithout(TYPES_FILE, "passageTag: \"autoppt:title-text 4\"");

    assertThat(config.slideType("sermon").orElseThrow().passageTag()).isEmpty();
    assertThat(SettingsCheck.missing(config, service(config, "sermon")))
        .containsExactly(new Missing(TYPES_FILE, "sermon", "passageTag"));
  }

  @Test
  void onlyTheSermonNeedsAPassageTag() throws PortFailure {
    ConfigurationSnapshot config = config();

    assertThat(config.slideType("sermon").orElseThrow().passageTag())
        .contains("autoppt:title-text 4");
    assertThat(config.slideType("call-to-worship").orElseThrow().passageTag()).isEmpty();
    assertThat(SettingsCheck.missing(config, config.slideTypes())).isEmpty();
  }

  @Test
  void aSermonLayoutWithoutTheSermonEditorStillNeedsItsPassageTag() throws PortFailure {
    Map<String, String> files = files();
    files.put(
        TYPES_FILE,
        TYPES
            .replace("    editor: sermon\n", "    editor: header\n")
            .replace("    passageTag: \"autoppt:title-text 4\"\n", ""));
    ConfigurationSnapshot config = load(files);

    assertThat(SettingsCheck.missing(config, service(config, "sermon")))
        .containsExactly(new Missing(TYPES_FILE, "sermon", "passageTag"));
  }

  @Test
  void aSermonEditorWithoutTheSermonLayoutStillNeedsItsPassageTag() throws PortFailure {
    Map<String, String> files = files();
    files.put(
        TYPES_FILE,
        TYPES
            .replace("    layoutKind: sermon\n", "    layoutKind: header\n")
            .replace("    passageTag: \"autoppt:title-text 4\"\n", ""));
    ConfigurationSnapshot config = load(files);

    assertThat(config.slideType("sermon").orElseThrow().layoutKind()).isEqualTo("header");
    assertThat(SettingsCheck.missing(config, service(config, "sermon")))
        .containsExactly(new Missing(TYPES_FILE, "sermon", "passageTag"));
  }

  @Test
  void staticAndScheduleSlidesNeedOnlyTheEmptyRoleText() throws PortFailure {
    Map<String, String> files = files();
    files.put(LAYOUT_FILE, "schemaVersion: 1\nemptyRoleText: \"N/A\"\n");
    files.put(
        FONTS_FILE, "schemaVersion: 1\nfonts:\n  \"Century Gothic\": \"TeX Gyre Adventor\"\n");
    ConfigurationSnapshot config = load(files);

    assertThat(SettingsCheck.missing(config, service(config, "lords-prayer", "next-week-schedule")))
        .isEmpty();
  }

  @Test
  void aTypeWhoseOnlyMeasuredTextIsItsTitleNeedsNoHeightValues() throws PortFailure {
    Map<String, String> files = files();
    files.put(LAYOUT_FILE, LAYOUT.replace("safetyMargin: 0\n", ""));
    files.put(
        FONTS_FILE,
        FONTS.replace("    lineHeight: 1.23\n", "").replace("    lineHeight: 1.24\n", ""));
    ConfigurationSnapshot config = load(files);

    assertThat(
            SettingsCheck.missing(
                config, service(config, "worship-header", "chinese-monthly-scripture")))
        .isEmpty();
  }

  /** Each type's name line in TYPES: a type of any kind needs a name. */
  static Stream<Arguments> names() {
    return Stream.of(
        Arguments.of("opening-passage", "name: \"Opening Passage\""),
        Arguments.of("bible-passage", "name: \"Bible Passage\""),
        Arguments.of("call-to-worship", "name: \"Call to Worship\""),
        Arguments.of("worship-header", "name: \"Worship Header\""),
        Arguments.of("sermon", "name: \"Sermon\""),
        Arguments.of("announcements", "name: \"Announcements\""),
        Arguments.of("catechism", "name: \"Catechism\""),
        Arguments.of("spiritual-wisdom", "name: \"Spiritual Wisdom\""),
        Arguments.of("chinese-monthly-scripture", "name: \"Chinese Monthly Scripture\""),
        Arguments.of("hymn", "name: \"Hymn\""),
        Arguments.of("next-week-schedule", "name: \"Next Week's Schedule\""),
        Arguments.of("lords-prayer", "name: \"Lord's Prayer\""));
  }

  @ParameterizedTest(name = "{0} needs its name")
  @MethodSource("names")
  void everyTypeOfTheServiceNeedsItsName(String type, String line) throws PortFailure {
    ConfigurationSnapshot config = configWithout(TYPES_FILE, line);

    assertThat(config.slideType(type).orElseThrow().name()).isEmpty();
    assertThat(SettingsCheck.missing(config, service(config, type)))
        .containsExactly(new Missing(TYPES_FILE, type, "name"));
  }

  @Test
  void aMissingNameIsReportedFirstAndBesideTheTypesOtherMissingSettings() throws PortFailure {
    Map<String, String> files = files();
    files.put(
        TYPES_FILE,
        TYPES.replace("    name: \"Hymn\"\n", "").replace("    titleMaxLength: 37\n", ""));
    ConfigurationSnapshot config = load(files);

    assertThat(SettingsCheck.missing(config, service(config, "hymn")))
        .containsExactly(
            new Missing(TYPES_FILE, "hymn", "name"),
            new Missing(TYPES_FILE, "hymn", "titleMaxLength"));
  }

  @Test
  void numberedItemsIsNeededOnlyWhereTheEditorIsTextBlocks() throws PortFailure {
    // The Catechism is laid out as text blocks but its editor is catechism, and the Spiritual
    // Wisdom quote and every other type have no numberedItems line at all.
    ConfigurationSnapshot config = config();

    assertThat(config.slideType("announcements").orElseThrow().numberedItems()).contains(false);
    assertThat(config.slideType("catechism").orElseThrow().numberedItems()).isEmpty();
    assertThat(
            SettingsCheck.missing(
                config, service(config, "catechism", "spiritual-wisdom", "bible-passage")))
        .isEmpty();
  }

  @Test
  void aTypeWithANameAndANumberedItemsItDoesNotNeedIsStillFine() throws PortFailure {
    Map<String, String> files = files();
    files.put(
        TYPES_FILE,
        TYPES.replace(
            "    editor: catechism\n", "    editor: catechism\n    numberedItems: true\n"));
    ConfigurationSnapshot config = load(files);

    assertThat(config.slideType("catechism").orElseThrow().numberedItems()).contains(true);
    assertThat(SettingsCheck.missing(config, service(config, "catechism"))).isEmpty();
  }

  @Test
  void aFontWithNoMetricsIsMissingTheValuesEachTypeUses() throws PortFailure {
    Map<String, String> files = files();
    files.put(
        FONTS_FILE,
        FONTS.substring(0, FONTS.indexOf("  \"Century Gothic Bold\":\n    lineHeight")));
    ConfigurationSnapshot config = load(files);

    assertThat(
            SettingsCheck.missing(
                config, service(config, "sermon", "worship-header", "announcements")))
        .containsExactly(
            new Missing(FONTS_FILE, "sermon", "metrics.Century Gothic Bold.lineHeight"),
            new Missing(FONTS_FILE, "sermon", "metrics.Century Gothic Bold.widthScale"),
            new Missing(FONTS_FILE, "worship-header", "metrics.Century Gothic Bold.widthScale"),
            new Missing(FONTS_FILE, "announcements", "metrics.Century Gothic Bold.lineHeight"),
            new Missing(FONTS_FILE, "announcements", "metrics.Century Gothic Bold.widthScale"));
  }
}
