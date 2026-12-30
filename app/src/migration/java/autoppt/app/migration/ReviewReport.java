package autoppt.app.migration;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * {@code report.md}, what the developer checks before committing the proposed files (FR8.6,
 * AC8.1.6; functional-spec M8). Each section says "None." when it is empty. Added 2026-12-29,
 * u5-hymns-and-sharing code-generation, Step 20.
 */
final class ReviewReport {

  /** A Sunday as its folder in the archive is named. */
  private static final DateTimeFormatter SUNDAY = DateTimeFormatter.ofPattern("uuuu.M.d");

  private static final Pattern NOT_COMPARED = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");

  private ReviewReport() {}

  static String text(
      List<ProposedFiles.Proposed> hymns,
      List<String> couldNotRead,
      List<String> foldersWithNoPpt,
      List<String> hymnsInSeparatePlaces) {
    StringBuilder report = new StringBuilder("# Hymn migration report\n");
    section(report, "Hymns", hymns.stream().map(ReviewReport::listed).toList());
    section(
        report,
        "Title variants merged",
        hymns.stream()
            .filter(each -> each.spellings().size() > 1)
            .map(each -> named(each) + ": " + String.join("; ", each.spellings()))
            .toList());
    section(report, "Possible duplicates (same first line)", sameFirstLine(hymns));
    section(
        report,
        "Blocks that differ between PPTs",
        hymns.stream()
            .filter(each -> !each.differingDates().isEmpty())
            .map(
                each ->
                    named(each)
                        + ": "
                        + each.differingDates().stream()
                            .map(SUNDAY::format)
                            .collect(Collectors.joining(", ")))
            .toList());
    section(report, "PPTs and slides it could not read", couldNotRead);
    section(report, "Folders with no PPT to read", foldersWithNoPpt);
    section(report, "Hymns split or repeated in one PPT", hymnsInSeparatePlaces);
    return report.toString();
  }

  private static void section(StringBuilder report, String heading, List<String> entries) {
    report.append("\n## ").append(heading).append("\n\n");
    if (entries.isEmpty()) {
      report.append("None.\n");
    } else {
      entries.forEach(entry -> report.append("- ").append(entry).append('\n'));
    }
  }

  private static String listed(ProposedFiles.Proposed each) {
    String source = each.date().map(SUNDAY::format).orElse("database");
    return each.hymn().hymnId() + ": " + each.hymn().title() + " (" + source + ")";
  }

  private static String named(ProposedFiles.Proposed each) {
    return each.hymn().title() + " (" + each.hymn().hymnId() + ")";
  }

  /** Hymns with different titles whose first lines match but for case, spaces and punctuation. */
  private static List<String> sameFirstLine(List<ProposedFiles.Proposed> hymns) {
    Map<String, List<ProposedFiles.Proposed>> byLine = new LinkedHashMap<>();
    for (ProposedFiles.Proposed each : hymns) {
      String line = each.hymn().blocks().get(0).lines().get(0).toLowerCase(Locale.ROOT);
      String compared = NOT_COMPARED.matcher(line).replaceAll("");
      if (!compared.isEmpty()) {
        byLine.computeIfAbsent(compared, key -> new ArrayList<>()).add(each);
      }
    }
    return byLine.values().stream()
        .filter(same -> same.stream().map(each -> each.hymn().title()).distinct().count() > 1)
        .map(same -> same.stream().map(ReviewReport::named).collect(Collectors.joining(", ")))
        .toList();
  }
}
