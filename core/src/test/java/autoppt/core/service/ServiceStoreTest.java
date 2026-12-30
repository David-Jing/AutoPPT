package autoppt.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import autoppt.core.dates.ServiceDate;
import autoppt.core.fakes.FakeServiceStore;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.RowId;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * service.json (contract C9; functional-spec R4, R5, W5; security-design S3; NFR11). Added
 * 2026-12-25, u4-service-builder code-generation, Step 12. Written after the code, as the plan says
 * for this step. Changed 2026-12-25, u4-service-builder code-generation, review-01: the tests of a
 * file that cannot be read or is corrupt were written before the code.
 */
class ServiceStoreTest {

  @TempDir Path temp;
  private AppDataLocation location;
  private ServiceStore store;
  private final List<String> lines = new ArrayList<>();

  @BeforeEach
  void setUp() throws IOException {
    location = AppDataLocation.at(temp.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    store = new ServiceStore(location, files, (level, line) -> lines.add(level + " " + line));
  }

  private static ServiceSnapshot service(Map<String, Object> unknownKeys, RowSnapshot... rows) {
    LocalDate date = LocalDate.of(2026, 9, 27);
    return new ServiceSnapshot(
        new ServiceDate(date, date.plusWeeks(1), "September 27th, 2026"),
        List.of(rows),
        unknownKeys);
  }

  private void write(String content) throws IOException {
    Files.writeString(location.serviceFile(), content, StandardCharsets.UTF_8);
  }

  @Test
  void everyFieldOfEveryRowIsSavedAndReadBack() throws IOException {
    Map<String, Object> rowUnknown = new HashMap<>();
    rowUnknown.put("futureRowKey", List.of(1, 2));
    rowUnknown.put("settings", Map.of("futureSetting", "kept"));
    RowSnapshot full =
        new RowSnapshot(
            new RowId("r1"),
            "hymn",
            "Title \uD83D\uDE00",
            "John 3:16",
            Optional.of("amazing"),
            Optional.of(
                new HymnCopy(
                    "Amazing Grace",
                    List.of(
                        new HymnBlock(List.of("Amazing grace", "how sweet")),
                        new HymnBlock(List.of("I once was lost"))))),
            Optional.of(
                new LocalHymnEdit(
                    "Amazing grace\n\nnew line", Optional.of("abc"), Optional.empty())),
            List.of("Item one", "Item two\nline two"),
            "Body",
            "Thomas",
            Map.of("{Presider}", "Grace"),
            "Pastor Lee",
            rowUnknown);
    RowSnapshot plain = RowSnapshot.empty(new RowId("r2"), "bible-passage", "");
    Map<String, Object> topUnknown = new HashMap<>();
    topUnknown.put("future", "kept");
    topUnknown.put("nothing", null);
    ServiceSnapshot saved = service(topUnknown, full, plain);

    store.save(saved);
    ServiceLoad loaded = store.load();

    assertThat(loaded.recovered()).isFalse();
    ServiceSnapshot read = loaded.service().orElseThrow();
    assertThat(read.serviceDate()).isEqualTo(saved.serviceDate());
    assertThat(read.rows()).containsExactly(full, plain);
    assertThat(read.unknownKeys()).containsEntry("future", "kept").containsEntry("nothing", null);
    assertThat(Files.readString(location.serviceFile())).doesNotContain("schemaVersion");
  }

  @Test
  void withNoFileThereIsNoSavedService() throws IOException {
    assertThat(store.load()).isEqualTo(ServiceLoad.none());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"serviceDate\": \"2026-09-27\", \"rows\": [",
        "[1, 2]",
        "\"just text\"",
        "{\"serviceDate\": \"2026-09-27\", \"rows\": {\"id\": \"r1\"}}",
        "{\"serviceDate\": \"Sunday\", \"rows\": []}",
        "{\"rows\": []}",
        ""
      })
  void aCorruptFileIsDeletedAndANewServiceStarts(String content) throws IOException {
    write(content);

    ServiceLoad loaded = store.load();

    assertThat(loaded).isEqualTo(ServiceLoad.startedFresh());
    assertThat(location.serviceFile()).doesNotExist();
    assertThat(lines)
        .containsExactly("WARN service file unreadable file=service.json deleted=true");
  }

