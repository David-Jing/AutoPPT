package autoppt.app.migration;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The one-time hymn migration, the developer's command that builds proposed hymn files from the
 * past PPTs and the legacy database (FR8; functional-spec W9). Only the Gradle task {@code
 * migrateHymns} runs it; the app operators get never does. It reads no secret, makes no network
 * call and writes only into the output folder (security-design S7). Added 2026-12-30,
 * u5-hymns-and-sharing code-generation, Step 18.
 */
public final class MigrateHymnsMain {

  static final int DONE = 0;

  static final int STOPPED = 1;

  private MigrateHymnsMain() {}

  public static void main(String[] args) throws IOException {
    String archive = System.getProperty("autoppt.migration.archive");
    String database = System.getProperty("autoppt.migration.database");
    String out = System.getProperty("autoppt.migration.out");
    if (archive == null || database == null || out == null) {
      System.out.println("Nothing done: give -Parchive=, -Pdatabase= and -Pout=.");
      System.exit(STOPPED);
    }
    System.exit(run(Path.of(archive), Path.of(database), Path.of(out), System.out));
  }

  /**
   * One run; returns the exit code. It stops before reading anything, with one line, when the
   * archive or the database is missing or the output folder holds anything (W9 step 2), so one run
   * never mixes with the files of an earlier one.
   */
  static int run(Path archive, Path database, Path out, PrintStream console) throws IOException {
    if (!Files.isDirectory(archive)) {
      return stop(console, "there is no archive folder at " + archive);
    }
    if (!Files.isRegularFile(database)) {
      return stop(console, "there is no database file at " + database);
    }
    if (Files.exists(out) && !isEmptyFolder(out)) {
      return stop(console, "the output folder is not empty: " + out);
    }
    Files.createDirectories(out);
    ArchiveReader.Archive found = ArchiveReader.read(archive, console);
    LegacyDatabase.Contents legacy =
        LegacyDatabase.read(
            database,
            found.hymns().stream()
                .map(hymn -> HymnSlides.key(hymn.title()))
                .collect(Collectors.toSet()));
    legacy
        .hymnsRead()
        .ifPresent(
            read -> console.println("Database: " + count(read, "hymn") + " read from table Hymn"));
    legacy.couldNotRead().forEach(console::println);
    console.println("Database: " + count(legacy.hymns().size(), "hymn") + " found in no PPT");
    List<ProposedFiles.Proposed> proposed =
        ProposedFiles.of(found.hymns(), legacy.hymns(), new Random());
    ProposedFiles.write(out, proposed);
    Files.writeString(
        out.resolve("report.md"),
        ReviewReport.text(
            proposed,
            Stream.concat(found.couldNotRead().stream(), legacy.couldNotRead().stream()).toList(),
            found.foldersWithNoPpt(),
            found.hymnsInSeparatePlaces()));
    console.println(
        "Written: " + count(proposed.size(), "proposed hymn file") + " and report.md in " + out);
    return DONE;
  }

  /** Hidden entries, such as the {@code .DS_Store} the Finder leaves, do not count. */
  private static boolean isEmptyFolder(Path folder) throws IOException {
    if (!Files.isDirectory(folder)) {
      return false;
    }
    try (Stream<Path> entries = Files.list(folder)) {
      return entries.allMatch(entry -> entry.getFileName().toString().startsWith("."));
    }
  }

  private static String count(int number, String thing) {
    return number + " " + thing + (number == 1 ? "" : "s");
  }

  private static int stop(PrintStream console, String reason) {
    console.println("Nothing done: " + reason);
    return STOPPED;
  }
}
