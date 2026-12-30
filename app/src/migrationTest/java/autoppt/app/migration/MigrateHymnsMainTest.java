package autoppt.app.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MigrateHymnsMainTest {

  @TempDir Path temp;

  private final ByteArrayOutputStream printed = new ByteArrayOutputStream();

  private Path archive;
  private Path database;
  private Path out;

  @BeforeEach
  void createInputs() throws IOException {
    archive = Files.createDirectory(temp.resolve("Sunday Service"));
    database = Files.createFile(temp.resolve("HymnDatabase.db"));
    out = temp.resolve("out");
  }

  @Test
  void stopsWhenTheArchiveIsMissing() throws IOException {
    Path missing = temp.resolve("no archive");

    int code = MigrateHymnsMain.run(missing, database, out, console());

    assertThat(code).isEqualTo(MigrateHymnsMain.STOPPED);
    assertThat(lines()).containsExactly("Nothing done: there is no archive folder at " + missing);
    assertThat(out).doesNotExist();
  }

  @Test
  void stopsWhenTheDatabaseIsMissing() throws IOException {
    Path missing = temp.resolve("no.db");

    int code = MigrateHymnsMain.run(archive, missing, out, console());

    assertThat(code).isEqualTo(MigrateHymnsMain.STOPPED);
    assertThat(lines()).containsExactly("Nothing done: there is no database file at " + missing);
    assertThat(out).doesNotExist();
  }

  @Test
  void stopsWhenTheOutputFolderIsNotEmpty() throws IOException {
    Files.createDirectory(out);
    Files.writeString(out.resolve("report.md"), "an earlier run");

    int code = MigrateHymnsMain.run(archive, database, out, console());

    assertThat(code).isEqualTo(MigrateHymnsMain.STOPPED);
    assertThat(lines()).containsExactly("Nothing done: the output folder is not empty: " + out);
    assertThat(names(out)).containsExactly("report.md");
    assertThat(out.resolve("report.md")).hasContent("an earlier run");
  }

  @Test
  void anEmptyArchiveWritesOnlyTheReport() throws IOException {
    int code = MigrateHymnsMain.run(archive, database, out, console());

    assertThat(code).isEqualTo(MigrateHymnsMain.DONE);
    assertThat(names(out)).containsExactly("report.md");
    assertThat(out.resolve("report.md")).isEmptyFile();
    assertThat(names(temp)).containsExactlyInAnyOrder("Sunday Service", "HymnDatabase.db", "out");
  }

  private PrintStream console() {
    return new PrintStream(printed, true, StandardCharsets.UTF_8);
  }

  private List<String> lines() {
    return printed.toString(StandardCharsets.UTF_8).lines().toList();
  }

  private static List<String> names(Path folder) throws IOException {
    try (Stream<Path> entries = Files.list(folder)) {
      return entries.map(path -> path.getFileName().toString()).sorted().toList();
    }
  }
}
