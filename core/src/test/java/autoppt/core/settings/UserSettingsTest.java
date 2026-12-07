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
