package autoppt.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.config.AppConfig;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.config.FontMap;
import autoppt.core.config.LayoutSettings;
import autoppt.core.config.Preset;
import autoppt.core.config.PresetRow;
import autoppt.core.config.SlideType;
import autoppt.core.dates.ServiceDate;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.hymns.HymnShareRequest;
import autoppt.core.hymns.ShareKind;
import autoppt.core.hymns.ShareOutcome;
import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.RowId;
import autoppt.core.model.ScheduleRole;
import autoppt.core.ports.PortFailure;
import autoppt.core.run.RunRequest;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * The service and its rows (functional-spec W2, W3, R1 to R3, R10, R11; performance-design D2, D5).
 * Added 2026-12-25, u4-service-builder code-generation, Step 9. Changed 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 3: the slide list names a row by its type,
 * with the row's main setting on the right; the Sermon Header is the sermon.
 */
class ServiceBuilderTest {

  /** Wednesday 23 September 2026, 10:00 in Toronto; the coming Sunday is the 27th. */
  private static final Clock WEDNESDAY =
      Clock.fixed(Instant.parse("2026-09-23T14:00:00Z"), ZoneId.of("America/Toronto"));

  /** Sunday 27 September 2026, 23:30 in Toronto (already the 28th in UTC). */
  private static final Clock SUNDAY_NIGHT =
      Clock.fixed(Instant.parse("2026-09-28T03:30:00Z"), ZoneId.of("America/Toronto"));

  private static SlideType type(
      String key, String name, String tag, String layoutKind, String editor, String title) {
    return new SlideType(
        key,
        Optional.ofNullable(name),
        List.of(tag),
        layoutKind,
        Optional.ofNullable(editor),
        Optional.ofNullable(title),
        OptionalInt.of(40),
        OptionalDouble.of(0.8),
        "text-blocks".equals(editor) ? Optional.of(false) : Optional.empty(),
        Optional.empty());
  }

  private static final List<SlideType> TYPES =
      List.of(
          type(
              "opening-passage",
              "Opening Passage",
              "autoppt:opening-passage",
              "passage",
              "passage",
              null),
          type(
              "bible-passage", "Bible Passage", "autoppt:title-text 2", "passage", "passage", null),
          type(
              "call-to-worship",
              "Call to Worship",
              "autoppt:title-text 2",
              "reference-passage",
              "reference-passage",
              null),
          type(
              "announcements",
              "Announcements",
              "autoppt:title-text 2",
              "text-blocks",
              "text-blocks",
              "Announcements"),
          type("hymn", "Hymn", "autoppt:hymn-background", "hymn", "hymn", null),
          type(
              "chinese-monthly-scripture",
              "Chinese Monthly Scripture",
              "autoppt:title-text 2",
              "title-only",
              "title-only",
              "\u672C\u6708\u91D1\u53E5"),
          type("nameless", null, "autoppt:title-text 1", "header", "header", null),
          type(
              "lords-prayer",
              "Lord's Prayer",
              "autoppt:static lords-prayer 1",
              "static",
              null,
              null),
          type("doxology", "Doxology", "autoppt:static doxology", "static", null, null));

  private static ConfigurationSnapshot config(List<PresetRow> rows, List<String> skipped) {
    return config(TYPES, rows, skipped);
  }