  @Test
  void aFileThatCannotBeReadIsDeletedAndANewServiceStarts() throws IOException {
    assumeTrue(posix());
    write("{\"serviceDate\": \"2026-09-27\", \"rows\": []}");
    Files.setPosixFilePermissions(location.serviceFile(), Set.of());
    // A root user reads it anyway.
    assumeFalse(Files.isReadable(location.serviceFile()));

    ServiceLoad loaded = store.load();

    assertThat(loaded).isEqualTo(ServiceLoad.startedFresh());
    assertThat(location.serviceFile()).doesNotExist();
    assertThat(lines)
        .containsExactly("WARN service file unreadable file=service.json deleted=true");
  }

  @Test
  void aFileThatCannotBeDeletedStartsANewServiceAndTheNextSaveOverwritesIt() throws IOException {
    assumeTrue(posix());
    write("not JSON");
    Set<PosixFilePermission> before = Files.getPosixFilePermissions(location.root());
    ServiceLoad loaded;
    try {
      // A file cannot be deleted from a folder that cannot be written.
      Files.setPosixFilePermissions(location.root(), PosixFilePermissions.fromString("r-x------"));
      // A root user writes it anyway.
      assumeFalse(Files.isWritable(location.root()));

      loaded = store.load();
    } finally {
      Files.setPosixFilePermissions(location.root(), before);
    }

    assertThat(loaded).isEqualTo(ServiceLoad.startedFresh());
    assertThat(location.serviceFile()).hasContent("not JSON");
    assertThat(lines)
        .containsExactly(
            "WARN service file not deleted file=service.json"
                + " class=java.nio.file.AccessDeniedException",
            "WARN service file unreadable file=service.json deleted=false");

    ServiceSnapshot next = service(Map.of());
    store.save(next);

    assertThat(store.load().service()).contains(next);
  }

  private static boolean posix() {
    return FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
  }

  @Test
  void aRowWithNoIdOrNoTypeIsDroppedAndLoggedByItsPlaceAndTheRestLoad() throws IOException {
    write(
        """
        {"serviceDate": "2026-09-27", "rows": [
          {"id": "r1", "type": "bible-passage", "settings": {"title": "Keep me"}},
          {"type": "hymn"},
          {"id": "r3"},
          "not a row",
          {"id": "  ", "type": "hymn"},
          {"id": "r6", "type": "doxology"}
        ]}
        """);

    ServiceSnapshot read = store.load().service().orElseThrow();

    assertThat(read.rows()).extracting(row -> row.id().value()).containsExactly("r1", "r6");
    assertThat(read.rows().getFirst().title()).isEqualTo("Keep me");
    assertThat(lines)
        .containsExactly(
            "WARN service row dropped file=service.json index=1",
            "WARN service row dropped file=service.json index=2",
            "WARN service row dropped file=service.json index=3",
            "WARN service row dropped file=service.json index=4");
  }

  @Test
  void keysThisAppDoesNotKnowAreWrittenBackAtEveryLevel() throws IOException {
    write(
        """
        {"serviceDate": "2026-09-27", "theme": {"nested": [true]},
         "rows": [{"id": "r1", "type": "hymn", "added": 7,
                   "settings": {"hymnId": "h", "localEdit": {"basedOnSha": "abc"}}}]}
        """);

    store.save(store.load().service().orElseThrow());

    String written = Files.readString(location.serviceFile());
    ServiceSnapshot again = store.load().service().orElseThrow();
    assertThat(written).contains("\"theme\"", "\"added\"", "\"localEdit\"", "\"basedOnSha\"");
    assertThat(again.unknownKeys()).containsKey("theme");
    assertThat(again.rows().getFirst().unknownKeys()).containsKeys("added", "settings");
    assertThat(again.rows().getFirst().hymnId()).contains("h");
  }

