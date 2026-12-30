package autoppt.app.migration;

import autoppt.core.model.HymnBlock;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * The legacy {@code HymnDatabase.db}, a fallback for the hymns no PPT holds (FR8.5; functional-spec
 * M6). It is opened read only (security-design S7). Its table and column names are read from the
 * file itself: every table with a title column and a lyrics column gives its rows. When there is
 * none, or the file cannot be read, the report says so with what the file holds, and the run goes
 * on. Added 2026-12-29, u5-hymns-and-sharing code-generation, Step 20.
 */
final class LegacyDatabase {

  /** A hymn the database holds and no PPT does. */
  record DatabaseHymn(String title, List<HymnBlock> blocks) {}

  /**
   * The hymns to take from the database, the tables and columns they were read from, and what of
   * the database could not be read.
   */
  record Contents(List<DatabaseHymn> hymns, List<String> tablesRead, List<String> couldNotRead) {}

  private record Table(String name, List<String> columns) {}

  /** Column names, lower-cased and with only their letters kept. */
  private static final Set<String> TITLE_NAMES = Set.of("hymnname", "songname", "name");

  private static final Set<String> LYRICS_NAMES = Set.of("content", "text", "words", "body");

  private static final Pattern NOT_LETTERS = Pattern.compile("[^a-z]+");

  private LegacyDatabase() {}

  /**
   * The database's hymns whose title, compared as M1 compares it, is not among the PPT hymns' keys.
   * The same title with the same lyrics twice is one hymn.
   */
  static Contents read(Path database, Set<String> pptKeys) {
    String name = database.getFileName().toString();
    Set<DatabaseHymn> hymns = new LinkedHashSet<>();
    List<String> tablesRead = new ArrayList<>();
    List<String> couldNotRead = new ArrayList<>();
    String url = "jdbc:sqlite:" + database.toAbsolutePath().toUri().toASCIIString() + "?mode=ro";
    try (Connection connection = DriverManager.getConnection(url)) {
      List<Table> tables = tables(connection);
      for (Table table : tables) {
        Optional<String> title =
            column(table, c -> c.contains("title")).or(() -> column(table, TITLE_NAMES::contains));
        Optional<String> lyrics =
            column(table, c -> c.contains("lyric")).or(() -> column(table, LYRICS_NAMES::contains));
        if (title.isEmpty() || lyrics.isEmpty()) {
          continue;
        }
        tablesRead.add(table.name() + " (" + title.get() + ", " + lyrics.get() + ")");
        String query =
            "SELECT "
                + quoted(title.get())
                + ", "
                + quoted(lyrics.get())
                + " FROM "
                + quoted(table.name());
        try (Statement statement = connection.createStatement();
            ResultSet rows = statement.executeQuery(query)) {
          for (int row = 1; rows.next(); row++) {
            String where = name + ": table " + table.name() + ", row " + row;
            add(hymns, couldNotRead, where, rows.getString(1), rows.getString(2), pptKeys);
          }
        }
      }
      if (tablesRead.isEmpty()) {
        couldNotRead.add(
            name + ": no table with a title and lyrics was found. Tables: " + described(tables));
      }
    } catch (SQLException e) {
      couldNotRead.add(name + ": the database could not be read (" + e.getMessage() + ")");
    }
    return new Contents(List.copyOf(hymns), List.copyOf(tablesRead), List.copyOf(couldNotRead));
  }

  private static void add(
      Set<DatabaseHymn> hymns,
      List<String> couldNotRead,
      String where,
      String title,
      String lyrics,
      Set<String> pptKeys) {
    String key = title == null ? "" : HymnSlides.key(title);
    if (key.isEmpty()) {
      couldNotRead.add(where + " has no title");
    } else if (!pptKeys.contains(key)) {
      List<HymnBlock> blocks = HymnSlides.blocks(List.of(lyrics == null ? "" : lyrics));
      if (blocks.isEmpty()) {
        couldNotRead.add(where + " has no lyrics: " + TitleCase.of(title));
      } else {
        hymns.add(new DatabaseHymn(title.strip(), blocks));
      }
    }
  }

  private static List<Table> tables(Connection connection) throws SQLException {
    List<String> names = new ArrayList<>();
    try (Statement statement = connection.createStatement();
        ResultSet rows =
            statement.executeQuery(
                "SELECT name FROM sqlite_master WHERE type = 'table'"
                    + " AND substr(name, 1, 7) <> 'sqlite_' ORDER BY name")) {
      while (rows.next()) {
        names.add(rows.getString(1));
      }
    }
    List<Table> tables = new ArrayList<>();
    for (String name : names) {
      try (PreparedStatement statement =
          connection.prepareStatement("SELECT name FROM pragma_table_info(?)")) {
        statement.setString(1, name);
        try (ResultSet rows = statement.executeQuery()) {
          List<String> columns = new ArrayList<>();
          while (rows.next()) {
            columns.add(rows.getString(1));
          }
          tables.add(new Table(name, columns));
        }
      }
    }
    return tables;
  }

  private static Optional<String> column(Table table, Predicate<String> wanted) {
    return table.columns().stream()
        .filter(c -> wanted.test(NOT_LETTERS.matcher(c.toLowerCase(Locale.ROOT)).replaceAll("")))
        .findFirst();
  }

  /** An SQL identifier, quoted: the names come from the file, so they are never taken as SQL. */
  private static String quoted(String identifier) {
    return '"' + identifier.replace("\"", "\"\"") + '"';
  }

  private static String described(List<Table> tables) {
    if (tables.isEmpty()) {
      return "none";
    }
    return String.join(
        ", ",
        tables.stream()
            .map(table -> table.name() + " (" + String.join(", ", table.columns()) + ")")
            .toList());
  }
}
