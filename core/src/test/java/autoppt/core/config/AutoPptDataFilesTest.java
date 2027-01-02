package autoppt.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.model.LibraryFile;
import autoppt.core.ports.PortFailure;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The AutoPPTData configuration files parse. The files under {@code
 * src/test/resources/autopptdata/} are copies of the files in the AutoPPTData repository's {@code
 * config/} folder. Keep them byte-identical: change both together.
 */
class AutoPptDataFilesTest {

  private static final String ROOT = "/autopptdata/";
  private static final String TEMPLATE_ID = "1Njchznjkd2toS1DqIvAStjP0w4gyMNq9S8j1q8v9U_E";

  /**
   * A template tag: {@code autoppt:<kind>} or {@code autoppt:<kind> <name>}, one space before the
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

  /**
   * One memorization type serves both of the preset's rows, which differ by title, like the two
   * Catechism rows.
   */
  @Test
  void thePresetsTwoMemorizationRowsShareOneTypeAndDifferByTitle() throws PortFailure {
    ConfigurationSnapshot config = load();

    assertThat(config.normalPreset().rows())
        .filteredOn(row -> row.type().equals("bible-verse-memorization"))
        .extracting(PresetRow::title)
        .containsExactly(
            Optional.of("Bible Verse Memorization"),
            Optional.of("Bible Verse Memorization (Next Week)"));
    assertThat(config.slideTypes())
        .extracting(SlideType::key)
        .doesNotContain("bible-verse-memorization-next-week");
  }