  @Test
  void settingsOfTheWrongKindReadAsEmpty() throws IOException {
    write(
        """
        {"serviceDate": "2026-09-27", "rows": [{"id": "r1", "type": "announcements",
          "settings": {"title": 12, "items": ["one", 2, null], "names": {"{A}": 3, "{B}": "Ben"},
                       "hymnCopy": "not an object"}}]}
        """);

    RowSnapshot row = store.load().service().orElseThrow().rows().getFirst();

    assertThat(row.title()).isEmpty();
    assertThat(row.items()).containsExactly("one");
    assertThat(row.names()).containsExactly(Map.entry("{B}", "Ben"));
    assertThat(row.hymnCopy()).isEmpty();
  }

  // Dropped values are logged by the row's place and the key, never the value. (Changed
  // 2026-12-26, u4-service-builder code-generation, review-02: these tests were written before the
  // code.)

  @Test
  void aNonTextItemIsDroppedAndLoggedByTheRowsPlaceAndKey() throws IOException {
    write(
        """
        {"serviceDate": "2026-09-27", "rows": [
          {"id": "r1", "type": "announcements"},
          {"id": "r2", "type": "announcements", "settings": {"items": ["a", 5]}}
        ]}
        """);

    ServiceSnapshot read = store.load().service().orElseThrow();

    assertThat(read.rows().get(1).items()).containsExactly("a");
    assertThat(lines)
        .containsExactly("WARN service value dropped file=service.json index=1 key=items");
  }

  @Test
  void droppedNamesAndHymnLinesAreLoggedOnceForEachKeyOfARow() throws IOException {
    write(
        """
        {"serviceDate": "2026-09-27", "rows": [{"id": "r1", "type": "hymn", "settings": {
          "names": {"{A}": 3, "{B}": "Ben", "{C}": true},
          "hymnCopy": {"title": "Hymn", "blocks": [["line", 7], [8]]}}}]}
        """);

    RowSnapshot row = store.load().service().orElseThrow().rows().getFirst();

    assertThat(row.names()).containsExactly(Map.entry("{B}", "Ben"));
    assertThat(row.hymnCopy())
        .contains(
            new HymnCopy(
                "Hymn", List.of(new HymnBlock(List.of("line")), new HymnBlock(List.of()))));
    assertThat(lines)
        .containsExactlyInAnyOrder(
            "WARN service value dropped file=service.json index=0 key=names",
            "WARN service value dropped file=service.json index=0 key=hymnCopy");
  }

  @ParameterizedTest
  @ValueSource(strings = {"\"UNIQUE-TEXT\"", "[\"UNIQUE-TEXT\"]", "7", "null"})
  void aSettingsValueThatIsNotAnObjectIsDroppedAndLogged(String settings) throws IOException {
    write(
        "{\"serviceDate\": \"2026-09-27\", \"rows\": [{\"id\": \"r1\", \"type\": \"hymn\","
            + " \"settings\": "
            + settings
            + "}]}");

    RowSnapshot row = store.load().service().orElseThrow().rows().getFirst();

    assertThat(row).isEqualTo(RowSnapshot.empty(new RowId("r1"), "hymn", ""));
    assertThat(lines)
        .containsExactly("WARN service value dropped file=service.json index=0 key=settings");
  }

  @Test
  void rowsWithOnlyExpectedValuesLogNothing() throws IOException {
    write(
        """
        {"serviceDate": "2026-09-27", "rows": [
          {"id": "r1", "type": "hymn"},
          {"id": "r2", "type": "hymn", "settings": {"title": "T", "items": ["a"],
            "names": {"{A}": "Ann"}, "hymnCopy": {"title": "H", "blocks": [["line"]]}}}
        ]}
        """);

    assertThat(store.load().service().orElseThrow().rows()).hasSize(2);
    assertThat(lines).isEmpty();
  }

  private void writeRowWithSettings(String settings) throws IOException {
    write(
        "{\"serviceDate\": \"2026-09-27\", \"rows\": [{\"id\": \"r1\", \"type\": \"hymn\","
            + " \"settings\": "
            + settings
            + "}]}");
  }

  // A value of the wrong type under any key the app knows is logged. (Changed 2026-12-26,
  // u4-service-builder code-generation, review-03: these tests were written before the code.)

