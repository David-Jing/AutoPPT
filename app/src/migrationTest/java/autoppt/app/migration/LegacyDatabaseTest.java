package autoppt.app.migration;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.HymnBlock;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LegacyDatabaseTest {

  @TempDir Path temp;

  @Test
  void aHymnOnlyInTheDatabaseIsTakenWithItsBlocks() throws Exception {
    Path database =
        database(
            "CREATE TABLE hymns (id INTEGER PRIMARY KEY, title TEXT, lyrics TEXT)",
            "INSERT INTO hymns (title, lyrics) VALUES ('ROCK OF AGES',"
                + " '  Rock of ages,  ' || char(13, 10) || 'cleft for me' || char(13, 10, 13, 10)"
                + " || 'Let me hide')");

    LegacyDatabase.Contents contents = LegacyDatabase.read(database, Set.of());

    assertThat(contents.hymns())
        .containsExactly(
            new LegacyDatabase.DatabaseHymn(
                "ROCK OF AGES",
                List.of(block("Rock of ages,", "cleft for me"), block("Let me hide"))));
    assertThat(contents.tablesRead()).containsExactly("hymns (title, lyrics)");
    assertThat(contents.couldNotRead()).isEmpty();
  }

  @Test
  void aHymnThatAPptHoldsIsLeftOut() throws Exception {
    Path database =
        database(
            "CREATE TABLE Song (Song_Name TEXT, Lyric TEXT)",
            "INSERT INTO Song VALUES ('Amazing grace!', 'database words')",
            "INSERT INTO Song VALUES ('Rock of Ages', 'Rock of ages')",
            "INSERT INTO Song VALUES ('Rock of Ages', 'Rock of ages')");

    LegacyDatabase.Contents contents = LegacyDatabase.read(database, Set.of("amazinggrace"));

    assertThat(contents.hymns())
        .extracting(LegacyDatabase.DatabaseHymn::title)
        .containsExactly("Rock of Ages");
  }

  @Test
  void aRowWithoutATitleOrLyricsIsListed() throws Exception {
    Path database =
        database(
            "CREATE TABLE hymn (title TEXT, content TEXT)",
            "INSERT INTO hymn VALUES (NULL, 'words')",
            "INSERT INTO hymn VALUES ('BE STILL', NULL)");

    LegacyDatabase.Contents contents = LegacyDatabase.read(database, Set.of());

    assertThat(contents.hymns()).isEmpty();
    assertThat(contents.couldNotRead())
        .containsExactly(
            "HymnDatabase.db: table hymn, row 1 has no title",
            "HymnDatabase.db: table hymn, row 2 has no lyrics: Be Still");
  }

  @Test
  void aDatabaseWithoutAHymnTableSaysWhatItHolds() throws Exception {
    Path database = database("CREATE TABLE settings (key TEXT, value TEXT)");

    LegacyDatabase.Contents contents = LegacyDatabase.read(database, Set.of());

    assertThat(contents.hymns()).isEmpty();
    assertThat(contents.couldNotRead())
        .containsExactly(
            "HymnDatabase.db: no table with a title and lyrics was found."
                + " Tables: settings (key, value)");
  }

  @Test
  void aFileThatIsNotADatabaseIsListed() throws IOException {
    Path database = temp.resolve("HymnDatabase.db");
    Files.writeString(database, "not a database, only some text that is long enough to be read");

    LegacyDatabase.Contents contents = LegacyDatabase.read(database, Set.of());

    assertThat(contents.hymns()).isEmpty();
    assertThat(contents.couldNotRead()).hasSize(1);
    assertThat(contents.couldNotRead().get(0))
        .startsWith("HymnDatabase.db: the database could not be read (");
  }

  @Test
  void theDatabaseFileStaysAsItWas() throws Exception {
    Path database =
        database(
            "CREATE TABLE hymns (title TEXT, lyrics TEXT)",
            "INSERT INTO hymns VALUES ('BE STILL', 'Be still my soul')");
    byte[] bytes = Files.readAllBytes(database);
    FileTime changed = Files.getLastModifiedTime(database);

    LegacyDatabase.read(database, Set.of());

    assertThat(Files.readAllBytes(database)).isEqualTo(bytes);
    assertThat(Files.getLastModifiedTime(database)).isEqualTo(changed);
    try (Stream<Path> entries = Files.list(database.getParent())) {
      assertThat(entries).containsExactly(database);
    }
  }

  /** In a folder whose name needs escaping in the connection's address. */
  private Path database(String... statements) throws SQLException, IOException {
    Path folder = Files.createDirectories(temp.resolve("Old hymns #1 & 100% ?"));
    return SqliteFiles.create(folder.resolve("HymnDatabase.db"), statements);
  }

  private static HymnBlock block(String... lines) {
    return new HymnBlock(List.of(lines));
  }
}
