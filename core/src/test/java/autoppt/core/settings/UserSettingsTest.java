package autoppt.core.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.testing.U2;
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
    assertThat(Files.readString(location.settingsFile())).contains("\"schemaVersion\" : 1");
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

  @Test
  void tooNewFileIsNeverOverwritten() throws IOException {
    Files.writeString(location.settingsFile(), "{\"schemaVersion\":2,\"userName\":\"Old\"}");

    assertThatThrownBy(() -> settings.saveName("Grace")).isInstanceOf(IOException.class);
    assertThat(Files.readString(location.settingsFile())).contains("\"schemaVersion\":2");
    assertThat(settings.name()).isEmpty();
  }
}
