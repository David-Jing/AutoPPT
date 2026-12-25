package autoppt.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.dates.ServiceDate;
import autoppt.core.fakes.FakeServiceStore;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.RowId;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * service.json (contract C9; functional-spec R4, R5, W5; security-design S3; NFR11). Added
 * 2026-12-25, u4-service-builder code-generation, Step 12. Written after the code, as the plan says
 * for this step.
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
  void anUnreadableFileIsKeptAsBadAndANewServiceStarts(String content) throws IOException {
    write(content);

    ServiceLoad loaded = store.load();

    assertThat(loaded).isEqualTo(ServiceLoad.recoveredFromBadFile());
    assertThat(location.serviceFile()).doesNotExist();
    assertThat(Files.readString(location.badServiceFile())).isEqualTo(content);
    assertThat(lines)
        .containsExactly("WARN service file unreadable file=service.json kept=service.json.bad");
  }

  @Test
  void aNewerUnreadableFileReplacesAnOlderBadFile() throws IOException {
    Files.writeString(location.badServiceFile(), "older");
    write("newer, also not JSON");

    store.load();

    assertThat(Files.readString(location.badServiceFile())).isEqualTo("newer, also not JSON");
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