  @Test
  void theSixFilesParseWithTheSpecifiedValues() throws PortFailure {
    ConfigurationSnapshot config = load();

    assertThat(config.app().templates())
        .containsExactly(new TemplateRef(TEMPLATE_ID, "en", TEMPLATE_ID));
    assertThat(config.app().pptName()).contains("Sunday Worship {date}");
    assertThat(config.slideTypes())
        .extracting(SlideType::key)
        .containsExactly(
            "opening-passage",
            "bible-passage",
            "monthly-scripture",
            "bible-verse-memorization",
            "call-to-worship",
            "prayer-of-confession",
            "offering",
            "sunday-service-header",
            "worship-header",
            "sermon",
            "announcements",
            "supplications",
            "catechism",
            "spiritual-wisdom",
            "chinese-monthly-scripture",
            "hymn",
            "next-week-schedule",
            "lords-prayer",
            "holy-communion",
            "apostles-creed",
            "doxology",
            "benediction");
    // Monthly Scripture is a passage type of its own.
    SlideType monthly = config.slideType("monthly-scripture").orElseThrow();
    assertThat(monthly.name()).contains("Monthly Scripture");
    assertThat(monthly.tags()).containsExactly("autoppt:title-text 2");
    assertThat(monthly.layoutKind()).isEqualTo("passage");
    assertThat(monthly.editor()).contains("passage");
    assertThat(monthly.defaultTitle()).contains("Monthly Scripture");
    assertThat(monthly.titleMaxLength()).hasValue(50);
    assertThat(monthly.titleSmallScale()).hasValue(0.9);
    // Bible Verse Memorization is a passage type of its own. One type serves this week and next
    // week. The default title is the name, in title case.
    SlideType memorization = config.slideType("bible-verse-memorization").orElseThrow();
    assertThat(memorization.tags()).containsExactly("autoppt:title-text 2");
    assertThat(memorization.layoutKind()).isEqualTo("passage");
    assertThat(memorization.editor()).contains("passage");
    assertThat(memorization.name()).contains("Bible Verse Memorization");
    assertThat(memorization.defaultTitle()).contains("Bible Verse Memorization");
    // The two header types start with a title.
    assertThat(config.slideType("sunday-service-header").orElseThrow().defaultTitle())
        .contains("Sunday Service");
    assertThat(config.slideType("worship-header").orElseThrow().defaultTitle()).contains("Worship");
    // The template's layouts: title-text 3 is unused, title-text 5 is Prayer of Confession's alone,
    // and the Offering has its own slide.
    for (String key :
        List.of(
            "bible-passage", "announcements", "supplications", "spiritual-wisdom", "catechism")) {
      assertThat(config.slideType(key).orElseThrow().tags())
          .as(key)
          .containsExactly("autoppt:title-text 2");
    }
    assertThat(config.slideType("call-to-worship").orElseThrow().tags())
        .containsExactly("autoppt:title-text 4");
    assertThat(config.slideType("offering").orElseThrow().tags())
        .containsExactly("autoppt:offering");
    SlideType confession = config.slideType("prayer-of-confession").orElseThrow();
    assertThat(confession.tags()).containsExactly("autoppt:title-text 5");
    assertThat(confession.layoutKind()).isEqualTo("passage");
    assertThat(confession.editor()).contains("passage");
    assertThat(confession.defaultTitle()).contains("Prayer of Confession");
    assertThat(config.slideTypes())
        .flatExtracting(SlideType::tags)
        .doesNotContain("autoppt:title-text 3")
        .containsOnlyOnce("autoppt:title-text 5");
    assertThat(config.slideType("holy-communion").orElseThrow().tags())
        .containsExactly(
            "autoppt:static holy-communion 1",
            "autoppt:static holy-communion 2",
            "autoppt:static holy-communion 3");
    assertThat(config.slideType("holy-communion").orElseThrow().editor()).isEmpty();
    assertThat(config.slideType("spiritual-wisdom").orElseThrow().defaultTitle())
        .contains("Spiritual Wisdom and Profound Sayings");
    assertThat(config.slideType("chinese-monthly-scripture").orElseThrow().defaultTitle())
        .contains("本月金句");

    assertThat(config.normalPreset().skippedKeys()).isEmpty();
    assertThat(config.normalPreset().rows()).hasSize(25);
    assertThat(config.normalPreset().rows().getFirst().type()).isEqualTo("opening-passage");
    // The Monthly Scripture row (3rd) uses its own type and keeps its title.
    assertThat(config.normalPreset().rows().get(2))
        .isEqualTo(new PresetRow("monthly-scripture", Optional.of("Monthly Scripture")));
    // The two memorization rows (6th and 8th) use the one memorization type and differ by title.
    assertThat(config.normalPreset().rows().get(5))
        .isEqualTo(
            new PresetRow("bible-verse-memorization", Optional.of("Bible Verse Memorization")));
    assertThat(config.normalPreset().rows().get(7))
        .isEqualTo(
            new PresetRow(
                "bible-verse-memorization", Optional.of("Bible Verse Memorization (Next Week)")));
    // The two catechism rows (7th and 9th) have their own titles.
    assertThat(List.of(config.normalPreset().rows().get(6), config.normalPreset().rows().get(8)))
        .containsExactly(
            new PresetRow("catechism", Optional.of("The Westminster Shorter Catechism Q&A")),
            new PresetRow(
                "catechism", Optional.of("The Westminster Shorter Catechism Q&A (Next Week)")));
    // The header rows take their type's default title.
    assertThat(config.normalPreset().rows())
        .filteredOn(row -> row.type().endsWith("-header"))
        .containsExactly(
            new PresetRow("sunday-service-header", Optional.empty()),
            new PresetRow("worship-header", Optional.empty()));
    // The Supplications row comes right after Spiritual Wisdom and takes its type's default title.
    assertThat(config.normalPreset().rows().subList(9, 12))
        .containsExactly(
            new PresetRow("spiritual-wisdom", Optional.empty()),
            new PresetRow("supplications", Optional.empty()),
            new PresetRow("worship-header", Optional.empty()));
    assertThat(config.slideType("supplications").orElseThrow().defaultTitle())
        .contains("Supplications");
    // The Call to Worship row and the one sermon row have no title.
    assertThat(config.normalPreset().rows().get(12))
        .isEqualTo(new PresetRow("call-to-worship", Optional.empty()));
    assertThat(config.normalPreset().rows().get(16))
        .isEqualTo(new PresetRow("prayer-of-confession", Optional.of("Prayer of Confession")));
    assertThat(config.normalPreset().rows().get(18))
        .isEqualTo(new PresetRow("sermon", Optional.empty()));
    assertThat(config.normalPreset().rows().getLast().type()).isEqualTo("next-week-schedule");
    assertThat(config.normalPreset().rows())
        .extracting(PresetRow::type)
        .containsOnlyOnce("sermon")
        .doesNotContain("holy-communion", "sermon-header", "sermon-passage");

    // The layout values and font metrics are tuned over time, so only their presence is checked.
    // sourceIndent is in the file but not read; an absent value is read as missing.
    assertThat(config.layout().verseGap()).isPresent();
    assertThat(config.layout().safetyMargin()).isPresent();
    assertThat(config.layout().referenceRightIndent()).isPresent();
    assertThat(config.layout().verseNumberScale()).hasValue(0.65);
    assertThat(config.layout().verseNumberGap()).hasValue(2.0);
    assertThat(config.layout().wideVerseNumberGap()).hasValue(1.0);
    assertThat(config.layout().emptyRoleText()).isPresent();
    for (String font : List.of("Century Gothic", "Century Gothic Bold")) {
      assertThat(config.fonts().metrics(font).lineHeight()).as(font).isPresent();
      assertThat(config.fonts().metrics(font).widthScale()).as(font).isPresent();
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

    List<String> tags =
        config.slideTypes().stream()
            .flatMap(t -> Stream.concat(t.tags().stream(), t.passageTag().stream()))
            .toList();
    assertThat(tags).allMatch(tag -> TAG.matcher(tag).matches(), "follows the template tag format");
    Map<String, Set<String>> typesByTag = new HashMap<>();
    for (SlideType type : config.slideTypes()) {
      assertThat(type.tags()).doesNotHaveDuplicates();
      for (String tag : type.tags()) {
        typesByTag.computeIfAbsent(tag, t -> new HashSet<>()).add(type.key());
      }
    }
    // A static slide belongs to one type only; layout tags may be shared.
    config.slideTypes().stream()
        .filter(t -> t.layoutKind().equals("static"))
        .flatMap(t -> t.tags().stream())
        .forEach(tag -> assertThat(typesByTag.get(tag)).hasSize(1));
    assertThat(typesByTag.get(HYMN_POOL)).containsExactly("hymn");

    Set<String> keys = config.slideTypes().stream().map(SlideType::key).collect(Collectors.toSet());
    assertThat(config.normalPreset().rows()).extracting(PresetRow::type).allMatch(keys::contains);

    // Every layout kind is one the app knows, and every setting the layouts need is there.
    assertThat(config.slideTypes())
        .extracting(SlideType::layoutKind)
        .allMatch(kind -> LayoutKind.of(kind).isPresent());
    assertThat(SettingsCheck.missing(config, config.slideTypes())).isEmpty();

    assertThat(resource("config/README.md"))
        .contains("`hymns/`", "`config/`", "5-minute time limit", "no size limit")
        .doesNotContain("50 MB")
        .contains("app.yaml", "slide-types.yaml", "presets/normal.yaml", "layout.yaml")
        .contains("fonts.yaml");
  }

  @Test
  void everyTypeHasItsNameAndTheTextBlockEditorsSayWhetherTheAppNumbersTheItems()
      throws PortFailure {
    // Each type's name, editor and numberedItems.
    ConfigurationSnapshot config = load();

    Map<String, String> names = new LinkedHashMap<>();
    names.put("opening-passage", "Opening Passage");
    names.put("bible-passage", "Bible Passage");
    names.put("monthly-scripture", "Monthly Scripture");
    names.put("bible-verse-memorization", "Bible Verse Memorization");
    names.put("call-to-worship", "Call to Worship");
    names.put("prayer-of-confession", "Prayer of Confession");
    names.put("offering", "Offering");
    names.put("sunday-service-header", "Sunday Service Header");
    names.put("worship-header", "Worship Header");
    names.put("sermon", "Sermon");
    names.put("announcements", "Announcements");
    names.put("supplications", "Supplications");
    names.put("catechism", "Catechism");
    names.put("spiritual-wisdom", "Spiritual Wisdom");
    names.put("chinese-monthly-scripture", "Chinese Monthly Scripture");
    names.put("hymn", "Hymn");
    names.put("next-week-schedule", "Next Week's Schedule");
    names.put("lords-prayer", "Lord's Prayer");
    names.put("holy-communion", "Holy Communion");
    names.put("apostles-creed", "Apostles' Creed");
    names.put("doxology", "Doxology");
    names.put("benediction", "Benediction");
    Map<String, String> read = new LinkedHashMap<>();
    for (SlideType type : config.slideTypes()) {
      read.put(type.key(), type.name().orElse(null));
    }
    assertThat(read).containsExactlyEntriesOf(names);

    for (SlideType type : config.slideTypes()) {
      switch (type.key()) {
        case "supplications" -> assertThat(type.numberedItems()).as(type.key()).contains(true);
        case "announcements" -> assertThat(type.numberedItems()).as(type.key()).contains(false);
        default -> assertThat(type.numberedItems()).as(type.key()).isEmpty();
      }
    }
    SlideType call = config.slideType("call-to-worship").orElseThrow();
    assertThat(call.tags()).containsExactly("autoppt:title-text 4");
    assertThat(call.layoutKind()).isEqualTo("reference-passage");
    assertThat(call.editor()).contains("reference-passage");
    assertThat(call.defaultTitle()).isEmpty();
    SlideType sermon = config.slideType("sermon").orElseThrow();
    assertThat(sermon.tags()).containsExactly("autoppt:title-text 13");
    assertThat(sermon.passageTag()).contains("autoppt:title-text 4");
    assertThat(sermon.layoutKind()).isEqualTo("sermon");
    assertThat(sermon.editor()).contains("sermon");
    assertThat(sermon.defaultTitle()).isEmpty();
    assertThat(config.slideTypes())
        .filteredOn(type -> type.passageTag().isPresent())
        .containsExactly(sermon);
    assertThat(config.slideType("sermon-header")).isEmpty();
    assertThat(config.slideType("sermon-passage")).isEmpty();
    SlideType catechism = config.slideType("catechism").orElseThrow();
    assertThat(catechism.editor()).contains("catechism");
    assertThat(catechism.layoutKind()).isEqualTo("text-blocks");
    assertThat(resource(Configuration.SLIDE_TYPES)).doesNotContain("reference-titled-passage");
    assertThat(resource(Configuration.NORMAL_PRESET)).doesNotContain("reference-titled-passage");
  }

  @Test
  void everyMeasuredTitleStartsAtTheScaleOf0Point9AndTheSermonTitleAt120Characters()
      throws PortFailure {
    ConfigurationSnapshot config = load();

    // Every type with a {Title} has titleSmallScale; the opening passage has no {Title}. The
    // sermon's scale is for its passage slides' reference titles.
    List<String> measured =
        List.of(
            "bible-passage",
            "monthly-scripture",
            "bible-verse-memorization",
            "call-to-worship",
            "prayer-of-confession",
            "offering",
            "sunday-service-header",
            "worship-header",
            "sermon",
            "announcements",
            "supplications",
            "catechism",
            "spiritual-wisdom",
            "chinese-monthly-scripture",
            "hymn");
    for (SlideType type : config.slideTypes()) {
      if (measured.contains(type.key())) {
        // The Spiritual Wisdom title is not shrunk on 2 lines.
        // These keep the template size on 2 lines; every other measured title shrinks.
        Set<String> noShrink = Set.of("spiritual-wisdom", "bible-verse-memorization", "catechism");
        double scale = noShrink.contains(type.key()) ? 1.0 : 0.9;
        assertThat(type.titleSmallScale()).as(type.key()).hasValue(scale);
        assertThat(type.titleMaxLength()).as(type.key()).isPresent();
      } else {
        assertThat(type.titleSmallScale()).as(type.key()).isEmpty();
      }
    }
    assertThat(config.slideType("sermon").orElseThrow().titleMaxLength()).hasValue(120);
    assertThat(config.slideType("opening-passage").orElseThrow().titleMaxLength()).isEmpty();
  }

  @Test
  void theOpeningPassageAloneHasNoTitleAndStaticAndScheduleTypesSayNothing() throws PortFailure {
    ConfigurationSnapshot config = load();

    for (SlideType type : config.slideTypes()) {
      if (!type.needsHasTitle()) {
        assertThat(type.hasTitle()).as(type.key()).isEmpty();
      } else {
        assertThat(type.hasTitle()).as(type.key()).contains(!type.key().equals("opening-passage"));
      }
    }
  }

  @Test
  void everyTypeWithATitleButTheSermonAllows50Characters() throws PortFailure {
    ConfigurationSnapshot config = load();

    List<SlideType> titled =
        config.slideTypes().stream().filter(type -> type.titleMaxLength().isPresent()).toList();

    assertThat(titled).hasSize(15);
    for (SlideType type : titled) {
      int most = type.key().equals("sermon") ? 120 : 50;
      assertThat(type.titleMaxLength()).as(type.key()).hasValue(most);
    }
  }
}