  private static ConfigurationSnapshot config(
      List<SlideType> types, List<PresetRow> rows, List<String> skipped) {
    return new ConfigurationSnapshot(
        // Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: pptName,
        // which only Make slides reads.
        new AppConfig(List.of(), Optional.empty()),
        types,
        new Preset(rows, skipped),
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
            Optional.empty()),
        new FontMap(Map.of(), Map.of()));
  }

  private static final List<PresetRow> PRESET =
      List.of(
          new PresetRow("opening-passage", Optional.empty()),
          new PresetRow("bible-passage", Optional.of("Monthly Scripture")),
          new PresetRow("announcements", Optional.empty()),
          new PresetRow("hymn", Optional.empty()),
          new PresetRow("lords-prayer", Optional.empty()));

  private final List<String> lines = new ArrayList<>();

  private ServiceBuilder builder(Clock clock) {
    ServiceBuilder builder =
        new ServiceBuilder(
            config(PRESET, List.of("gone-type")),
            clock,
            (level, line) -> lines.add(level + " " + line));
    builder.newService();
    return builder;
  }

  private ServiceBuilder builder() {
    return builder(WEDNESDAY);
  }

  private static RowId idOf(ServiceBuilder builder, int index) {
    return builder.rows().get(index).id();
  }

  private static List<String> types(ServiceBuilder builder) {
    return builder.rows().stream().map(RowSnapshot::type).toList();
  }

  @Test
  void aNewServiceIsTheDefaultSlideListInOrderOnTheComingSunday() {
    ServiceBuilder builder = builder();

    assertThat(types(builder))
        .containsExactly(
            "opening-passage", "bible-passage", "announcements", "hymn", "lords-prayer");
    assertThat(builder.rows())
        .extracting(RowSnapshot::title)
        .containsExactly("", "Monthly Scripture", "Announcements", "", "");
    assertThat(builder.rows()).extracting(RowSnapshot::id).doesNotHaveDuplicates();
    RowSnapshot row = builder.rows().get(2);
    assertThat(row.passage()).isEmpty();
    assertThat(row.items()).isEmpty();
    assertThat(row.hymnId()).isEmpty();
    assertThat(row.names()).isEmpty();
    assertThat(builder.serviceDate()).isEqualTo(LocalDate.of(2026, 9, 27));
    assertThat(builder(SUNDAY_NIGHT).serviceDate()).isEqualTo(LocalDate.of(2026, 9, 27));
  }

  /**
   * With the test copies of the shared configuration. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 6-8.
   */
  @Test
  void aNewServicesHeaderRowsStartWithSundayServiceAndWorship() throws PortFailure {
    ServiceBuilder builder =
        new ServiceBuilder(sharedConfiguration(), WEDNESDAY, (level, line) -> {});

    builder.newService();

    assertThat(builder.rows())
        .filteredOn(row -> row.type().equals("sunday-service-header"))
        .extracting(RowSnapshot::title)
        .containsExactly("Sunday Service");
    assertThat(builder.rows())
        .filteredOn(row -> row.type().equals("worship-header"))
        .extracting(RowSnapshot::title)
        .containsExactly("Worship");
  }

  /**
   * With the test copies of the shared configuration: the rows of a new service that still need
   * something, so Make slides is off until they have it. The empty Announcements and Supplications
   * rows are not among them. Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback
   * 10-11.
   */
  @Test
  void aNewServiceWarnsTheRowsThatNeedSomethingAndNotItsEmptyAnnouncementsOrSupplications()
      throws PortFailure {
    ServiceBuilder builder =
        new ServiceBuilder(sharedConfiguration(), WEDNESDAY, (level, line) -> {});

    builder.newService();

    assertThat(builder.rows()).extracting(RowSnapshot::type).contains("supplications");
    assertThat(builder.rows())
        .filteredOn(row -> builder.warning(row).isPresent())
        .extracting(RowSnapshot::type)
        .containsExactly(
            "opening-passage",
            "monthly-scripture",
            "bible-verse-memorization",
            "catechism",
            // Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 13-14:
            // next week's row uses the same type.
            "bible-verse-memorization",
            "catechism",
            "spiritual-wisdom",
            "call-to-worship",
            "hymn",
            "hymn",
            "prayer-of-confession",
            "sermon",
            "hymn",
            "offering",
            "hymn",
            "next-week-schedule");
  }

  private static ConfigurationSnapshot sharedConfiguration() throws PortFailure {
    FakeLibrarySync library = new FakeLibrarySync();
    for (String path :
        List.of(
            Configuration.APP,
            Configuration.SLIDE_TYPES,
            Configuration.NORMAL_PRESET,
            Configuration.LAYOUT,
            Configuration.FONTS)) {
      try (InputStream in =
          Objects.requireNonNull(
              ServiceBuilderTest.class.getResourceAsStream("/autopptdata/" + path), path)) {
        String content = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        library.withFile(new LibraryFile(path, "sha-" + path, 1, content));
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
    return new Configuration(library).load();
  }

  @Test
  void aPresetRowWhoseTypeIsNotInTheSharedLibraryIsSkippedAndLogged() {
    builder();

    assertThat(lines)
        .containsExactly(
            "WARN service preset row skipped file=config/presets/normal.yaml type=\"gone-type\"");
  }

  @Test
  void newServiceClearsEverythingTypedAndGivesNewIds() {
    ServiceBuilder builder = builder();
    RowId first = idOf(builder, 1);
    builder.setTitle(first, "Old title");
    builder.setDate(LocalDate.of(2026, 10, 4));

    builder.newService();

    assertThat(builder.rows().get(1).title()).isEqualTo("Monthly Scripture");
    assertThat(builder.rows()).extracting(RowSnapshot::id).doesNotContain(first);
    assertThat(builder.serviceDate()).isEqualTo(LocalDate.of(2026, 9, 27));
  }

  @Test
  void aSlideIsAddedAfterTheSelectedRowOrAtTheEndAndAnyTypeMoreThanOnce() {
    ServiceBuilder builder = builder();

    RowId added = builder.add("announcements", Optional.of(idOf(builder, 0)));
    builder.add("doxology", Optional.empty());

    assertThat(idOf(builder, 1)).isEqualTo(added);
    assertThat(types(builder))
        .containsExactly(
            "opening-passage",
            "announcements",
            "bible-passage",
            "announcements",
            "hymn",
            "lords-prayer",
            "doxology");
    assertThat(builder.rows().get(1).title()).isEqualTo("Announcements");
    assertThatThrownBy(() -> builder.add("no-such-type", Optional.empty()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void removingARowSelectsTheNextOneOrThePreviousWhenItWasLast() {
    ServiceBuilder builder = builder();
    RowId second = idOf(builder, 1);
    RowId third = idOf(builder, 2);
    RowId fourth = idOf(builder, 3);
    RowId last = idOf(builder, 4);

    assertThat(builder.remove(second)).contains(third);
    assertThat(builder.remove(last)).contains(fourth);
    assertThat(types(builder)).containsExactly("opening-passage", "announcements", "hymn");

    builder.remove(idOf(builder, 0));
    builder.remove(idOf(builder, 0));
    assertThat(builder.remove(idOf(builder, 0))).isEmpty();
    assertThat(builder.rows()).isEmpty();
  }

  @Test
  void rowsMoveUpAndDownAndNothingHappensAtTheEnds() {
    ServiceBuilder builder = builder();
    RowId first = idOf(builder, 0);
    RowId last = idOf(builder, 4);

    builder.moveDown(first);
    builder.moveUp(last);
    builder.moveUp(idOf(builder, 0));
    builder.moveDown(idOf(builder, 4));

    assertThat(types(builder))
        .containsExactly(
            "bible-passage", "opening-passage", "announcements", "lords-prayer", "hymn");
  }

  @Test
  void aTitleIsCutAtTheTypesMostCharactersCountedAsCodePoints() {
    ServiceBuilder builder = builder();
    RowId row = idOf(builder, 1);

    // titleMaxLength is 40: the emoji is one character, so 39 letters fit after it.
    builder.setTitle(row, "\uD83D\uDE00" + "a".repeat(45));

    assertThat(builder.rows().get(1).title()).isEqualTo("\uD83D\uDE00" + "a".repeat(39));
    builder.setTitle(row, "Short");
    assertThat(builder.rows().get(1).title()).isEqualTo("Short");
  }

  @Test
  void theTypedFieldsOfARowAreKept() {
    ServiceBuilder builder = builder();
    RowId row = idOf(builder, 2);

    builder.setPassage(idOf(builder, 1), "John 8:12");
    builder.setItems(row, List.of("Bring a friend", "Choir at 9"));
    builder.setText(row, "Quote text");
    builder.setSource(row, "Thomas");
    builder.setRoleName(row, "{Presider}", "Grace");
    builder.setSpeaker(row, "Pastor Lee");

    RowSnapshot changed = builder.rows().get(2);
    assertThat(builder.rows().get(1).passage()).isEqualTo("John 8:12");
    assertThat(changed.items()).containsExactly("Bring a friend", "Choir at 9");
    assertThat(changed.text()).isEqualTo("Quote text");
    assertThat(changed.source()).isEqualTo("Thomas");
    assertThat(changed.names()).containsExactly(Map.entry("{Presider}", "Grace"));
    assertThat(changed.speaker()).isEqualTo("Pastor Lee");
  }

  // The slide list: the type's name on the left, the row's main setting on the right (Added
  // 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3; written before the code).

  private static SlideType sermon() {
    return new SlideType(
        "sermon",
        Optional.of("Sermon"),
        List.of("autoppt:title-text 13"),
        "sermon",
        Optional.of("sermon"),
        Optional.empty(),
        OptionalInt.of(120),
        OptionalDouble.of(0.8),
        Optional.empty(),
        Optional.of("autoppt:title-text 4"));
  }

  private ServiceBuilder listBuilder() {
    List<SlideType> types = new ArrayList<>(TYPES);
    types.add(
        type(
            "bible-verse-memorization",
            "Bible Verse Memorization",
            "autoppt:title-text 2",
            "passage",
            "passage",
            null));
    types.add(typed("catechism", "text-blocks", "catechism", null));
    types.add(typed("worship-header", "header", "header", null));
    types.add(typed("next-week-schedule", "schedule", "schedule", null));
    types.add(typed("spiritual-wisdom", "quote", "quote", null));
    types.add(sermon());
    return builderWith(types);
  }

  @Test
  void aRowIsNamedByItsTypeNeverItsTypedTitle() {
    ServiceBuilder builder = listBuilder();
    RowId verse = builder.add("bible-verse-memorization", Optional.empty());
    RowId hymnRow = builder.add("hymn", Optional.empty());
    RowId notices = builder.add("announcements", Optional.empty());
    RowId sermon = builder.add("sermon", Optional.empty());
    RowId unnamed = builder.add("nameless", Optional.empty());
    builder.setTitle(verse, "BIBLE VERSE MEMORIZATION Q&A #25");
    builder.chooseHymn(hymnRow, hymn("amazing", "Amazing Grace", "Amazing grace"));
    builder.setTitle(notices, "News");
    builder.setTitle(sermon, "The Light");
    builder.setTitle(unnamed, "Old header");

    assertThat(builder.rows())
        .extracting(builder::listName)
        .containsExactly(
            "Bible Verse Memorization", "Hymn", "Announcements", "Sermon", "Unnamed slide");
  }

  @Test
  void aRowsMainSettingIsOnTheRight() {
    ServiceBuilder builder = listBuilder();
    RowId verse = builder.add("bible-verse-memorization", Optional.empty());
    RowId hymnRow = builder.add("hymn", Optional.empty());
    RowId noHymn = builder.add("hymn", Optional.empty());
    RowId notices = builder.add("announcements", Optional.empty());
    RowId catechism = builder.add("catechism", Optional.empty());
    RowId header = builder.add("worship-header", Optional.empty());
    RowId sermon = builder.add("sermon", Optional.empty());
    RowId schedule = builder.add("next-week-schedule", Optional.empty());
    RowId statics = builder.add("lords-prayer", Optional.empty());
    builder.setTitle(verse, "BIBLE VERSE MEMORIZATION Q&A #25");
    builder.setPassage(verse, " John 3:16 ");
    builder.chooseHymn(hymnRow, hymn("amazing", "Amazing Grace", "Amazing grace"));
    builder.setItems(notices, List.of("a", "b", "c"));
    // The Catechism shows its body, not its title (Changed 2026-12-26, u4-service-builder
    // code-generation, Step 20 feedback 15-20).
    builder.setTitle(catechism, "The Westminster Shorter Catechism Q&A");
    builder.setText(catechism, "Q. What is the chief end of man?\nA. To glorify God.");
    builder.setTitle(header, "Worship");
    builder.setTitle(sermon, "The Light");
    builder.setPassage(sermon, "John 8:12");

    assertThat(builder.rowSummary(row(builder, verse))).isEqualTo("John 3:16");
    assertThat(builder.rowSummary(row(builder, hymnRow))).isEqualTo("Amazing Grace");
    assertThat(builder.rowSummary(row(builder, noHymn))).isEmpty();
    assertThat(builder.rowSummary(row(builder, notices))).isEqualTo("(3)");
    assertThat(builder.rowSummary(row(builder, catechism)))
        .isEqualTo("Q. What is the chief end of man?");
    assertThat(builder.rowSummary(row(builder, header))).isEqualTo("Worship");
    assertThat(builder.rowSummary(row(builder, sermon))).isEqualTo("The Light");
    assertThat(builder.rowSummary(row(builder, schedule))).isEmpty();
    assertThat(builder.rowSummary(row(builder, statics))).isEmpty();
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. */
  @Test
  void theTypeNamesAreThoseOfEveryTypeThatHasOneStaticTypesToo() {
    ServiceBuilder builder = listBuilder();
    List<String> menu = new ArrayList<>();
    builder.addSlideMenu().slides().forEach(choice -> menu.add(choice.name()));
    builder.addSlideMenu().statics().forEach(choice -> menu.add(choice.name()));

    assertThat(builder.typeNames())
        .contains("Hymn", "Lord's Prayer")
        .containsExactlyInAnyOrderElementsOf(menu);
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. */
  @Test
  void aCatechismRowShowsItsBodysFirstLineAsPlainText() {
    ServiceBuilder builder = listBuilder();
    RowId catechism = builder.add("catechism", Optional.empty());
    builder.setTitle(catechism, "The Westminster Shorter Catechism Q&A");

    builder.setText(catechism, "**Q. 1** What is _the chief end_ of man?\nA. To glorify God.");
    assertThat(builder.rowSummary(row(builder, catechism)))
        .isEqualTo("Q. 1 What is the chief end of man?");
    assertThat(builder.progressSummary(row(builder, catechism)))
        .isEqualTo("Q. 1 What is the chief end of man?");

    builder.setText(catechism, "\n\n---\n**\n## [Question 2](https://example.org)\n\nAnswer");
    assertThat(builder.rowSummary(row(builder, catechism))).isEqualTo("Question 2");

    // A quote is written as its plain text on one line, its list items included, as on the slide
    // (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20).
    builder.setText(catechism, "> - Listed answer\n> - Second");
    assertThat(builder.rowSummary(row(builder, catechism))).isEqualTo("Listed answer Second");

    for (String nothing : List.of("", "   \n", "---\n\n**")) {
      builder.setText(catechism, nothing);
      assertThat(builder.rowSummary(row(builder, catechism))).as(nothing).isEmpty();
    }
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5. */
  @Test
  void aQuoteRowShowsItsSourceAsTypedOnTheRight() {
    ServiceBuilder builder = listBuilder();
    RowId quote = builder.add("spiritual-wisdom", Optional.empty());
    builder.setText(quote, "Be humble");

    assertThat(builder.rowSummary(row(builder, quote))).isEmpty();
    builder.setSource(quote, " Thomas \u00e0 Kempis ");
    assertThat(builder.rowSummary(row(builder, quote))).isEqualTo("Thomas \u00e0 Kempis");
  }

  // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9: the title and
  // speaker are typed, since a sermon without them now warns.
  @Test
  void aSermonRowWarnsOnlyForAPassageTheCheckFoundFaultyNeverForAnEmptyOne() {
    ServiceBuilder builder = listBuilder();
    RowId sermon = builder.add("sermon", Optional.empty());
    builder.setTitle(sermon, "The Light");
    builder.setSpeaker(sermon, "Pastor Lee");

    assertThat(builder.hasTitleField(row(builder, sermon))).isTrue();
    assertThat(builder.warning(row(builder, sermon))).isEmpty();
    builder.setPassage(sermon, " ; ");
    assertThat(builder.warning(row(builder, sermon))).isEmpty();

    builder.setPassage(sermon, "Jhon 3:16");
    builder.applyCheck(sermon, "Jhon 3:16", Optional.of(PassageProblem.notFound("Jhon 3:16")));
    assertThat(builder.warning(row(builder, sermon))).contains("We couldn't find 'Jhon 3:16'");

    builder.setPassage(sermon, "");
    assertThat(builder.warning(row(builder, sermon))).isEmpty();
  }

  @Test
  void aSermonRowHandsTheRunItsTitleSpeakerAndPassage() {
    ServiceBuilder builder = listBuilder();
    RowId sermon = builder.add("sermon", Optional.empty());
    builder.setTitle(sermon, "x".repeat(130));
    builder.setSpeaker(sermon, "Pastor Lee");
    builder.setPassage(sermon, "John 8:12");

    RunRequest.Row row = runRow(builder.toRunRequest(builder.snapshot(), "t1", true), sermon);

    assertThat(row.slideType()).isEqualTo("sermon");
    assertThat(row.title()).isEqualTo("x".repeat(120));
    assertThat(row.speaker()).isEqualTo("Pastor Lee");
    assertThat(row.passage()).isEqualTo("John 8:12");
  }

  @Test
  void onlyTheTitledEditorsShowATitleFieldAndNeverTheOpeningPassage() {
    // Added 2026-12-25, Step 16: the rule the editors read (R10).
    ServiceBuilder builder = builder();
    builder.add("call-to-worship", Optional.empty());
    builder.add("chinese-monthly-scripture", Optional.empty());

    List<Boolean> titled = builder.rows().stream().map(builder::hasTitleField).toList();

    assertThat(titled).containsExactly(false, true, true, false, false, false, true);
    assertThat(builder.hasTitleField(RowSnapshot.empty(new RowId("x"), "gone-type", "Old")))
        .isFalse();
  }

  @Test
  void theSummaryOfAPassageItemListHymnOrPictureRowIsItsMainSetting() {
    ServiceBuilder builder = builder();
    builder.setPassage(idOf(builder, 1), "  John 8:12 ");
    builder.setItems(idOf(builder, 2), List.of("a", "b", "c", "d", "e"));
    RowId chinese = builder.add("chinese-monthly-scripture", Optional.empty());

    assertThat(builder.rowSummary(builder.rows().get(1))).isEqualTo("John 8:12");
    assertThat(builder.rowSummary(builder.rows().get(2))).isEqualTo("(5)");
    assertThat(builder.rowSummary(builder.rows().get(3))).isEmpty();
    assertThat(builder.rowSummary(builder.rows().get(4))).isEmpty();
    assertThat(builder.rowSummary(builder.rows().getLast())).isEqualTo("\u270e");
    assertThat(builder.rows().getLast().id()).isEqualTo(chinese);
    // Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: the progress
    // dialog and the support text have the same setting, but none for the title-only row.
    assertThat(builder.progressSummary(builder.rows().get(1))).isEqualTo("John 8:12");
    assertThat(builder.progressSummary(builder.rows().getLast())).isEmpty();
  }

  @Test
  void addSlideListsTheNamedTypesInFileOrderWithTheStaticOnesApart() {
    ServiceBuilder builder = builder();
    lines.clear();

    AddSlideMenu menu = builder.addSlideMenu();

    assertThat(menu.slides())
        .extracting(AddSlideMenu.Choice::name)
        .containsExactly(
            "Opening Passage",
            "Bible Passage",
            "Call to Worship",
            "Announcements",
            "Hymn",
            "Chinese Monthly Scripture");
    assertThat(menu.statics())
        .containsExactly(
            new AddSlideMenu.Choice("lords-prayer", "Lord's Prayer"),
            new AddSlideMenu.Choice("doxology", "Doxology"));
    assertThat(lines)
        .containsExactly(
            "WARN service type has no name file=config/slide-types.yaml type=\"nameless\""
                + " key=\"name\"");
  }

  @Test
  void aSnapshotIsAFrozenCopyWithTheDatesOfTheService() {
    ServiceBuilder builder = builder();
    builder.setDate(LocalDate.of(2026, 10, 4));

    ServiceSnapshot snapshot = builder.snapshot();
    builder.setTitle(idOf(builder, 1), "Changed after");
    builder.remove(idOf(builder, 0));

    assertThat(snapshot.rows()).hasSize(5);
    assertThat(snapshot.rows().get(1).title()).isEqualTo("Monthly Scripture");
    assertThat(snapshot.serviceDate().serviceDate()).isEqualTo(LocalDate.of(2026, 10, 4));
    assertThat(snapshot.serviceDate().nextWeekDate()).isEqualTo(LocalDate.of(2026, 10, 11));
    assertThat(snapshot.serviceDate().headerText()).isEqualTo("October 4th, 2026");
    assertThatThrownBy(() -> snapshot.rows().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void aRowIdThatIsNotInTheServiceIsRefused() {
    ServiceBuilder builder = builder();
    RowId stranger = new RowId("not-here");

    assertThatThrownBy(() -> builder.setTitle(stranger, "x"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> builder.remove(stranger)).isInstanceOf(IllegalArgumentException.class);
  }

  // Warnings, hymn rows, check results and the date (R6 to R9, R12; W4, W8 step 4; Changed
  // 2026-12-25, u4-service-builder code-generation, Step 10).

  private static final String TYPE_GONE =
      "This slide type is no longer available. Remove this row.";
  private static final String SETTING_MISSING =
      "A setting is missing from the shared library. Ask the developer.";

  private static SlideType noMaxLength() {
    return new SlideType(
        "no-max",
        Optional.of("No Max"),
        List.of("autoppt:title-text 1"),
        "header",
        Optional.of("header"),
        Optional.empty(),
        OptionalInt.empty(),
        OptionalDouble.of(0.8),
        Optional.empty(),
        Optional.empty());
  }

  private static SlideType unnumbered() {
    return new SlideType(
        "unnumbered",
        Optional.of("Unnumbered"),
        List.of("autoppt:title-text 2"),
        "text-blocks",
        Optional.of("text-blocks"),
        Optional.empty(),
        OptionalInt.of(40),
        OptionalDouble.of(0.8),
        Optional.empty(),
        Optional.empty());
  }

  private ServiceBuilder builderWith(List<SlideType> types) {
    ServiceBuilder builder =
        new ServiceBuilder(config(types, List.of(), List.of()), WEDNESDAY, (level, line) -> {});
    builder.newService();
    return builder;
  }

  private static Hymn hymn(String id, String title, String firstLine) {
    return new Hymn(
        id,
        title,
        "en",
        List.of(),
        List.of(new HymnBlock(List.of(firstLine))),
        Optional.empty(),
        Optional.empty(),
        "sha-" + id);
  }

  private static ServiceSnapshot savedService(RowSnapshot... rows) {
    LocalDate date = LocalDate.of(2026, 9, 20);
    return new ServiceSnapshot(
        new ServiceDate(date, date.plusWeeks(1), "September 20th, 2026"),
        List.of(rows),
        Map.of("future", "kept"));
  }

  private static RowSnapshot row(ServiceBuilder builder, RowId id) {
    return builder.rows().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
  }

  @Test
  void aSavedServiceOpensAsItWasLeftWithItsDateRowsAndUnknownKeys() {
    ServiceBuilder builder = builder();
    RowSnapshot passage =
        RowSnapshot.empty(new RowId("p"), "bible-passage", "Reading").withPassage("John 1:1");

    builder.open(savedService(passage));

    assertThat(builder.serviceDate()).isEqualTo(LocalDate.of(2026, 9, 20));
    assertThat(builder.rows()).containsExactly(passage);
    assertThat(builder.snapshot().unknownKeys()).containsExactly(Map.entry("future", "kept"));
  }

  @Test
  void aRowWhoseTypeIsGoneIsKeptWithItsSettingsAndWarnsToBeRemoved() {
    ServiceBuilder builder = builder();
    RowSnapshot titled =
        RowSnapshot.empty(new RowId("g1"), "retired", "Old title").withPassage("John 1:1");
    RowSnapshot untitled = RowSnapshot.empty(new RowId("g2"), "retired", "");

    builder.open(savedService(titled, untitled));

    assertThat(builder.rows()).containsExactly(titled, untitled);
    // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: the list's name
    // says the type is gone, with the saved title on the right.
    assertThat(builder.listName(titled)).isEqualTo("Slide no longer available");
    assertThat(builder.rowSummary(titled)).isEqualTo("Old title");
    assertThat(builder.listName(untitled)).isEqualTo("Slide no longer available");
    assertThat(builder.rowSummary(untitled)).isEmpty();
    assertThat(builder.warning(titled)).contains(TYPE_GONE);
  }

  @Test
  void aTypeLackingASettingTheEditorReadsWarnsThatASettingIsMissing() {
    ServiceBuilder builder = builderWith(List.of(TYPES.get(6), noMaxLength(), unnumbered()));
    RowId nameless = builder.add("nameless", Optional.empty());
    RowId noMax = builder.add("no-max", Optional.empty());
    RowId noNumbers = builder.add("unnumbered", Optional.empty());

    assertThat(builder.warning(row(builder, nameless))).contains(SETTING_MISSING);
    assertThat(builder.warning(row(builder, noMax))).contains(SETTING_MISSING);
    assertThat(builder.warning(row(builder, noNumbers))).contains(SETTING_MISSING);
  }

  // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9: the
  // announcements row has an item, since one with none now warns.
  @Test
  void aHymnRowWithNoHymnAndAPassageRowWithAnEmptyFieldWarnAndOthersDoNot() {
    ServiceBuilder builder = builder();
    RowId passage = idOf(builder, 1);
    builder.setPassage(passage, " ; ");
    builder.setItems(idOf(builder, 2), List.of("Choir at 9"));

    assertThat(builder.warning(builder.rows().get(3))).contains("Choose a hymn");
    assertThat(builder.warning(row(builder, passage))).contains("Choose a passage");
    assertThat(builder.warning(builder.rows().get(2))).isEmpty();
    assertThat(builder.warning(builder.rows().get(4))).isEmpty();

    builder.setPassage(passage, "John 8:12");
    assertThat(builder.warning(row(builder, passage))).isEmpty();
  }

  @Test
  void theFirstWarningThatAppliesIsShownAMissingSettingBeforeNoHymn() {
    SlideType namelessHymn =
        new SlideType(
            "hymn",
            Optional.empty(),
            List.of("autoppt:hymn-background"),
            "hymn",
            Optional.of("hymn"),
            Optional.empty(),
            OptionalInt.of(40),
            OptionalDouble.of(0.8),
            Optional.empty(),
            Optional.empty());
    ServiceBuilder builder = builderWith(List.of(namelessHymn));
    RowId hymnRow = builder.add("hymn", Optional.empty());

    assertThat(builder.warning(row(builder, hymnRow))).contains(SETTING_MISSING);
  }

  // Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes: a check is kept,
  // and counts only for the text it was made for.
  @Test
  void aCheckResultShowsForTheTextItWasMadeForAndNotForOtherText() {
    ServiceBuilder builder = builder();
    RowId passage = idOf(builder, 1);
    builder.setPassage(passage, "Jhon 3:16");

    assertThat(
            builder.applyCheck(
                passage, "Jhon 3:16", Optional.of(PassageProblem.notFound("Jhon 3:16"))))
        .isTrue();
    assertThat(builder.warning(row(builder, passage))).contains("We couldn't find 'Jhon 3:16'");

    builder.setPassage(passage, "Jhon 3:16");
    assertThat(builder.warning(row(builder, passage))).contains("We couldn't find 'Jhon 3:16'");

    builder.setPassage(passage, "John 3:16");
    assertThat(builder.warning(row(builder, passage))).isEmpty();
  }

  @Test
  void aLateResultForOlderTextIsIgnored() {
    ServiceBuilder builder = builder();
    RowId passage = idOf(builder, 1);
    builder.setPassage(passage, "Psalm 1-150");

    assertThat(builder.applyCheck(passage, "Psalm 1-150", Optional.of(PassageProblem.tooLarge())))
        .isTrue();
    assertThat(builder.warning(row(builder, passage)))
        .contains("This passage is too long for one request. Choose a shorter passage.");

    builder.setPassage(passage, "Psalm 23");
    assertThat(builder.applyCheck(passage, "Psalm 1-150", Optional.of(PassageProblem.tooLarge())))
        .isFalse();
    assertThat(builder.warning(row(builder, passage))).isEmpty();
    assertThat(builder.applyCheck(passage, "Psalm 23", Optional.empty())).isTrue();
    assertThat(builder.warning(row(builder, passage))).isEmpty();
  }

  @Test
  void aChosenHymnKeepsItsIdAndACopyAndFollowsTheSharedVersion() {
    ServiceBuilder builder = builder();
    RowId hymnRow = idOf(builder, 3);

    builder.chooseHymn(hymnRow, hymn("amazing", "Amazing Grace", "Amazing grace"));

    RowSnapshot chosen = row(builder, hymnRow);
    assertThat(chosen.hymnId()).contains("amazing");
    assertThat(chosen.hymnCopy())
        .contains(new HymnCopy("Amazing Grace", List.of(new HymnBlock(List.of("Amazing grace")))));
    assertThat(builder.listName(chosen)).isEqualTo("Hymn");
    assertThat(builder.rowSummary(chosen)).isEqualTo("Amazing Grace");
    assertThat(builder.warning(chosen)).isEmpty();
    assertThat(builder.isHymnGone(chosen)).isFalse();

    builder.matchHymns(List.of(hymn("amazing", "Amazing Grace (new)", "How sweet the sound")));

    RowSnapshot refreshed = row(builder, hymnRow);
    assertThat(refreshed.hymnCopy().orElseThrow().title()).isEqualTo("Amazing Grace (new)");
    assertThat(refreshed.hymnCopy().orElseThrow().blocks().getFirst().lines())
        .containsExactly("How sweet the sound");
  }

  @Test
  void aHymnGoneFromTheLibraryKeepsItsCopyUntilItComesBack() {
    ServiceBuilder builder = builder();
    RowId hymnRow = idOf(builder, 3);
    builder.chooseHymn(hymnRow, hymn("amazing", "Amazing Grace", "Amazing grace"));

    builder.matchHymns(List.of(hymn("other", "Other", "x")));

    RowSnapshot gone = row(builder, hymnRow);
    assertThat(builder.isHymnGone(gone)).isTrue();
    assertThat(gone.hymnCopy().orElseThrow().title()).isEqualTo("Amazing Grace");
    assertThat(builder.warning(gone)).isEmpty();
    assertThat(builder.rowSummary(gone)).isEqualTo("Amazing Grace");

    builder.matchHymns(List.of(hymn("amazing", "Amazing Grace", "Amazing grace")));
    assertThat(builder.isHymnGone(row(builder, hymnRow))).isFalse();
  }

  @Test
  void aDateBeforeTodayInTheComputersTimeZoneHasPassed() {
    ServiceBuilder builder = builder();

    builder.setDate(LocalDate.of(2026, 9, 20));
    assertThat(builder.dateHasPassed()).isTrue();
    builder.setDate(LocalDate.of(2026, 9, 23));
    assertThat(builder.dateHasPassed()).isFalse();
    builder.setDate(LocalDate.of(2026, 9, 27));
    assertThat(builder.dateHasPassed()).isFalse();

    ServiceBuilder lateSunday = builder(SUNDAY_NIGHT);
    lateSunday.setDate(LocalDate.of(2026, 9, 27));
    assertThat(lateSunday.dateHasPassed()).isFalse();
  }

  // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9: the
  // announcements row has an item, since one with none now warns.
  @Test
  void afterTheConfigurationChangesEveryRowIsWarnedByTheNewOne() {
    ServiceBuilder builder = builder();
    builder.setItems(idOf(builder, 2), List.of("Choir at 9"));
    RowSnapshot announcements = builder.rows().get(2);
    assertThat(builder.warning(announcements)).isEmpty();

    builder.configurationChanged(
        config(
            TYPES.stream().filter(t -> !t.key().equals("announcements")).toList(),
            PRESET,
            List.of()));

    assertThat(builder.rows()).contains(announcements);
    assertThat(builder.warning(announcements)).contains(TYPE_GONE);
  }

  // Going back to an earlier service, for undo and redo (Added 2026-12-25, u4-service-builder
  // code-generation, Step 20 feedback).

  @Test
  void restoringARemovedRowBringsTheServiceBackWithItsPassageCheck() {
    ServiceBuilder builder = builder();
    RowId passage = idOf(builder, 1);
    builder.setPassage(passage, "Jhon 3:16");
    builder.applyCheck(passage, "Jhon 3:16", Optional.of(PassageProblem.notFound("Jhon 3:16")));
    ServiceSnapshot earlier = builder.snapshot();
    builder.remove(passage);
    builder.setDate(LocalDate.of(2026, 10, 4));

    builder.restore(earlier);

    assertThat(builder.snapshot()).isEqualTo(earlier);
    assertThat(builder.serviceDate()).isEqualTo(LocalDate.of(2026, 9, 27));
    assertThat(builder.warning(row(builder, passage))).contains("We couldn't find 'Jhon 3:16'");
  }

  @Test
  void aPassageCheckCountsAfterARestoreOnlyForTheTextItWasMadeFor() {
    ServiceBuilder builder = builder();
    RowId passage = idOf(builder, 1);
    builder.setPassage(passage, "John 3:16");
    ServiceSnapshot good = builder.snapshot();
    builder.setPassage(passage, "Jhon 3:16");
    builder.applyCheck(passage, "Jhon 3:16", Optional.of(PassageProblem.notFound("Jhon 3:16")));
    ServiceSnapshot misspelled = builder.snapshot();

    builder.restore(good);
    assertThat(builder.warning(row(builder, passage))).isEmpty();

    builder.restore(misspelled);
    assertThat(builder.warning(row(builder, passage))).contains("We couldn't find 'Jhon 3:16'");
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes. */
  @Test
  void undoingNewServiceBringsARowsPassageWarningBack() {
    ServiceBuilder builder = builder();
    RowId passage = idOf(builder, 1);
    builder.setPassage(passage, "Jhon 3:16");
    builder.applyCheck(passage, "Jhon 3:16", Optional.of(PassageProblem.notFound("Jhon 3:16")));
    ServiceSnapshot earlier = builder.snapshot();

    builder.newService();
    // The new service's passage row has its own id, so the old result never applies to it.
    builder.setPassage(idOf(builder, 1), "Jhon 3:16");
    assertThat(builder.warning(builder.rows().get(1))).isEmpty();
    builder.restore(earlier);

    assertThat(builder.warning(row(builder, passage))).contains("We couldn't find 'Jhon 3:16'");
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes. */
  @Test
  void undoingAPassageChangeBringsTheWarningBackAfterTheNewTextWasCheckedToo() {
    ServiceBuilder builder = builder();
    RowId passage = idOf(builder, 1);
    builder.setPassage(passage, "Jhon 3:16");
    builder.applyCheck(passage, "Jhon 3:16", Optional.of(PassageProblem.notFound("Jhon 3:16")));
    ServiceSnapshot misspelled = builder.snapshot();
    builder.setPassage(passage, "John 3:16");
    builder.applyCheck(passage, "John 3:16", Optional.empty());
    assertThat(builder.warning(row(builder, passage))).isEmpty();

    builder.restore(misspelled);

    assertThat(builder.warning(row(builder, passage))).contains("We couldn't find 'Jhon 3:16'");
  }

  // What a row hands the run (R14, R15; FR9.3, FR9.6; Changed 2026-12-25, u4-service-builder
  // code-generation, Step 11).

  private static SlideType typed(String key, String layoutKind, String editor, Boolean numbered) {
    return new SlideType(
        key,
        Optional.of(key),
        List.of("autoppt:title-text 2"),
        layoutKind,
        Optional.of(editor),
        Optional.empty(),
        OptionalInt.of(40),
        OptionalDouble.of(0.8),
        Optional.ofNullable(numbered),
        Optional.empty());
  }

  private ServiceBuilder runBuilder() {
    List<SlideType> types = new ArrayList<>(TYPES);
    types.add(typed("supplications", "text-blocks", "text-blocks", true));
    types.add(typed("catechism", "text-blocks", "catechism", null));
    types.add(typed("spiritual-wisdom", "quote", "quote", null));
    types.add(typed("next-week-schedule", "schedule", "schedule", null));
    types.add(sermon());
    return builderWith(types);
  }

  private static RunRequest.Row runRow(RunRequest request, RowId id) {
    return request.rows().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
  }

  @Test
  void theRequestHasOneRowPerRowInListOrderWithTheTemplateDateAndOption() {
    ServiceBuilder builder = runBuilder();
    RowId opening = builder.add("opening-passage", Optional.empty());
    RowId reading = builder.add("bible-passage", Optional.empty());
    RowId call = builder.add("call-to-worship", Optional.empty());
    builder.setTitle(opening, "Not shown");
    builder.setTitle(reading, "Reading");
    builder.setPassage(reading, "John 8:12; Ps 23:1");
    builder.setTitle(call, "Never a title");
    builder.setPassage(call, "Psalm 95");
    ServiceSnapshot snapshot = builder.snapshot();

    RunRequest request = builder.toRunRequest(snapshot, "t1", false);

    assertThat(request.templateId()).isEqualTo("t1");
    assertThat(request.serviceDate()).isEqualTo(snapshot.serviceDate());
    assertThat(request.deleteLastWeeks()).isFalse();
    assertThat(builder.toRunRequest(snapshot, "t1", true).deleteLastWeeks()).isTrue();
    assertThat(request.rows())
        .extracting(RunRequest.Row::id)
        .containsExactly(opening, reading, call);
    // The Opening Passage and a reference-titled passage have no Title field (R10, R14).
    assertThat(request.rows()).extracting(RunRequest.Row::title).containsExactly("", "Reading", "");
    assertThat(runRow(request, reading).passage()).isEqualTo("John 8:12; Ps 23:1");
    assertThat(runRow(request, reading).slideType()).isEqualTo("bible-passage");
  }

  // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: the items are
  // handed one by one, so each starts its own slide. Changed 2026-12-25, u4-service-builder
  // code-generation, Step 20 review fixes: they are no longer joined into one text as well.
  @Test
  void itemsAreHandedOneByOneAndNotJoinedIntoOneText() {
    ServiceBuilder builder = runBuilder();
    RowId notices = builder.add("announcements", Optional.empty());
    builder.setItems(notices, List.of("Bring a **friend**", "Choir at 9\nRoom 2"));

    RunRequest request = builder.toRunRequest(builder.snapshot(), "t1", true);

    assertThat(runRow(request, notices).items())
        .containsExactly("Bring a **friend**", "Choir at 9\nRoom 2");
    assertThat(runRow(request, notices).text()).isEmpty();
    assertThat(runRow(request, notices).title()).isEqualTo("Announcements");
  }

  @Test
  void numberedItemsAreOneNumberedListWithEachLaterLineUnderItsNumber() {
    ServiceBuilder builder = runBuilder();
    RowId prayers = builder.add("supplications", Optional.empty());
    builder.setItems(prayers, List.of("For the sick", "For the church\nand its leaders\n\nAmen"));

    RunRequest request = builder.toRunRequest(builder.snapshot(), "t1", true);

    assertThat(runRow(request, prayers).items())
        .containsExactly("1. For the sick", "2. For the church\n   and its leaders\n\n   Amen");
  }

  /**
   * Blank lines before an item's first line would leave its number alone in an empty list item.
   * Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  @Test
  void aNumberedItemThatStartsWithBlankLinesHasItsNumberBeforeItsFirstText() {
    ServiceBuilder builder = runBuilder();
    RowId prayers = builder.add("supplications", Optional.empty());
    builder.setItems(prayers, List.of("\n \u00a0\nPray for A", "\n- Pray for B"));

    RunRequest request = builder.toRunRequest(builder.snapshot(), "t1", true);

    assertThat(runRow(request, prayers).items())
        .containsExactly("1. Pray for A", "2. - Pray for B");
  }

  /**
   * A number typed at the start of a numbered item is replaced by the app's, so each item shows one
   * number; a line that held only that number is left out. A later line that starts with a number
   * stays. Added 2026-12-26, u4-service-builder code-generation, Step 20 review answers; written
   * before the code.
   */
  @Test
  void aTypedNumberAtTheStartOfANumberedItemIsReplacedByTheApps() {
    ServiceBuilder builder = runBuilder();
    RowId prayers = builder.add("supplications", Optional.empty());
    builder.setItems(
        prayers,
        List.of(
            "3) For the sick",
            "1. For the church",
            "\n  12.  For the city\nand its people",
            "7.\n\nFor the schools",
            "1. Pray\n2. again"));

    RunRequest request = builder.toRunRequest(builder.snapshot(), "t1", true);

    assertThat(runRow(request, prayers).items())
        .containsExactly(
            "1. For the sick",
            "2. For the church",
            "3. For the city\n   and its people",
            "4. For the schools",
            "5. Pray\n   2. again");
  }

  /**
   * Only digits, then "." or ")", then a space or the end of the line are a typed number; a type
   * that does not number its items keeps what was typed. Added 2026-12-26, u4-service-builder
   * code-generation, Step 20 review answers.
   */
  @Test
  void aNumberThatIsNotATypedListNumberStaysAsDoesOneInAnUnnumberedItem() {
    ServiceBuilder builder = runBuilder();
    RowId prayers = builder.add("supplications", Optional.empty());
    RowId notices = builder.add("announcements", Optional.empty());
    builder.setItems(prayers, List.of("1.5 million", "2026 plans"));
    builder.setItems(notices, List.of("1. For the sick"));

    RunRequest request = builder.toRunRequest(builder.snapshot(), "t1", true);

    assertThat(runRow(request, prayers).items()).containsExactly("1. 1.5 million", "2. 2026 plans");
    assertThat(runRow(request, notices).items()).containsExactly("1. For the sick");
  }

  @Test
  void aWiderNumberIndentsItsLaterLinesFurther() {
    ServiceBuilder builder = runBuilder();
    RowId prayers = builder.add("supplications", Optional.empty());
    List<String> items = new ArrayList<>();
    for (int i = 1; i <= 9; i++) {
      items.add("Item " + i);
    }
    items.add("Ten\nmore");
    builder.setItems(prayers, items);

    List<String> handed =
        runRow(builder.toRunRequest(builder.snapshot(), "t1", true), prayers).items();

    assertThat(handed).startsWith("1. Item 1", "2. Item 2").endsWith("10. Ten\n    more");
  }

  /**
   * An item with no text takes no number and is not handed, so the numbers start at 1 with no gaps;
   * the service keeps every box as typed. Added 2026-12-25, u4-service-builder code-generation,
   * Step 20 feedback 12; written before the code.
   */
  @Test
  void anItemWithNoTextTakesNoNumberAndIsNotHandedToTheRun() {
    ServiceBuilder builder = runBuilder();
    RowId prayers = builder.add("supplications", Optional.empty());
    RowId notices = builder.add("announcements", Optional.empty());
    List<String> typedItems = List.of("", "Pray for A", "  \n ", "Pray for B");
    builder.setItems(prayers, typedItems);
    builder.setItems(notices, typedItems);

    RunRequest request = builder.toRunRequest(builder.snapshot(), "t1", true);

    assertThat(runRow(request, prayers).items()).containsExactly("1. Pray for A", "2. Pray for B");
    assertThat(runRow(request, notices).items()).containsExactly("Pray for A", "Pray for B");
    assertThat(row(builder, prayers).items()).isEqualTo(typedItems);
  }

  /**
   * An item whose Markdown shows nothing is empty, like a blank box: no number, not handed, not
   * counted, and a row of only such items makes no slides. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes; written before the code.
   */
  @Test
  void anItemWithNothingToSeeCountsAsEmptyEverywhere() {
    ServiceBuilder builder = runBuilder();
    RowId prayers = builder.add("supplications", Optional.empty());
    RowId notices = builder.add("announcements", Optional.empty());
    List<String> nothing =
        List.of(
            "---",
            "**",
            "****",
            "> ",
            "#",
            "- ",
            "1.",
            "[](https://example.org)",
            "\u00a0\u2007\u202f",
            "&nbsp;");

    for (RowId row : List.of(prayers, notices)) {
      builder.setItems(row, nothing);
      assertThat(builder.warning(row(builder, row))).isEmpty();
      assertThat(builder.makesNoSlides(row(builder, row))).isTrue();
      assertThat(runRow(builder.toRunRequest(builder.snapshot(), "t1", true), row).items())
          .isEmpty();
      assertThat(builder.rowSummary(row(builder, row))).isEqualTo("(0)");
    }

    List<String> withOne = new ArrayList<>(nothing);
    withOne.add("Pray for A");
    builder.setItems(prayers, withOne);
    assertThat(builder.makesNoSlides(row(builder, prayers))).isFalse();
    assertThat(runRow(builder.toRunRequest(builder.snapshot(), "t1", true), prayers).items())
        .containsExactly("1. Pray for A");
    assertThat(builder.rowSummary(row(builder, prayers))).isEqualTo("(1)");
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes. */
  @Test
  void theItemCountCountsOnlyTheItemsThatHaveText() {
    ServiceBuilder builder = runBuilder();
    RowId notices = builder.add("announcements", Optional.empty());

    builder.setItems(notices, List.of("Tea", "", "  \n ", "---", "Choir at 9"));

    assertThat(builder.rowSummary(row(builder, notices))).isEqualTo("(2)");
    assertThat(builder.progressSummary(row(builder, notices))).isEqualTo("(2)");
  }

  /**
   * Make slides' rule for having nothing to make, the run's own rule. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 12; written before the code.
   */
  @Test
  void onlyATextBlocksRowWithNoItemThatHasTextMakesNoSlides() {
    ServiceBuilder builder = runBuilder();
    RowId prayers = builder.add("supplications", Optional.empty());
    RowId notices = builder.add("announcements", Optional.empty());
    RowId catechism = builder.add("catechism", Optional.empty());
    RowId statics = builder.add("lords-prayer", Optional.empty());

    assertThat(builder.makesNoSlides(row(builder, prayers))).isTrue();
    assertThat(builder.makesNoSlides(row(builder, notices))).isTrue();
    builder.setItems(prayers, List.of("", "  \n "));
    assertThat(builder.makesNoSlides(row(builder, prayers))).isTrue();
    builder.setItems(prayers, List.of("", "Pray for A"));
    assertThat(builder.makesNoSlides(row(builder, prayers))).isFalse();
    // A blank catechism is warned, not skipped; every other row makes its slide.
    assertThat(builder.makesNoSlides(row(builder, catechism))).isFalse();
    assertThat(builder.makesNoSlides(row(builder, statics))).isFalse();
    assertThat(builder.makesNoSlides(RowSnapshot.empty(new RowId("x"), "gone-type", ""))).isFalse();
  }

  @Test
  void aCatechismQuoteScheduleAndSermonHandTheirOwnFields() {
    ServiceBuilder builder = runBuilder();
    RowId catechism = builder.add("catechism", Optional.empty());
    RowId quote = builder.add("spiritual-wisdom", Optional.empty());
    RowId schedule = builder.add("next-week-schedule", Optional.empty());
    RowId sermon = builder.add("sermon", Optional.empty());
    builder.setText(catechism, "Q1. What is ...?\n\n1. Not numbered by the app");
    builder.setText(quote, "Be humble");
    builder.setSource(quote, "Thomas");
    builder.setRoleName(schedule, "{Presider}", "Grace");
    builder.setTitle(sermon, "The Light");
    builder.setSpeaker(sermon, "Pastor Lee");

    RunRequest request = builder.toRunRequest(builder.snapshot(), "t1", true);

    assertThat(runRow(request, catechism).text())
        .isEqualTo("Q1. What is ...?\n\n1. Not numbered by the app");
    assertThat(runRow(request, catechism).items()).isEmpty();
    assertThat(runRow(request, quote).items()).isEmpty();
    assertThat(runRow(request, quote).text()).isEqualTo("Be humble");
    assertThat(runRow(request, quote).source()).isEqualTo("Thomas");
    assertThat(runRow(request, schedule).roles()).containsExactly(Map.entry("{Presider}", "Grace"));
    assertThat(runRow(request, schedule).title()).isEmpty();
    assertThat(runRow(request, sermon).title()).isEqualTo("The Light");
    assertThat(runRow(request, sermon).speaker()).isEqualTo("Pastor Lee");
  }

  @Test
  void aHymnRowHandsTheSharedVersionItsCopyWhenGoneAndNothingWhenNoneIsChosen() {
    ServiceBuilder builder = runBuilder();
    RowId shared = builder.add("hymn", Optional.empty());
    RowId gone = builder.add("hymn", Optional.empty());
    RowId none = builder.add("hymn", Optional.empty());
    Hymn amazing = hymn("amazing", "Amazing Grace", "Amazing grace");
    builder.chooseHymn(shared, amazing);
    builder.chooseHymn(gone, hymn("old", "Old Hymn", "Old words"));
    builder.matchHymns(List.of(amazing));

    RunRequest request = builder.toRunRequest(builder.snapshot(), "t1", true);

    assertThat(runRow(request, shared).hymn()).contains(amazing);
    Hymn fromCopy = runRow(request, gone).hymn().orElseThrow();
    assertThat(fromCopy.hymnId()).isEqualTo("old");
    assertThat(fromCopy.title()).isEqualTo("Old Hymn");
    assertThat(fromCopy.blocks()).containsExactly(new HymnBlock(List.of("Old words")));
    assertThat(runRow(request, none).hymn()).isEmpty();
  }

  // Rows that still need something typed (Added 2026-12-25, u4-service-builder code-generation,
  // Step 20 feedback 9; written before the code).

  @Test
  void aCatechismWithABlankBodyAsksForItAndOneWithABodyDoesNot() {
    ServiceBuilder builder = runBuilder();
    RowId catechism = builder.add("catechism", Optional.empty());
    builder.setTitle(catechism, "Catechism (this week)");

    assertThat(builder.warning(row(builder, catechism))).contains("Type the catechism.");
    builder.setText(catechism, " \n\n ");
    assertThat(builder.warning(row(builder, catechism))).contains("Type the catechism.");
    builder.setText(catechism, "Q1. What is ...?");
    assertThat(builder.warning(row(builder, catechism))).isEmpty();
  }

  @Test
  void aQuoteWithABlankTextAsksForItAndAnEmptySourceIsFine() {
    ServiceBuilder builder = runBuilder();
    RowId quote = builder.add("spiritual-wisdom", Optional.empty());
    builder.setSource(quote, "Thomas");

    assertThat(builder.warning(row(builder, quote))).contains("Type the quote.");
    builder.setText(quote, "Be humble");
    builder.setSource(quote, "");
    assertThat(builder.warning(row(builder, quote))).isEmpty();
  }

  /**
   * A catechism body or a quote that shows nothing on a slide is empty, as an item is. Added
   * 2026-12-26, u4-service-builder code-generation, Step 20 review answers; written before the
   * code.
   */
  @Test
  void aCatechismOrQuoteWithNothingToSeeAsksForItAsABlankOneDoes() {
    ServiceBuilder builder = runBuilder();
    RowId catechism = builder.add("catechism", Optional.empty());
    RowId quote = builder.add("spiritual-wisdom", Optional.empty());

    for (String nothing : List.of("****", "** **", "---", "> ", "[](https://example.org)")) {
      builder.setText(catechism, nothing);
      builder.setText(quote, nothing);

      assertThat(builder.warning(row(builder, catechism)))
          .as(nothing)
          .contains("Type the catechism.");
      assertThat(builder.warning(row(builder, quote))).as(nothing).contains("Type the quote.");
    }
    builder.setText(catechism, "**Q1.** What is ...?");
    builder.setText(quote, "> Be humble");
    assertThat(builder.warning(row(builder, catechism))).isEmpty();
    assertThat(builder.warning(row(builder, quote))).isEmpty();
  }

  @Test
  void aSermonAsksForItsTitleAndSpeakerAfterAnyPassageCheckResult() {
    ServiceBuilder builder = runBuilder();
    RowId sermon = builder.add("sermon", Optional.empty());
    String ask = "Type the sermon title and speaker.";

    assertThat(builder.warning(row(builder, sermon))).contains(ask);
    builder.setTitle(sermon, "The Light");
    assertThat(builder.warning(row(builder, sermon))).contains(ask);
    builder.setSpeaker(sermon, "  ");
    assertThat(builder.warning(row(builder, sermon))).contains(ask);
    builder.setSpeaker(sermon, "Pastor Lee");
    assertThat(builder.warning(row(builder, sermon))).isEmpty();
    builder.setTitle(sermon, " ");
    assertThat(builder.warning(row(builder, sermon))).contains(ask);

    builder.setPassage(sermon, "Jhon 3:16");
    builder.applyCheck(sermon, "Jhon 3:16", Optional.of(PassageProblem.notFound("Jhon 3:16")));
    assertThat(builder.warning(row(builder, sermon))).contains("We couldn't find 'Jhon 3:16'");
  }

  /**
   * An empty Announcements or Supplications row is fine: no warning, and it makes no slides.
   * Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11.
   */
  @Test
  void aTextBlocksRowWithNoItemThatHasTextHasNoWarningAndHandsTheRunNone() {
    ServiceBuilder builder = runBuilder();
    for (String type : List.of("announcements", "supplications")) {
      RowId row = builder.add(type, Optional.empty());

      assertThat(builder.warning(row(builder, row))).as(type).isEmpty();
      builder.setItems(row, List.of("", "  \n "));
      assertThat(builder.warning(row(builder, row))).as(type).isEmpty();
      // A numbered type writes no list of bare numbers.
      RunRequest.Row blank = runRow(builder.toRunRequest(builder.snapshot(), "t1", true), row);
      assertThat(blank.items()).as(type).isEmpty();
      assertThat(blank.text()).as(type).isEmpty();

      builder.setItems(row, List.of("Choir at 9", ""));
      assertThat(builder.warning(row(builder, row))).as(type).isEmpty();
    }
  }

  @Test
  void aScheduleWithEveryRoleBlankAsksForOneName() {
    ServiceBuilder builder = runBuilder();
    RowId schedule = builder.add("next-week-schedule", Optional.empty());

    assertThat(builder.warning(row(builder, schedule))).contains("Type at least one name.");
    builder.setRoleName(schedule, "{Presider}", "  ");
    builder.setRoleName(schedule, "{Leader}", "");
    assertThat(builder.warning(row(builder, schedule))).contains("Type at least one name.");
    builder.setRoleName(schedule, "{Leader}", "Peter");
    assertThat(builder.warning(row(builder, schedule))).isEmpty();
  }

  /**
   * Once the template's roles are read, a name saved under a role that is gone no longer counts, as
   * in the run. Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes; written
   * before the code.
   */
  @Test
  void aScheduleWhoseOnlyNamesAreForRolesTheTemplateNoLongerHasAsksForOne() {
    ServiceBuilder builder = runBuilder();
    RowId schedule = builder.add("next-week-schedule", Optional.empty());
    builder.setRoleName(schedule, "{Usher}", "Peter");
    // Until the roles are read, every saved name counts.
    assertThat(builder.warning(row(builder, schedule))).isEmpty();

    builder.templateRolesRead(List.of(new ScheduleRole("Presider", "{Presider}")));

    assertThat(builder.warning(row(builder, schedule))).contains("Type at least one name.");
    builder.setRoleName(schedule, "{Presider}", "Grace");
    assertThat(builder.warning(row(builder, schedule))).isEmpty();
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes. */
  @Test
  void aScheduleNameTypedAndThenDeletedLeavesTheRowAsItWasBefore() {
    ServiceBuilder builder = runBuilder();
    RowId schedule = builder.add("next-week-schedule", Optional.empty());
    RowSnapshot before = row(builder, schedule);

    builder.setRoleName(schedule, "{Presider}", "Gr");
    builder.setRoleName(schedule, "{Presider}", "");
    assertThat(row(builder, schedule)).isEqualTo(before);

    builder.setRoleName(schedule, "{Presider}", "Grace");
    builder.setRoleName(schedule, "{Presider}", " \n ");
    assertThat(row(builder, schedule)).isEqualTo(before);
  }

  @Test
  void aCatechismTitleOf41CharactersIsKeptWholeWithTheSharedSlideTypes() throws PortFailure {
    ServiceBuilder builder =
        new ServiceBuilder(sharedConfiguration(), WEDNESDAY, (level, line) -> {});
    RowId catechism = builder.add("catechism", Optional.empty());
    String title = "THE WESTMINSTER SHORTER CATECHISM Q&A #85";

    builder.setTitle(catechism, title);

    assertThat(title).hasSize(41);
    assertThat(row(builder, catechism).title()).isEqualTo(title);
  }

  @Test
  void aRowWhoseTypeIsGoneIsHandedAsItIsSoTheRunMakesItAProblem() {
    ServiceBuilder builder = runBuilder();
    RowSnapshot gone =
        RowSnapshot.empty(new RowId("g"), "retired", "Old title").withPassage("John 1:1");
    builder.open(savedService(gone));

    RunRequest.Row row = builder.toRunRequest(builder.snapshot(), "t1", true).rows().getFirst();

    assertThat(row.slideType()).isEqualTo("retired");
    assertThat(row.title()).isEqualTo("Old title");
    assertThat(row.passage()).isEqualTo("John 1:1");
  }

  // A hymn row's local edit, the newer-version badge, the buttons and what the row hands the run
  // (U5 functional-spec W1, W7, R1 to R5, R12, SM1). Added 2026-12-29, u5-hymns-and-sharing
  // code-generation, Step 4; written before the code.

  private static final String TYPE_LYRICS = "Type the lyrics.";

  /** A version of "Amazing Grace" with these blocks, the lines of each split at its newlines. */
  private static Hymn amazing(String sha, String... blocks) {
    return new Hymn(
        "amazing",
        "Amazing Grace",
        "en",
        List.of("Grace"),
        blocksOf(blocks),
        Optional.empty(),
        Optional.empty(),
        sha);
  }

  private static List<HymnBlock> blocksOf(String... blocks) {
    return Arrays.stream(blocks).map(b -> new HymnBlock(List.of(b.split("\n")))).toList();
  }

  private static LocalHymnEdit sharedEdit(String lyrics, String basedOnSha) {
    return new LocalHymnEdit(lyrics, Optional.of(basedOnSha), Optional.empty());
  }

  private static LocalHymnEdit newEdit(String title, String lyrics) {
    return new LocalHymnEdit(lyrics, Optional.empty(), Optional.of(title));
  }

  /** The preset service with "Amazing Grace" at version v1 chosen in its hymn row. */
  private ServiceBuilder amazingChosen() {
    ServiceBuilder builder = builder();
    builder.matchHymns(List.of(amazing("v1", "Line one", "Line two")));
    builder.chooseHymn(idOf(builder, 3), amazing("v1", "Line one", "Line two"));
    return builder;
  }

  /** A service of one hymn row holding a new hymn not yet saved for everyone. */
  private ServiceBuilder withNewHymn(String title, String lyrics) {
    ServiceBuilder builder = builder();
    builder.open(
        savedService(
            RowSnapshot.empty(new RowId("n"), "hymn", "")
                .withHymnEdit(Optional.of(newEdit(title, lyrics)))));
    return builder;
  }

  @Test
  void theFirstChangeMakesAnEditOfTheVersionShownAndTypingBackDropsIt() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);

    builder.editLyrics(id, "Line one\n\nLine two");
    assertThat(row(builder, id).hymnEdit()).isEmpty();

    builder.editLyrics(id, "Line one\n\nLine 2");
    assertThat(row(builder, id).hymnEdit()).contains(sharedEdit("Line one\n\nLine 2", "v1"));
    assertThat(builder.state(id, false).hasChanges()).isTrue();
    assertThat(builder.state(id, false).isNewHymn()).isFalse();
    assertThat(builder.state(id, false).newerVersion()).isEmpty();

    // The same blocks again, whatever the blank lines and trailing spaces.
    builder.editLyrics(id, "\nLine one  \n \n\nLine two\n");
    assertThat(row(builder, id).hymnEdit()).isEmpty();
    assertThat(builder.state(id, false).hasChanges()).isFalse();
    assertThat(row(builder, id).hymnCopy())
        .contains(new HymnCopy("Amazing Grace", blocksOf("Line one", "Line two")));
  }

  @Test
  void anEditedRowKeepsItsVersionWhenTheLibraryMovesOnAndShowsTheNewerOne() {
    ServiceBuilder builder = amazingChosen();
    RowId edited = idOf(builder, 3);
    RowId plain = builder.add("hymn", Optional.empty());
    builder.chooseHymn(plain, amazing("v1", "Line one", "Line two"));
    builder.editLyrics(edited, "My line");

    Hymn newer = amazing("v2", "Their line");
    builder.matchHymns(List.of(newer));

    assertThat(row(builder, edited).hymnCopy())
        .contains(new HymnCopy("Amazing Grace", blocksOf("Line one", "Line two")));
    assertThat(row(builder, edited).hymnEdit()).contains(sharedEdit("My line", "v1"));
    assertThat(builder.state(edited, false).newerVersion()).contains(newer);
    assertThat(builder.state(edited, false).canSave()).isTrue();
    assertThat(builder.state(edited, false).canDelete()).isFalse();
    assertThat(row(builder, plain).hymnCopy())
        .contains(new HymnCopy("Amazing Grace", blocksOf("Their line")));
    assertThat(builder.state(plain, false).newerVersion()).isEmpty();
    assertThat(builder.state(plain, false).canDelete()).isTrue();

    // Typed back to the version the edit was made from: the row follows the newer one.
    builder.editLyrics(edited, "Line one\n\nLine two");
    assertThat(row(builder, edited).hymnEdit()).isEmpty();
    assertThat(row(builder, edited).hymnCopy())
        .contains(new HymnCopy("Amazing Grace", blocksOf("Their line")));
    assertThat(builder.state(edited, false).newerVersion()).isEmpty();
  }

  @Test
  void choosingAnotherHymnDropsTheEditAndChoosingTheRowsOwnKeepsIt() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);
    builder.editLyrics(id, "My line");

    builder.chooseHymn(id, amazing("v1", "Line one", "Line two"));
    assertThat(row(builder, id).hymnEdit()).contains(sharedEdit("My line", "v1"));

    builder.chooseHymn(id, hymn("other", "Other", "x"));
    assertThat(row(builder, id).hymnId()).contains("other");
    assertThat(row(builder, id).hymnEdit()).isEmpty();
    assertThat(row(builder, id).hymnCopy())
        .contains(new HymnCopy("Other", List.of(new HymnBlock(List.of("x")))));

    ServiceBuilder added = withNewHymn("Love Incarnate", "Words");
    added.chooseHymn(new RowId("n"), hymn("other", "Other", "x"));
    assertThat(row(added, new RowId("n")).hymnEdit()).isEmpty();
  }

  @Test
  void aRowWhoseHymnIsGoneCanStillBeEditedAndKeepsItsCopy() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);
    builder.editLyrics(id, "My line");

    builder.matchHymns(List.of());
    HymnRowState gone = builder.state(id, false);
    assertThat(gone.gone()).isTrue();
    assertThat(gone.hasChanges()).isTrue();
    assertThat(gone.newerVersion()).isEmpty();
    assertThat(gone.canSave()).isFalse();
    assertThat(gone.canDiscard()).isTrue();
    assertThat(gone.canDelete()).isFalse();

    // Back at the version the edit was made from: no badge.
    builder.matchHymns(List.of(amazing("v1", "Line one", "Line two")));
    assertThat(builder.state(id, false).gone()).isFalse();
    assertThat(builder.state(id, false).newerVersion()).isEmpty();

    builder.editLyrics(id, "Line one\n\nLine two");
    builder.matchHymns(List.of());
    builder.editLyrics(id, "Typed while gone");
    assertThat(builder.state(id, false).hasChanges()).isTrue();
    builder.editLyrics(id, "Line one\n\nLine two");
    assertThat(row(builder, id).hymnEdit()).isEmpty();
    assertThat(row(builder, id).hymnCopy())
        .contains(new HymnCopy("Amazing Grace", blocksOf("Line one", "Line two")));

    // Typed while gone, the version is not known, so a hymn that comes back shows as newer.
    builder.editLyrics(id, "Typed while gone");
    Hymn back = amazing("v1", "Line one", "Line two");
    builder.matchHymns(List.of(back));
    assertThat(builder.state(id, false).newerVersion()).contains(back);
  }

  @Test
  void aNewHymnsEditIsNeverDroppedByTyping() {
    ServiceBuilder builder = withNewHymn("Love Incarnate", "Words");
    RowId id = new RowId("n");

    builder.editLyrics(id, "");

    assertThat(row(builder, id).hymnEdit()).contains(newEdit("Love Incarnate", ""));
    HymnRowState empty = builder.state(id, false);
    assertThat(empty.isNewHymn()).isTrue();
    assertThat(empty.hasChanges()).isFalse();
    assertThat(empty.gone()).isFalse();
    assertThat(empty.canSave()).isFalse();
    assertThat(empty.canDiscard()).isTrue();
    assertThat(empty.canDelete()).isFalse();
    builder.editLyrics(id, "Love came down");
    assertThat(builder.state(id, false).canSave()).isTrue();
    assertThat(builder.state(id, false).canDelete()).isFalse();
  }

  @Test
  void aRunningActionTurnsOffSaveAndDeleteButNotDiscard() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);

    HymnRowState shared = builder.state(id, false);
    assertThat(List.of(shared.canSave(), shared.canDiscard(), shared.canDelete()))
        .containsExactly(false, false, true);

    builder.editLyrics(id, "My line");
    HymnRowState edited = builder.state(id, false);
    assertThat(List.of(edited.canSave(), edited.canDiscard(), edited.canDelete()))
        .containsExactly(true, true, true);
    HymnRowState running = builder.state(id, true);
    assertThat(List.of(running.canSave(), running.canDiscard(), running.canDelete()))
        .containsExactly(false, true, false);

    RowId noHymn = builder.add("hymn", Optional.empty());
    builder.editLyrics(noHymn, "Words with no hymn");
    assertThat(row(builder, noHymn).hymnEdit()).isEmpty();
    HymnRowState none = builder.state(noHymn, false);
    assertThat(List.of(none.canSave(), none.canDiscard(), none.canDelete()))
        .containsExactly(false, false, false);
  }

  @Test
  void theRunGetsTheTypedLyricsUnderTheRowsTitle() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);
    builder.editLyrics(id, "My first line\nmy second\n\n\nMy next block");
    List<HymnBlock> typed = blocksOf("My first line\nmy second", "My next block");

    Hymn run =
        runRow(builder.toRunRequest(builder.snapshot(), "t1", true), id).hymn().orElseThrow();
    assertThat(run.title()).isEqualTo("Amazing Grace");
    assertThat(run.blocks()).isEqualTo(typed);

    builder.matchHymns(List.of());
    Hymn gone =
        runRow(builder.toRunRequest(builder.snapshot(), "t1", true), id).hymn().orElseThrow();
    assertThat(gone.title()).isEqualTo("Amazing Grace");
    assertThat(gone.blocks()).isEqualTo(typed);

    ServiceBuilder added = withNewHymn("Love Incarnate", "Love came down\n\nAt Christmas");
    Hymn fresh =
        runRow(added.toRunRequest(added.snapshot(), "t1", true), new RowId("n"))
            .hymn()
            .orElseThrow();
    assertThat(fresh.title()).isEqualTo("Love Incarnate");
    assertThat(fresh.blocks()).isEqualTo(blocksOf("Love came down", "At Christmas"));
  }

  @Test
  void aHymnRowWithNoLyricsAsksForThemAndANewHymnIsListedByItsTitle() {
    ServiceBuilder added = withNewHymn("Love Incarnate", " \n\n ");
    RowId id = new RowId("n");

    assertThat(added.warning(row(added, id))).contains(TYPE_LYRICS);
    assertThat(added.rowSummary(row(added, id))).isEqualTo("Love Incarnate");
    assertThat(added.listName(row(added, id))).isEqualTo("Hymn");
    added.editLyrics(id, "Love came down");
    assertThat(added.warning(row(added, id))).isEmpty();

    ServiceBuilder shared = amazingChosen();
    RowId hymnRow = idOf(shared, 3);
    shared.editLyrics(hymnRow, "");
    assertThat(shared.warning(row(shared, hymnRow))).contains(TYPE_LYRICS);
    RowId noHymn = shared.add("hymn", Optional.empty());
    assertThat(shared.warning(row(shared, noHymn))).contains("Choose a hymn");
  }

  // A new hymn, Discard, Use my text, clearing, the share request and its result (U5 W3, W4, W7
  // step 3, W8 step 5, R6 to R9, R13, R15; performance-design D2, D4). Added 2026-12-29,
  // u5-hymns-and-sharing code-generation, Step 5; written before the code.

  @Test
  void addingANewHymnPutsItInTheRowInPlaceOfItsHymn() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);
    builder.editLyrics(id, "My line");

    builder.addNewHymn(id, "Love Incarnate", "Love came down\n\nAt Christmas");

    RowSnapshot added = row(builder, id);
    assertThat(added.hymnId()).isEmpty();
    assertThat(added.hymnCopy()).isEmpty();
    assertThat(added.hymnEdit())
        .contains(newEdit("Love Incarnate", "Love came down\n\nAt Christmas"));
    assertThat(builder.state(id, false).isNewHymn()).isTrue();
    assertThat(builder.rowSummary(added)).isEqualTo("Love Incarnate");
    assertThat(builder.warning(added)).isEmpty();
  }

  @Test
  void discardingShowsTheSharedVersionNowTheRowsOwnCopyOrNoHymn() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);
    builder.editLyrics(id, "My line");
    builder.matchHymns(List.of(amazing("v2", "Their line")));

    builder.discardHymnEdit(id);

    assertThat(row(builder, id).hymnEdit()).isEmpty();
    assertThat(row(builder, id).hymnCopy())
        .contains(new HymnCopy("Amazing Grace", blocksOf("Their line")));

    builder.editLyrics(id, "My line");
    builder.matchHymns(List.of());
    builder.discardHymnEdit(id);
    assertThat(row(builder, id).hymnEdit()).isEmpty();
    assertThat(row(builder, id).hymnCopy())
        .contains(new HymnCopy("Amazing Grace", blocksOf("Their line")));

    builder.addNewHymn(id, "Love Incarnate", "Love came down");
    builder.discardHymnEdit(id);
    assertThat(row(builder, id).hymnId()).isEmpty();
    assertThat(row(builder, id).hymnCopy()).isEmpty();
    assertThat(row(builder, id).hymnEdit()).isEmpty();
    assertThat(builder.warning(row(builder, id))).contains("Choose a hymn");
  }

  @Test
  void usingMyTextOnTheNewerVersionBasesTheEditOnIt() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);
    builder.editLyrics(id, "My line");
    RowSnapshot before = row(builder, id);
    builder.useMyTextOnNewer(id);
    assertThat(row(builder, id)).isEqualTo(before);
    builder.matchHymns(List.of(amazing("v2", "Their line")));

    builder.useMyTextOnNewer(id);

    assertThat(row(builder, id).hymnEdit()).contains(sharedEdit("My line", "v2"));
    assertThat(row(builder, id).hymnCopy())
        .contains(new HymnCopy("Amazing Grace", blocksOf("Their line")));
    assertThat(builder.state(id, false).newerVersion()).isEmpty();
    assertThat(builder.state(id, false).canDelete()).isTrue();

    // Someone else saved the same text: nothing is left of the edit.
    builder.matchHymns(List.of(amazing("v3", "My line")));
    builder.useMyTextOnNewer(id);
    assertThat(row(builder, id).hymnEdit()).isEmpty();
    assertThat(row(builder, id).hymnCopy())
        .contains(new HymnCopy("Amazing Grace", blocksOf("My line")));
  }

  @Test
  void clearingDropsEveryRowsEditAndANewHymnsRowHasNoHymn() {
    ServiceBuilder builder = amazingChosen();
    RowId edited = idOf(builder, 3);
    RowId added = builder.add("hymn", Optional.empty());
    RowId notices = idOf(builder, 2);
    builder.editLyrics(edited, "My line");
    builder.addNewHymn(added, "Love Incarnate", "Love came down");
    builder.setItems(notices, List.of("Choir at 9"));
    RowSnapshot untouched = row(builder, notices);

    builder.clearHymnEdits();

    assertThat(builder.rows()).extracting(RowSnapshot::hymnEdit).containsOnly(Optional.empty());
    assertThat(row(builder, edited).hymnId()).contains("amazing");
    assertThat(row(builder, edited).hymnCopy())
        .contains(new HymnCopy("Amazing Grace", blocksOf("Line one", "Line two")));
    assertThat(row(builder, added).hymnId()).isEmpty();
    assertThat(row(builder, notices)).isEqualTo(untouched);
  }

  @Test
  void onlyARowWithUnsavedLyricsGivesItsTitleForTheQuestion() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);
    assertThat(builder.unsavedHymnTitle(id)).isEmpty();
    assertThat(builder.unsavedHymnTitle(builder.add("hymn", Optional.empty()))).isEmpty();

    builder.editLyrics(id, "My line");
    assertThat(builder.unsavedHymnTitle(id)).contains("Amazing Grace");

    builder.addNewHymn(id, "Love Incarnate", "Love came down");
    assertThat(builder.unsavedHymnTitle(id)).contains("Love Incarnate");
  }

  @Test
  void aSaveSendsTheSharedHymnWithTheTypedBlocksAndTheVersionTheEditWasMadeFrom() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);
    builder.editLyrics(id, "My line\n\nMy other line");
    builder.matchHymns(
        List.of(
            new Hymn(
                "amazing",
                "Amazing Grace",
                "zh-Hant",
                List.of("Grace"),
                blocksOf("Their line"),
                Optional.empty(),
                Optional.empty(),
                "v2",
                Map.of("key", "G"))));

    HymnShareRequest save = builder.shareRequest(id, ShareKind.SAVE, "Peter");

    assertThat(save.row()).isEqualTo(id);
    assertThat(save.kind()).isEqualTo(ShareKind.SAVE);
    assertThat(save.versionSha()).contains("v1");
    assertThat(save.userName()).isEqualTo("Peter");
    assertThat(save.hymn().hymnId()).isEqualTo("amazing");
    assertThat(save.hymn().title()).isEqualTo("Amazing Grace");
    assertThat(save.hymn().language()).isEqualTo("zh-Hant");
    assertThat(save.hymn().aliases()).containsExactly("Grace");
    assertThat(save.hymn().extraFrontMatter()).containsExactly(Map.entry("key", "G"));
    assertThat(save.hymn().blocks()).isEqualTo(blocksOf("My line", "My other line"));
  }

  @Test
  void anAddSendsTheTypedHymnAndADeleteTheVersionTheRowShows() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);

    HymnShareRequest shown = builder.shareRequest(id, ShareKind.DELETE, "Peter");
    assertThat(shown.hymn().hymnId()).isEqualTo("amazing");
    assertThat(shown.versionSha()).contains("v1");

    builder.editLyrics(id, "My line");
    builder.matchHymns(List.of(amazing("v2", "Their line")));
    assertThat(builder.shareRequest(id, ShareKind.DELETE, "Peter").versionSha()).contains("v1");

    builder.addNewHymn(id, "Love Incarnate", "Love came down\n\nAt Christmas");
    HymnShareRequest add = builder.shareRequest(id, ShareKind.ADD, "Peter");
    assertThat(add.versionSha()).isEmpty();
    assertThat(add.hymn().title()).isEqualTo("Love Incarnate");
    assertThat(add.hymn().language()).isEqualTo("en");
    assertThat(add.hymn().aliases()).isEmpty();
    assertThat(add.hymn().blocks()).isEqualTo(blocksOf("Love came down", "At Christmas"));
    assertThatThrownBy(() -> builder.shareRequest(id, ShareKind.SAVE, "Peter"))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> builder.shareRequest(id, ShareKind.DELETE, "Peter"))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void aResultChangesItsRowAsTheActionWent() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);
    builder.editLyrics(id, "My line");
    HymnShareRequest save = builder.shareRequest(id, ShareKind.SAVE, "Peter");
    RowSnapshot edited = row(builder, id);

    assertThat(builder.applyShare(save, new ShareOutcome.Refused())).isTrue();
    assertThat(builder.applyShare(save, new ShareOutcome.Failed(PortFailure.Kind.ServerBusy)))
        .isTrue();
    assertThat(row(builder, id)).isEqualTo(edited);

    assertThat(builder.applyShare(save, new ShareOutcome.Saved("v2"))).isTrue();
    assertThat(row(builder, id).hymnEdit()).isEmpty();
    assertThat(row(builder, id).hymnCopy())
        .contains(new HymnCopy("Amazing Grace", blocksOf("My line")));

    HymnShareRequest delete = builder.shareRequest(id, ShareKind.DELETE, "Peter");
    RowSnapshot saved = row(builder, id);
    assertThat(builder.applyShare(delete, new ShareOutcome.Deleted())).isTrue();
    assertThat(row(builder, id)).isEqualTo(saved);
    builder.matchHymns(List.of());
    assertThat(builder.state(id, false).gone()).isTrue();

    builder.addNewHymn(id, "Love Incarnate", "Love came down");
    HymnShareRequest add = builder.shareRequest(id, ShareKind.ADD, "Peter");
    assertThat(builder.applyShare(add, new ShareOutcome.Added("love-incarnate", "s1"))).isTrue();
    assertThat(row(builder, id).hymnId()).contains("love-incarnate");
    assertThat(row(builder, id).hymnEdit()).isEmpty();
    assertThat(row(builder, id).hymnCopy())
        .contains(new HymnCopy("Love Incarnate", blocksOf("Love came down")));
  }

  @Test
  void aLateResultForARowThatIsGoneOrHoldsAnotherHymnTouchesNothing() {
    ServiceBuilder builder = amazingChosen();
    RowId id = idOf(builder, 3);
    builder.editLyrics(id, "My line");
    HymnShareRequest save = builder.shareRequest(id, ShareKind.SAVE, "Peter");
    builder.chooseHymn(id, hymn("other", "Other", "x"));
    builder.editLyrics(id, "Words for the other");
    List<RowSnapshot> before = builder.rows();

    assertThat(builder.applyShare(save, new ShareOutcome.Saved("v2"))).isFalse();
    assertThat(builder.rows()).isEqualTo(before);

    builder.addNewHymn(id, "Love Incarnate", "Love came down");
    HymnShareRequest add = builder.shareRequest(id, ShareKind.ADD, "Peter");
    builder.addNewHymn(id, "Love Incarnate", "Other words");
    before = builder.rows();
    assertThat(builder.applyShare(add, new ShareOutcome.Added("love-incarnate", "s1"))).isFalse();
    assertThat(builder.rows()).isEqualTo(before);

    builder.remove(id);
    before = builder.rows();
    assertThat(builder.applyShare(add, new ShareOutcome.Added("love-incarnate", "s1"))).isFalse();
    assertThat(builder.rows()).isEqualTo(before);
  }
}
