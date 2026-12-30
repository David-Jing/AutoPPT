package autoppt.app.migration;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/** Small SQLite files made by the migration's tests, so no binary file is committed. */
final class SqliteFiles {

  private SqliteFiles() {}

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
