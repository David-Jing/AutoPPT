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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * The legacy {@code HymnDatabase.db}, a fallback for the hymns no PPT holds (FR8.5; functional-spec
 * M6). It is opened read only (security-design S7). Its table {@code Hymn} has one row for each
 * slide of a hymn: {@code HymnName}, {@code Version}, {@code Number} (the slide) and {@code
 * Lyrics}. A hymn is a name's slides from its highest version, in slide order, one block each. When
 * the file has no such table, or cannot be read, the report says so with what the file holds, and
 * the run goes on. Added 2026-12-29, u5-hymns-and-sharing code-generation, Step 20; changed
 * 2026-12-30, Step 22 feedback 1: the database's real layout.
 */
final class LegacyDatabase {

  /** A hymn the database holds and no PPT does. */
  record DatabaseHymn(String title, List<HymnBlock> blocks) {}

  /**
   * The hymns to take from the database, how many names its table holds (absent when the table was
   * not read), and what of the database could not be read.
   */
  record Contents(List<DatabaseHymn> hymns, OptionalInt hymnsRead, List<String> couldNotRead) {}

  private record Table(String name, List<String> columns) {}

  private static final String TABLE = "Hymn";

  private static final List<String> COLUMNS = List.of("hymnname", "version", "number", "lyrics");

  /** Each name's slides from its highest version, in slide order. */
  private static final String SLIDES =
      "SELECT HymnName, Lyrics FROM Hymn AS slide WHERE Version ="
          + " (SELECT max(Version) FROM Hymn WHERE HymnName IS slide.HymnName)"
          + " ORDER BY HymnName, Number";

  private LegacyDatabase() {}

  /** The database's hymns whose title, compared as M1 compares it, is not among the PPT hymns'. */
  static Contents read(Path database, Set<String> pptKeys) {
    String name = database.getFileName().toString();
    List<DatabaseHymn> hymns = new ArrayList<>();
    OptionalInt hymnsRead = OptionalInt.empty();
    List<String> couldNotRead = new ArrayList<>();
    String url = "jdbc:sqlite:" + database.toAbsolutePath().toUri().toASCIIString() + "?mode=ro";
    try (Connection connection = DriverManager.getConnection(url)) {
      List<Table> tables = tables(connection);
      if (tables.stream().anyMatch(LegacyDatabase::holdsHymns)) {
        Map<String, List<String>> slides = slides(connection);
        hymnsRead = OptionalInt.of(slides.size());
        String where = name + ": table " + TABLE;
        slides.forEach((title, texts) -> add(hymns, couldNotRead, where, title, texts, pptKeys));
      } else {
        couldNotRead.add(
            name
                + ": no table Hymn with the columns HymnName, Version, Number and Lyrics was found."
                + " Tables: "
                + described(tables));
      }
    } catch (SQLException e) {
      couldNotRead.add(name + ": the database could not be read (" + e.getMessage() + ")");
    }
    return new Contents(List.copyOf(hymns), hymnsRead, List.copyOf(couldNotRead));
  }

  private static boolean holdsHymns(Table table) {
    return table.name().equalsIgnoreCase(TABLE)
        && table.columns().stream()
            .map(column -> column.toLowerCase(Locale.ROOT))
            .toList()
            .containsAll(COLUMNS);
  }

  /** The slide texts of each name, in the names' order. */
  private static Map<String, List<String>> slides(Connection connection) throws SQLException {
    Map<String, List<String>> slides = new LinkedHashMap<>();
    try (Statement statement = connection.createStatement();
        ResultSet rows = statement.executeQuery(SLIDES)) {
      while (rows.next()) {
        slides
            .computeIfAbsent(rows.getString(1), title -> new ArrayList<>())
            .add(rows.getString(2));
      }
    }
    return slides;
  }

  private static void add(
      List<DatabaseHymn> hymns,
      List<String> couldNotRead,
      String where,
      String title,
      List<String> slides,
      Set<String> pptKeys) {
    String key = title == null ? "" : HymnSlides.key(title);
    if (key.isEmpty()) {
      couldNotRead.add(where + ", a hymn with no title");
    } else if (!pptKeys.contains(key)) {
      List<HymnBlock> blocks =
          slides.stream().map(LegacyDatabase::block).flatMap(Optional::stream).toList();
      if (blocks.isEmpty()) {
        couldNotRead.add(where + ", no lyrics: " + TitleCase.of(title));
      } else {
        hymns.add(new DatabaseHymn(title.strip(), blocks));
      }
    }
  }

  /**
   * One slide's text as one block, its lines trimmed as a PPT slide's are and any empty line
   * dropped; nothing when the text shows nothing.
   */
  private static Optional<HymnBlock> block(String text) {
    List<String> lines =
        HymnSlides.blocks(List.of(text == null ? "" : text)).stream()
            .flatMap(block -> block.lines().stream())
            .toList();
    return lines.isEmpty() ? Optional.empty() : Optional.of(new HymnBlock(lines));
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
