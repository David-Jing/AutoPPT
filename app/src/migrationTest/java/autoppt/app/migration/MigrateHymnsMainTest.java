package autoppt.app.migration;

import static autoppt.app.migration.PptxFiles.slide;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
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
  void createInputs() throws IOException, SQLException {
    archive = Files.createDirectory(temp.resolve("Sunday Service"));
    database =
        SqliteFiles.create(
            temp.resolve("HymnDatabase.db"), "CREATE TABLE hymns (title TEXT, lyrics TEXT)");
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
    assertThat(out.resolve("report.md")).content().contains("## Hymns\n\nNone.\n");
    assertThat(names(temp)).containsExactlyInAnyOrder("Sunday Service", "HymnDatabase.db", "out");
  }

  @Test
  void hiddenEntriesDoNotCountInTheOutputFolder() throws IOException {
    Files.createDirectory(out);
    Files.writeString(out.resolve(".DS_Store"), "Finder");

    int code = MigrateHymnsMain.run(archive, database, out, console());

    assertThat(code).isEqualTo(MigrateHymnsMain.DONE);
    assertThat(names(out)).containsExactly(".DS_Store", "report.md");
  }

  @Test
  void aSampleArchiveAndDatabaseGiveTheProposedFilesAndTheReport()
      throws IOException, SQLException {
    PptxFiles.write(
        archive.resolve("2024.6.2/Regular.pptx"),
        slide("AMAZING GRACE! (1/1)", "Old words"),
        slide("奇異恩典 (1/1)", "何等甘甜"));
    PptxFiles.write(
        archive.resolve("2024.7.7/Worship.pptx"),
        slide("Amazing Grace (1/2)", "Amazing grace,", "how sweet"),
        slide("BE STILL (1/1)", "Be still"),
        slide("Amazing Grace (2/2)", "Twas grace"));
    PptxFiles.write(archive.resolve("2024.7.14/Stream.pptx"), slide("NOT READ (1/1)", "x"));
    Files.writeString(archive.resolve("2024.7.7/Broken.pptx"), "not a PPT");
    Files.delete(database);
    SqliteFiles.create(
        database,
        "CREATE TABLE hymns (title TEXT, lyrics TEXT)",
        "INSERT INTO hymns VALUES ('amazing grace', 'Database words')",
        "INSERT INTO hymns VALUES ('BE STILL!', 'Be still')",
        "INSERT INTO hymns VALUES ('ROCK OF AGES', 'Rock of ages')");
    byte[] before = Files.readAllBytes(database);
    List<String> archiveBefore = tree(archive);

    int code = MigrateHymnsMain.run(archive, database, out, console());

    assertThat(code).isEqualTo(MigrateHymnsMain.DONE);
    List<String> files = names(out.resolve("hymns"));
    assertThat(files).hasSize(4).contains("amazing-grace.md", "be-still.md", "rock-of-ages.md");
    for (String file : files) {
      assertThat(Files.readString(out.resolve("hymns").resolve(file)))
          .startsWith(
              "---\nschemaVersion: 1\nid: \"" + file.substring(0, file.length() - 3) + "\"\n")
          .contains("\ntitle: ", "\nlanguage: ");
    }
    assertThat(out.resolve("hymns/amazing-grace.md"))
        .content()
        .contains("title: \"Amazing Grace\"", "- \"Amazing Grace!\"", "Amazing grace,\nhow sweet\n")
        .doesNotContain("Database words", "updated");
    assertThat(out.resolve("report.md"))
        .content()
        .contains(
            "- amazing-grace: Amazing Grace (2024.7.7)",
            "- rock-of-ages: Rock of Ages (database)",
            "- Amazing Grace (amazing-grace): AMAZING GRACE!; Amazing Grace",
            "- Amazing Grace (amazing-grace): 2024.6.2",
            "- 2024.7.7/Broken.pptx",
            "- 2024.7.14\n",
            "- 2024.7.7/Worship.pptx: Amazing Grace\n")
        .doesNotContain("Not Read", "BE STILL!");
    assertThat(lines())
        .contains(
            "Database: read table hymns (title, lyrics)",
            "Database: 1 hymn found in no PPT",
            "Written: 4 proposed hymn files and report.md in " + out);
    assertThat(Files.readAllBytes(database)).isEqualTo(before);
    assertThat(tree(archive)).isEqualTo(archiveBefore);
    assertThat(names(temp)).containsExactlyInAnyOrder("Sunday Service", "HymnDatabase.db", "out");
    assertThat(names(out)).containsExactly("hymns", "report.md");
  }

  /** Every file under the folder with when it was last changed. */
  private static List<String> tree(Path folder) throws IOException {
    try (Stream<Path> entries = Files.walk(folder)) {
      return entries
          .filter(Files::isRegularFile)
          .map(path -> path + " " + path.toFile().lastModified() + " " + path.toFile().length())
          .sorted()
          .toList();
    }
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
