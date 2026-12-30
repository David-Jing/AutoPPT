package autoppt.app.migration;

import static autoppt.app.migration.SqliteFiles.HYMN_TABLE;
import static autoppt.app.migration.SqliteFiles.slide;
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

/** Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 1. */
class LegacyDatabaseTest {

  @TempDir Path temp;

  @Test
  void aHymnIsItsSlidesInNumberOrderOneBlockEach() throws Exception {
    Path database =
        database(
            HYMN_TABLE,
            slide("ROCK OF AGES", 1, 3, 4, "Third slide"),
            slide("ROCK OF AGES", 1, 1, 4, "  Rock of ages,  \r\ncleft for me\r\n\r\nfor me\r\n"),
            slide("ROCK OF AGES", 1, 4, 4, " \r\n "),
            slide("ROCK OF AGES", 1, 2, 4, "Let me hide"));

    LegacyDatabase.Contents contents = LegacyDatabase.read(database, Set.of());

    assertThat(contents.hymns())
        .containsExactly(
            new LegacyDatabase.DatabaseHymn(
                "ROCK OF AGES",
                List.of(
                    block("Rock of ages,", "cleft for me", "for me"),
                    block("Let me hide"),
                    block("Third slide"))));
    assertThat(contents.hymnsRead()).hasValue(1);
    assertThat(contents.couldNotRead()).isEmpty();
  }

  @Test
  void aNameWithTwoVersionsTakesTheHighest() throws Exception {
    Path database =
        database(
            HYMN_TABLE,
            slide("BE STILL", 2, 1, 1, "New words"),
            slide("BE STILL", 1, 1, 2, "Old words"),
            slide("BE STILL", 1, 2, 2, "More old words"),
            slide("ROCK OF AGES", 1, 1, 1, "Rock of ages"));

    LegacyDatabase.Contents contents = LegacyDatabase.read(database, Set.of());

    assertThat(contents.hymns())
        .containsExactly(
            new LegacyDatabase.DatabaseHymn("BE STILL", List.of(block("New words"))),
            new LegacyDatabase.DatabaseHymn("ROCK OF AGES", List.of(block("Rock of ages"))));
    assertThat(contents.hymnsRead()).hasValue(2);
  }

  @Test
  void aHymnThatAPptHoldsIsLeftOut() throws Exception {
    Path database =
        database(
            HYMN_TABLE,
            slide("AMAZING GRACE!", 1, 1, 1, "database words"),
            slide("ROCK OF AGES", 1, 1, 1, "Rock of ages"));

    LegacyDatabase.Contents contents = LegacyDatabase.read(database, Set.of("amazinggrace"));

    assertThat(contents.hymns())
        .extracting(LegacyDatabase.DatabaseHymn::title)
        .containsExactly("ROCK OF AGES");
    assertThat(contents.hymnsRead()).hasValue(2);
  }

  @Test
  void aNameWithNoTitleOrNoLyricsIsListed() throws Exception {
    Path database =
        database(
            HYMN_TABLE,
            slide("...", 1, 1, 1, "words"),
            slide("BE STILL", 1, 1, 2, ""),
            slide("BE STILL", 1, 2, 2, "  "));

    LegacyDatabase.Contents contents = LegacyDatabase.read(database, Set.of());

    assertThat(contents.hymns()).isEmpty();
    assertThat(contents.couldNotRead())
        .containsExactly(
            "HymnDatabase.db: table Hymn, a hymn with no title",
            "HymnDatabase.db: table Hymn, no lyrics: Be Still");
  }

  @Test
  void aDatabaseWithoutTheHymnTableSaysWhatItHolds() throws Exception {
    Path database = database("CREATE TABLE settings (key TEXT, value TEXT)");

    LegacyDatabase.Contents contents = LegacyDatabase.read(database, Set.of());

    assertThat(contents.hymns()).isEmpty();
    assertThat(contents.hymnsRead()).isEmpty();
    assertThat(contents.couldNotRead())
        .containsExactly(
            "HymnDatabase.db: no table Hymn with the columns HymnName, Version, Number and Lyrics"
                + " was found. Tables: settings (key, value)");
  }

  @Test
  void aHymnTableWithoutOneOfTheColumnsSaysWhatItHolds() throws Exception {
    Path database = database("CREATE TABLE Hymn (HymnName TEXT, Lyrics TEXT)");

    LegacyDatabase.Contents contents = LegacyDatabase.read(database, Set.of());

    assertThat(contents.hymnsRead()).isEmpty();
    assertThat(contents.couldNotRead())
        .containsExactly(
            "HymnDatabase.db: no table Hymn with the columns HymnName, Version, Number and Lyrics"
                + " was found. Tables: Hymn (HymnName, Lyrics)");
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
    Path database = database(HYMN_TABLE, slide("BE STILL", 1, 1, 1, "Be still my soul"));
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
