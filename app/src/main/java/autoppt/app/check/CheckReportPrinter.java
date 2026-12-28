package autoppt.app.check;

import autoppt.app.ui.UiText;
import autoppt.core.check.CheckReport;
import autoppt.core.check.Notice;
import autoppt.core.check.Problem;
import autoppt.core.model.Anchor;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Prints Check template's report (functional-spec, The report's lines; BR5.4): one line for each
 * problem, then the heads-ups under their heading, then passed or the number of problems. Each line
 * is built from the report's fields only, so it holds no slide text and no secret (BR5.5,
 * security-design S2).
 */
final class CheckReportPrinter {

  /** Where the configuration files are in the shared library; the report drops it. */
  private static final String CONFIG_FOLDER = "config/";

  private final UiText text;

  CheckReportPrinter(UiText text) {
    this.text = Objects.requireNonNull(text, "text");
  }

  void print(CheckReport report, PrintStream out) {
    lines(report).forEach(out::println);
  }

  /** The report's lines, in the order the report holds its problems and heads-ups. */
  List<String> lines(CheckReport report) {
    List<String> lines = new ArrayList<>();
    report.problems().forEach(problem -> lines.add(line(problem)));
    if (!report.notices().isEmpty()) {
      lines.add(text.get("check.headsUp"));
      report.notices().forEach(notice -> lines.add(line(notice)));
    }
    lines.add(lastLine(report.problems().size()));
    return lines;
  }

  /** The configuration file's name as the developer knows it, for example "fonts.yaml". */
  static String fileName(String libraryPath) {
    return libraryPath.startsWith(CONFIG_FOLDER)
        ? libraryPath.substring(CONFIG_FOLDER.length())
        : libraryPath;
  }

  private String line(Problem problem) {
    String subject = problem.subject();
    return switch (problem.kind()) {
      case TAG_MISSING -> text.get("check.tagMissing", subject, joined(problem.keys()));
      case TAG_NOT_UNIQUE -> text.get("check.tagNotUnique", subject, slides(problem));
      case TAG_REPEATED -> text.get("check.tagRepeated", slides(problem), subject);
      case NO_HYMN_BACKGROUND -> text.get("check.noHymnBackground", subject);
      case PLACEHOLDER_MISSING ->
          text.get(
              "check.placeholderMissing", slides(problem), problem.tag().orElseThrow(), subject);
      case PLACEHOLDER_UNMEASURABLE ->
          text.get(
              "check.placeholderUnmeasurable",
              slides(problem),
              problem.tag().orElseThrow(),
              lack(problem.lack().orElseThrow()),
              subject);
      case HYMN_TITLE_NOT_TOP ->
          text.get(anchoringLine(problem.anchor().orElseThrow()), slides(problem), subject);
      case FONT_UNMAPPED -> text.get("check.fontUnmapped", subject, namedSlides(problem));
      case MEASUREMENT_FONT_NOT_BUNDLED ->
          text.get(
              "check.fontNotBundled",
              fileName(problem.file().orElseThrow()),
              subject,
              joined(problem.keys()));
      case SETTING_MISSING -> setting(problem);
      // Its subject is Drive's name for the setting, which the developer is not shown.
      case VIEWERS_CANNOT_COPY -> text.get("check.viewersCannotCopy");
    };
  }

  /** A missing setting of a slide type or of app.yaml, or a layout kind the app does not know. */
  private String setting(Problem problem) {
    String file = fileName(problem.file().orElseThrow());
    if (problem.keys().isEmpty()) {
      return text.get("check.appSettingMissing", file, problem.subject());
    }
    String key = problem.unknownLayoutKind() ? "check.unknownLayoutKind" : "check.settingMissing";
    return text.get(key, file, joined(problem.keys()), problem.subject());
  }

  private String line(Notice notice) {
    return switch (notice.kind()) {
      case TAG_UNUSED ->
          text.get("check.tagUnused", String.valueOf(notice.slideNumber()), notice.tag());
    };
  }

  /** The message key of the line for a hymn title box that is not anchored at the top. */
  private static String anchoringLine(Anchor anchor) {
    return switch (anchor) {
      case MIDDLE -> "check.hymnTitleMiddle";
      case BOTTOM -> "check.hymnTitleBottom";
      case UNSUPPORTED -> "check.hymnTitleUnsupported";
      case TOP -> throw new IllegalArgumentException("a title at the top is not a problem");
    };
  }

  /** "slide 5", "slides 5 and 7" or "slides 5, 7 and 9". */
  private String namedSlides(Problem problem) {
    List<String> numbers = problem.slideNumbers().stream().map(String::valueOf).toList();
    if (numbers.size() == 1) {
      return text.get("check.oneSlide", numbers.getFirst());
    }
    int last = numbers.size() - 1;
    return text.get("check.manySlides", joined(numbers.subList(0, last)), numbers.get(last));
  }

  private String lack(Problem.Lack lack) {
    return switch (lack) {
      case BOX_SIZE -> text.get("check.lack.boxSize");
      case FONT -> text.get("check.lack.font");
    };
  }

  private String lastLine(int problems) {
    return switch (problems) {
      case 0 -> text.get("check.passed");
      case 1 -> text.get("check.oneProblem");
      default -> text.get("check.manyProblems", String.valueOf(problems));
    };
  }

  private static String slides(Problem problem) {
    return problem.slideNumbers().stream().map(String::valueOf).collect(Collectors.joining(", "));
  }

  private static String joined(List<String> names) {
    return String.join(", ", names);
  }
}
