package autoppt.core.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.testing.U2;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@U2
class UserSettingsTest {

  @TempDir Path temp;
  private AppDataLocation location;
  private UserSettings settings;

  @BeforeEach
  void setUp() throws IOException {
    location = AppDataLocation.at(temp.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    settings = new UserSettings(location, files);
  }

  @Test
  void savesFromTwoThreadsAtOnceLoseNeitherChange() throws Exception {
    // Added 2026-12-25 after the code-generation review: two saves on different threads can
    // overlap. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: the
    // name is saved in place of the removed name suggestions; each thread reads its own value back
    // after each save, so a save that wrote over the other's with older content shows. Each read
    // holds the lock a save holds, so no file is read while another thread replaces it, which
    // Windows can refuse.
    int rounds = 25;
    java.util.List<String> lost = new java.util.concurrent.CopyOnWriteArrayList<>();
    Thread names =
        Thread.ofVirtual()
            .start(
                () -> {
                  for (int i = 0; i < rounds; i++) {
                    try {
                      settings.saveName("Name" + i);
                      synchronized (settings) {
                        if (!settings.name().equals(java.util.Optional.of("Name" + i))) {
                          lost.add("name " + i);
                        }
                      }
                    } catch (IOException e) {
                      throw new java.io.UncheckedIOException(e);
                    }
                  }
                });
    Thread bounds =
        Thread.ofVirtual()
            .start(
                () -> {
                  for (int i = 0; i < rounds; i++) {
                    try {
                      var place = new UserSettings.WindowBounds(i, i, 900, 600);
                      settings.saveWindowBounds(place);
                      settings.saveDeleteLastWeeks(i % 2 == 0);
                      synchronized (settings) {
                        if (!settings.windowBounds().equals(java.util.Optional.of(place))
                            || settings.deleteLastWeeks() != (i % 2 == 0)) {
                          lost.add("window " + i);
                        }
                      }
                    } catch (IOException e) {
                      throw new java.io.UncheckedIOException(e);
                    }
                  }
                });
    names.join();
    bounds.join();

    assertThat(lost).isEmpty();
    assertThat(settings.name()).contains("Name" + (rounds - 1));
    assertThat(settings.windowBounds())
        .contains(new UserSettings.WindowBounds(rounds - 1, rounds - 1, 900, 600));
    // The last round (24) saves the option on.
    assertThat(settings.deleteLastWeeks()).isTrue();
  }

  @Test
  void noFileMeansNoName() {
    assertThat(settings.name()).isEmpty();
  }

  @Test
  void savedNameIsTrimmedAndReadBack() throws IOException {
    settings.saveName("  Grace ");

    assertThat(settings.name()).contains("Grace");
    assertThat(savedFile().has("schemaVersion")).isFalse();
  }

  @Test
  void blankNameIsRefused() {
    assertThatThrownBy(() -> settings.saveName("   ")).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void otherSettingsInTheFileAreKept() throws IOException {
    Files.writeString(location.settingsFile(), "{\"schemaVersion\":1,\"theme\":\"dark\"}");

    settings.saveName("Grace");

    assertThat(Files.readString(location.settingsFile())).contains("\"theme\" : \"dark\"");
  }

  private JsonNode savedFile() throws IOException {
    return new ObjectMapper().readTree(Files.readString(location.settingsFile()));
  }

  @Test
  void everySaveKeepsNestedKeysThisAppDoesNotKnowUnchanged() throws IOException {
    String written =
        "{\"schemaVersion\":1,\"userName\":\"Old\",\"deleteLastWeeks\":false,"
            + "\"windowBounds\":{\"x\":10,\"y\":20,\"width\":800,\"height\":600},"
            + "\"nameSuggestions\":[\"Grace\",\"Ben\"],\"futureField\":null}";
    Files.writeString(location.settingsFile(), written);
    JsonNode before = new ObjectMapper().readTree(written);

    settings.saveName("Grace");
    settings.saveName("Ben");

    JsonNode after = savedFile();
    assertThat(after.get("userName").asText()).isEqualTo("Ben");
    for (String key : new String[] {"deleteLastWeeks", "windowBounds", "nameSuggestions"}) {
      assertThat(after.get(key)).isEqualTo(before.get(key));
    }
    assertThat(after.has("futureField")).isTrue();
    assertThat(after.get("futureField").isNull()).isTrue();
  }

  // U4's settings (functional-spec R25, W5 step 4, W9; contract C9; Changed 2026-12-25,
  // u4-service-builder code-generation, Step 5). The name suggestions (R27) are removed (Changed
  // 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8).

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8. */
  @Test
  void theNameSuggestionsAnEarlierBuildSavedAreKeptUnchangedAsAnUnknownKey() throws IOException {
    String written = "{\"userName\":\"Grace\",\"nameSuggestions\":[\"Peter\",\" ruth \",\"\"]}";
    Files.writeString(location.settingsFile(), written);
    JsonNode before = new ObjectMapper().readTree(written).get("nameSuggestions");

    assertThat(settings.name()).contains("Grace");
    settings.saveTheme(UserSettings.Theme.DARK);
    settings.saveWindowBounds(new UserSettings.WindowBounds(0, 0, 900, 600));

    assertThat(savedFile().get("nameSuggestions")).isEqualTo(before);
    assertThat(settings.theme()).isEqualTo(UserSettings.Theme.DARK);
  }

  @Test
  void withNoFileEachSettingHasItsDefault() {
    assertThat(settings.theme()).isEqualTo(UserSettings.Theme.LIGHT);
    assertThat(settings.deleteLastWeeks()).isTrue();
    assertThat(settings.windowBounds()).isEmpty();
  }

  @Test
  void eachSettingIsSavedAndReadBack() throws IOException {
    settings.saveTheme(UserSettings.Theme.DARK);
    settings.saveDeleteLastWeeks(false);
    settings.saveWindowBounds(new UserSettings.WindowBounds(-20, 40, 1100, 700));

    assertThat(settings.theme()).isEqualTo(UserSettings.Theme.DARK);
    assertThat(settings.deleteLastWeeks()).isFalse();
    assertThat(settings.windowBounds()).contains(new UserSettings.WindowBounds(-20, 40, 1100, 700));
    assertThat(savedFile().get("theme").asText()).isEqualTo("dark");
    assertThat(savedFile().get("windowBounds").get("width").asInt()).isEqualTo(1100);

    settings.saveTheme(UserSettings.Theme.LIGHT);
    settings.saveDeleteLastWeeks(true);
    assertThat(settings.theme()).isEqualTo(UserSettings.Theme.LIGHT);
    assertThat(settings.deleteLastWeeks()).isTrue();
  }

  @Test
  void aValueThatIsNotOneTheAppKnowsReadsAsTheDefault() throws IOException {
    Files.writeString(
        location.settingsFile(),
        "{\"theme\":\"blue\",\"deleteLastWeeks\":\"no\","
            + "\"windowBounds\":{\"x\":1,\"y\":2,\"width\":0,\"height\":600}}");

    assertThat(settings.theme()).isEqualTo(UserSettings.Theme.LIGHT);
    assertThat(settings.deleteLastWeeks()).isTrue();
    assertThat(settings.windowBounds()).isEmpty();

    Files.writeString(location.settingsFile(), "{\"windowBounds\":{\"x\":1,\"y\":2,\"width\":9}}");
    assertThat(settings.windowBounds()).isEmpty();
  }

  @Test
  void eachSaveKeepsTheOtherSettingsAndUnknownKeys() throws IOException {
    Files.writeString(location.settingsFile(), "{\"userName\":\"Grace\",\"futureField\":[1,2]}");

    settings.saveTheme(UserSettings.Theme.DARK);
    settings.saveDeleteLastWeeks(false);
    settings.saveWindowBounds(new UserSettings.WindowBounds(0, 0, 900, 600));

    assertThat(settings.name()).contains("Grace");
    assertThat(settings.theme()).isEqualTo(UserSettings.Theme.DARK);
    assertThat(settings.deleteLastWeeks()).isFalse();
    assertThat(settings.windowBounds()).contains(new UserSettings.WindowBounds(0, 0, 900, 600));
    assertThat(savedFile().get("futureField").toString()).isEqualTo("[1,2]");
  }

  @Test
  void aWindowWithNoSizeIsRefused() {
    assertThatThrownBy(() -> new UserSettings.WindowBounds(0, 0, 0, 600))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aVersionNumberAnOlderAppWroteIsKeptAndAnUnreadableFileKeepsNothing() throws IOException {
    Files.writeString(location.settingsFile(), "{\"schemaVersion\":2,\"theme\":\"dark\"}");
    settings.saveName("Grace");
    assertThat(savedFile().get("schemaVersion").asInt()).isEqualTo(2);
    assertThat(savedFile().get("theme").asText()).isEqualTo("dark");

    Files.writeString(location.settingsFile(), "{\"theme\":\"dark\", not json");
    settings.saveName("Grace");
    assertThat(savedFile().has("theme")).isFalse();
    assertThat(settings.name()).contains("Grace");
  }
}
