package autoppt.app.migration;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/** Small SQLite files made by the migration's tests, so no binary file is committed. */
final class SqliteFiles {

  /** The legacy database's one table, one row for each slide of a hymn. */
  static final String HYMN_TABLE =
      "CREATE TABLE Hymn(HymnName VARCHAR(255) NOT NULL, Version UNSIGNED TINYINT NOT NULL,"
          + " Number UNSIGNED TINYINT NOT NULL, End UNSIGNED TINYINT NOT NULL,"
          + " Lyrics TEXT NOT NULL, Comments VARCHAR(255),"
          + " PRIMARY KEY (HymnName, Version, Number))";

  private SqliteFiles() {}

  /** The statement that adds one slide of a hymn to {@link #HYMN_TABLE}. */
  static String slide(String name, int version, int number, int end, String lyrics) {
    return "INSERT INTO Hymn (HymnName, Version, Number, End, Lyrics) VALUES ('"
        + name.replace("'", "''")
        + "', "
        + version
        + ", "
        + number
        + ", "
        + end
        + ", '"
        + lyrics.replace("'", "''")
        + "')";
  }

  /** A database made by these statements. */
  static Path create(Path file, String... statements) throws SQLException {
    try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
        Statement statement = connection.createStatement()) {
      // Creates the file even when there are no statements.
      statement.execute("PRAGMA user_version = 1");
      for (String sql : statements) {
        statement.execute(sql);
      }
    }
    return file;
  }
}
