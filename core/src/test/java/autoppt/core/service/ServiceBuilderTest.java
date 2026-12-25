package autoppt.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.config.AppConfig;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.config.FontMap;
import autoppt.core.config.LayoutSettings;
import autoppt.core.config.Preset;
import autoppt.core.config.PresetRow;
import autoppt.core.config.SlideType;
import autoppt.core.model.RowId;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * The service and its rows (functional-spec W2, W3, R1 to R3, R10, R11; performance-design D2, D5).
 * Added 2026-12-25, u4-service-builder code-generation, Step 9.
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
    return new ConfigurationSnapshot(
        new AppConfig(List.of()),
        TYPES,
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

  @Test
  void eachRowIsNamedInTheListByItsTitleOrItsTypesName() {
    ServiceBuilder builder = builder();
    RowId reference = builder.add("call-to-worship", Optional.empty());
    builder.setTitle(reference, "Typed but never shown");
    RowId unnamed = builder.add("nameless", Optional.empty());

    List<String> names = builder.rows().stream().map(builder::rowName).toList();

    // The Opening Passage has no Title field, the announcements keep their default title, the
    // hymn has none chosen, a reference-titled passage shows its type's name, and a type with no
    // name shows its saved title, else "Unnamed slide".
    assertThat(names)
        .containsExactly(
            "Opening Passage",
            "Monthly Scripture",
            "Announcements",
            "Hymn: (none chosen)",
            "Lord's Prayer",
            "Call to Worship",
            "Unnamed slide");
    builder.setTitle(idOf(builder, 1), "  ");
    assertThat(builder.rowName(builder.rows().get(1))).isEqualTo("Bible Passage");
    builder.setTitle(unnamed, "Old header");
    assertThat(builder.rowName(builder.rows().get(6))).isEqualTo("Old header");
  }

  @Test
  void eachRowsSummaryIsItsPassageItsItemCountOrThePictureMark() {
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
}