  @ParameterizedTest
  @CsvSource({
    "title, 5",
    "passage, 3",
    "hymnId, {}",
    "text, []",
    "source, false",
    "speaker, true",
    "items, \"a\"",
    "names, \"x\"",
    "names, []",
    "hymnCopy, 5"
  })
  void aValueOfTheWrongTypeIsDroppedAndLoggedByItsKeyNeverTheValue(String key, String value)
      throws IOException {
    writeRowWithSettings("{\"" + key + "\": " + value + "}");

    RowSnapshot row = store.load().service().orElseThrow().rows().getFirst();

    assertThat(row).isEqualTo(RowSnapshot.empty(new RowId("r1"), "hymn", ""));
    assertThat(lines)
        .containsExactly("WARN service value dropped file=service.json index=0 key=" + key)
        .noneMatch(line -> line.contains(value));
  }

  // An object where a list belongs loads nothing from it, as R4 says. (Changed 2026-12-26,
  // u4-service-builder code-generation, review-03: its text values were loaded as items or
  // lines.)
  @Test
  void anObjectWhereAListBelongsLoadsNothingAndIsLogged() throws IOException {
    writeRowWithSettings("{\"items\": {\"a\": \"UNIQUE-TEXT\"}}");

    assertThat(store.load().service().orElseThrow().rows().getFirst().items()).isEmpty();
    assertThat(lines)
        .containsExactly("WARN service value dropped file=service.json index=0 key=items");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"blocks\": {\"a\": [\"UNIQUE-TEXT\"]}}",
        "{\"blocks\": [{\"a\": \"UNIQUE-TEXT\"}]}"
      })
  void anObjectWhereAHymnListBelongsLoadsNoLines(String hymnCopy) throws IOException {
    writeRowWithSettings("{\"hymnCopy\": " + hymnCopy + "}");

    HymnCopy copy = store.load().service().orElseThrow().rows().getFirst().hymnCopy().orElseThrow();
    assertThat(copy.blocks()).allSatisfy(block -> assertThat(block.lines()).isEmpty());
    assertThat(lines)
        .containsExactly("WARN service value dropped file=service.json index=0 key=hymnCopy");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"title\": 5, \"blocks\": []}",
        "{\"title\": \"H\", \"blocks\": \"UNIQUE-TEXT\"}",
        "{\"title\": \"H\", \"blocks\": [\"UNIQUE-TEXT\"]}",
        "{\"title\": \"H\", \"blocks\": [[\"line\"], 5]}"
      })
  void aWrongTypeInsideAHymnCopyIsLoggedOnceUnderHymnCopy(String hymnCopy) throws IOException {
    writeRowWithSettings("{\"hymnCopy\": " + hymnCopy + "}");

    assertThat(store.load().service().orElseThrow().rows()).hasSize(1);
    assertThat(lines)
        .containsExactly("WARN service value dropped file=service.json index=0 key=hymnCopy");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"title\": null, \"passage\": null, \"hymnId\": null, \"hymnCopy\": null,"
            + " \"items\": null, \"text\": null, \"source\": null, \"names\": null,"
            + " \"speaker\": null}",
        "{\"hymnCopy\": {\"title\": null, \"blocks\": null}}",
        "{\"hymnCopy\": {\"blocks\": [null]}}",
        "{\"hymnCopy\": {}}",
        "{}"
      })
  void aNullOrMissingValueUnderAKnownKeyLogsNothing(String settings) throws IOException {
    writeRowWithSettings(settings);

    assertThat(store.load().service().orElseThrow().rows()).hasSize(1);
    assertThat(lines).isEmpty();
  }

  @Test
  void aFileTheAppSavedLogsNothingWhenReadBack() throws IOException {
    HymnCopy copy =
        new HymnCopy(
            "Amazing Grace",
            List.of(new HymnBlock(List.of("Amazing grace")), new HymnBlock(List.of())));
    ServiceSnapshot saved =
        service(
            Map.of("future", "kept"),
            RowSnapshot.empty(new RowId("r1"), "bible-passage", ""),
            RowSnapshot.empty(new RowId("r2"), "bible-passage", "Reading").withPassage("John 3:16"),
            RowSnapshot.empty(new RowId("r3"), "hymn", "Hymn").withHymn("amazing", copy),
            RowSnapshot.empty(new RowId("r4"), "hymn", "")
                .withHymn("other", new HymnCopy("", List.of())),
            RowSnapshot.empty(new RowId("r5"), "announcements", "News")
                .withItems(List.of("", "Item two\nline two")),
            RowSnapshot.empty(new RowId("r6"), "quote", "Sayings")
                .withText("Body")
                .withSource("Thomas"),
            RowSnapshot.empty(new RowId("r7"), "schedule", "")
                .withNames(Map.of("{Presider}", "Grace")),
            RowSnapshot.empty(new RowId("r8"), "sermon", "Sermon").withSpeaker("Pastor Lee"));

    store.save(saved);
    ServiceSnapshot read = store.load().service().orElseThrow();

    assertThat(read.rows()).containsExactlyElementsOf(saved.rows());
    assertThat(lines).isEmpty();
  }

  @Test
  void aDroppedRowLogsOnlyTheRowLineWhateverItsValues() throws IOException {
    write(
        """
        {"serviceDate": "2026-09-27", "rows": [
          {"id": "r1", "settings": "not an object"},
          {"type": "hymn", "settings": {"items": [5], "names": {"{A}": 3}}}
        ]}
        """);

    assertThat(store.load().service().orElseThrow().rows()).isEmpty();
    assertThat(lines)
        .containsExactly(
            "WARN service row dropped file=service.json index=0",
            "WARN service row dropped file=service.json index=1");
  }

  @Test
  void aFailedWriteIsReportedAndLeavesNoTemporaryFile() throws IOException {
    // A folder with a file in it where service.json goes: the rename over it fails.
    Files.createDirectories(location.serviceFile());
    Files.writeString(location.serviceFile().resolve("inside"), "x");

    assertThatThrownBy(() -> store.save(service(Map.of()))).isInstanceOf(IOException.class);

    assertThat(location.serviceFile().resolve("inside")).hasContent("x");
    try (var listed = Files.list(location.root())) {
      assertThat(listed.map(p -> p.getFileName().toString()))
          .noneMatch(name -> name.startsWith(PrivateFiles.TEMP_PREFIX));
    }
  }

  // A hymn row's local edit. (Added 2026-12-29, u5-hymns-and-sharing code-generation, Step 3:
  // written after the code, as the plan says for this step.)

  private static LocalHymnEdit sharedEdit(String lyrics) {
    return new LocalHymnEdit(lyrics, Optional.of("sha-1"), Optional.empty());
  }

  @Test
  void anEditOfASharedHymnAndANewHymnAreSavedAndReadBack() throws IOException {
    RowSnapshot shared =
        RowSnapshot.empty(new RowId("r1"), "hymn", "")
            .withHymn("amazing", new HymnCopy("Amazing Grace", List.of()))
            .withHymnEdit(Optional.of(sharedEdit("  typed \n\n\nmore\n")));
    RowSnapshot added =
        RowSnapshot.empty(new RowId("r2"), "hymn", "")
            .withHymnEdit(
                Optional.of(new LocalHymnEdit("", Optional.empty(), Optional.of("A New Song"))));

    store.save(service(Map.of(), shared, added));
    ServiceSnapshot read = store.load().service().orElseThrow();

    assertThat(read.rows()).containsExactly(shared, added);
    var rows = new ObjectMapper().readTree(Files.readString(location.serviceFile())).get("rows");
    assertThat(rows.get(0).get("settings").get("hymnEdit").properties())
        .extracting(Map.Entry::getKey)
        .containsExactly("lyrics", "basedOnSha");
    assertThat(rows.get(1).get("settings").get("hymnEdit").properties())
        .extracting(Map.Entry::getKey)
        .containsExactly("lyrics", "title");
    assertThat(lines).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "5",
        "\"UNIQUE-TEXT\"",
        "[\"UNIQUE-TEXT\"]",
        "{}",
        "{\"basedOnSha\": \"UNIQUE-TEXT\"}",
        "{\"lyrics\": 5, \"basedOnSha\": \"UNIQUE-TEXT\"}",
        "{\"lyrics\": \"UNIQUE-TEXT\"}",
        "{\"lyrics\": \"UNIQUE-TEXT\", \"basedOnSha\": 5}",
        "{\"lyrics\": \"UNIQUE-TEXT\", \"title\": []}"
      })
  void aMalformedEditIsDroppedAndLoggedByTheRowsPlaceAndKey(String edit) throws IOException {
    writeRowWithSettings("{\"hymnEdit\": " + edit + "}");

    RowSnapshot row = store.load().service().orElseThrow().rows().getFirst();

    assertThat(row).isEqualTo(RowSnapshot.empty(new RowId("r1"), "hymn", ""));
    assertThat(lines)
        .containsExactly("WARN service value dropped file=service.json index=0 key=hymnEdit");
  }

  @ParameterizedTest
  @ValueSource(strings = {"\"UNIQUE-TITLE\"", "7"})
  void aTitleBesideAVersionIsDroppedAndTheTypedLyricsStay(String title) throws IOException {
    writeRowWithSettings(
        "{\"hymnEdit\": {\"lyrics\": \"typed\", \"basedOnSha\": \"sha-1\", \"title\": "
            + title
            + "}}");

    RowSnapshot row = store.load().service().orElseThrow().rows().getFirst();

    assertThat(row.hymnEdit()).contains(sharedEdit("typed"));
    assertThat(lines)
        .containsExactly("WARN service value dropped file=service.json index=0 key=hymnEdit");
  }

  @Test
  void keysInsideAnEditThatTheAppDoesNotKnowAreNotKept() throws IOException {
    writeRowWithSettings(
        "{\"hymnEdit\": {\"lyrics\": \"typed\", \"basedOnSha\": \"sha-1\", \"odd\": 1}}");

    store.save(store.load().service().orElseThrow());

    assertThat(Files.readString(location.serviceFile())).doesNotContain("odd");
    assertThat(store.load().service().orElseThrow().rows().getFirst().hymnEdit())
        .contains(sharedEdit("typed"));
  }

  @Test
  void aRowSavedWithNoEditReadsAsBeforeAndGainsNoEditKey() throws IOException {
    writeRowWithSettings(
        "{\"hymnId\": \"amazing\", \"hymnCopy\": {\"title\": \"H\", \"blocks\": [[\"line\"]]},"
            + " \"hymnEdit\": null}");

    ServiceSnapshot read = store.load().service().orElseThrow();
    store.save(read);

    assertThat(read.rows())
        .containsExactly(
            RowSnapshot.empty(new RowId("r1"), "hymn", "")
                .withHymn("amazing", new HymnCopy("H", List.of(new HymnBlock(List.of("line"))))));
    assertThat(Files.readString(location.serviceFile())).doesNotContain("hymnEdit");
    assertThat(lines).isEmpty();
  }

  @Test
  void everyOtherChangeToARowKeepsItsEdit() {
    Optional<LocalHymnEdit> edit = Optional.of(sharedEdit("typed"));
    RowSnapshot row = RowSnapshot.empty(new RowId("r1"), "hymn", "").withHymnEdit(edit);

    assertThat(
            List.of(
                row.withTitle("t"),
                row.withPassage("p"),
                row.withHymn("h", new HymnCopy("H", List.of())),
                row.withItems(List.of("i")),
                row.withText("x"),
                row.withSource("s"),
                row.withNames(Map.of("{A}", "Ann")),
                row.withSpeaker("Lee")))
        .allSatisfy(changed -> assertThat(changed.hymnEdit()).isEqualTo(edit));
    assertThat(row.withHymnEdit(Optional.empty()).hymnEdit()).isEmpty();
  }

  @Test
  void theFakeStoreKeepsEachSaveAndCanFail() throws IOException {
    FakeServiceStore fake = new FakeServiceStore();
    ServiceSnapshot one = service(Map.of());

    fake.save(one);
    fake.savesFail(true);

    assertThatThrownBy(() -> fake.save(one)).isInstanceOf(IOException.class);
    assertThat(fake.saved()).containsExactly(one);
    assertThat(fake.loading(ServiceLoad.loaded(one)).load().service()).contains(one);
  }
}
