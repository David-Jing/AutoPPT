package autoppt.app.check;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UiText;
import autoppt.core.check.CheckReport;
import autoppt.core.check.CheckReport.Outcome;
import autoppt.core.check.Notice;
import autoppt.core.check.Problem;
import autoppt.core.check.Problem.Kind;
import autoppt.core.check.Problem.Lack;
import autoppt.core.model.Anchor;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

/** The report's lines (u6-template-check plan Step 8; functional-spec, The report's lines). */
class CheckReportPrinterTest {

  private static final String SHARED = "autoppt:title-text 2";

  private final CheckReportPrinter printer = new CheckReportPrinter(new UiText());

  @Test
  void eachTagAndPlaceholderProblemHasItsLine() {
    List<Problem> problems =
        List.of(
            problem(Kind.TAG_MISSING, List.of(), SHARED, List.of("bible-passage", "announcements")),
            problem(Kind.TAG_NOT_UNIQUE, List.of(5, 20), SHARED, List.of()),
            problem(Kind.TAG_REPEATED, List.of(5), SHARED, List.of()),
            problem(Kind.NO_HYMN_BACKGROUND, List.of(), "autoppt:hymn-background", List.of()),
            placeholder(Kind.PLACEHOLDER_MISSING, 3, "{Text}", Optional.empty()),
            placeholder(Kind.PLACEHOLDER_UNMEASURABLE, 3, "{Title}", Optional.of(Lack.BOX_SIZE)),
            placeholder(Kind.PLACEHOLDER_UNMEASURABLE, 3, "{Text}", Optional.of(Lack.FONT)),
            hymnTitle(7, Anchor.MIDDLE));

    assertThat(printer.lines(failed(problems, List.of())))
        .containsExactly(
            "No slide has the tag \"autoppt:title-text 2\" (used by bible-passage,"
                + " announcements).",
            "The tag \"autoppt:title-text 2\" is on more than one slide: 5, 20.",
            "Slide 5 has the tag \"autoppt:title-text 2\" more than once in its speaker notes.",
            "No slide is a hymn background (tag \"autoppt:hymn-background\").",
            "Slide 3 (\"autoppt:title-text 2\") has no {Text}.",
            "Slide 3 (\"autoppt:title-text 2\"): the template does not give the box size of"
                + " {Title}.",
            "Slide 3 (\"autoppt:title-text 2\"): the template does not give the font of {Text}.",
            "Slide 7 (hymn background): the {Title} box is anchored in the middle, not at the"
                + " top.",
            "Check template found 8 problems.");
  }

  @Test
  void eachFontSettingAndSharingProblemHasItsLineWithTheFileNameAlone() {
    List<Problem> problems =
        List.of(
            problem(Kind.FONT_UNMAPPED, List.of(2, 4), "Century Gothic Bold", List.of()),
            inFile(
                Kind.MEASUREMENT_FONT_NOT_BUNDLED,
                "TeX Gyre Adventr",
                List.of("Century Gothic", "Century Gothic Bold"),
                "config/fonts.yaml",
                false),
            inFile(
                Kind.SETTING_MISSING,
                "titleMaxLength",
                List.of("bible-passage"),
                "config/slide-types.yaml",
                false),
            inFile(Kind.SETTING_MISSING, "pptName", List.of(), "config/app.yaml", false),
            inFile(
                Kind.SETTING_MISSING,
                "pasage",
                List.of("bible-passage"),
                "config/slide-types.yaml",
                true),
            problem(
                Kind.VIEWERS_CANNOT_COPY, List.of(), "copyRequiresWriterPermission", List.of()));

    assertThat(printer.lines(failed(problems, List.of())))
        .containsExactly(
            "The font \"Century Gothic Bold\" on slides 2 and 4 has no measurement font in"
                + " fonts.yaml.",
            "fonts.yaml: the measurement font \"TeX Gyre Adventr\" (for Century Gothic, Century"
                + " Gothic Bold) is not one the app has.",
            "slide-types.yaml: bible-passage is missing \"titleMaxLength\".",
            "app.yaml is missing \"pptName\".",
            "slide-types.yaml: bible-passage has the layout kind \"pasage\", which the app does not"
                + " know.",
            "People the template is shared with can't copy it. In Drive's Share settings, let"
                + " viewers download, print and copy.",
            "Check template found 6 problems.");
  }

  @Test
  void theHymnTitleLineNamesHowTheBoxIsAnchored() {
    List<Problem> problems =
        List.of(
            hymnTitle(8, Anchor.MIDDLE),
            hymnTitle(9, Anchor.BOTTOM),
            hymnTitle(20, Anchor.UNSUPPORTED));

    assertThat(printer.lines(failed(problems, List.of())))
        .containsExactly(
            "Slide 8 (hymn background): the {Title} box is anchored in the middle, not at the"
                + " top.",
            "Slide 9 (hymn background): the {Title} box is anchored at the bottom, not at the"
                + " top.",
            "Slide 20 (hymn background): the {Title} box has an alignment Slides calls"
                + " unsupported.",
            "Check template found 3 problems.");
  }

  @Test
  void theFontLineNamesOneSlideTwoSlidesOrMore() {
    List<Problem> problems =
        List.of(
            problem(Kind.FONT_UNMAPPED, List.of(5), "Arial", List.of()),
            problem(Kind.FONT_UNMAPPED, List.of(5, 7), "Courier", List.of()),
            problem(Kind.FONT_UNMAPPED, List.of(5, 7, 9), "Zapfino", List.of()));

    assertThat(printer.lines(failed(problems, List.of())))
        .containsExactly(
            "The font \"Arial\" on slide 5 has no measurement font in fonts.yaml.",
            "The font \"Courier\" on slides 5 and 7 has no measurement font in fonts.yaml.",
            "The font \"Zapfino\" on slides 5, 7 and 9 has no measurement font in fonts.yaml.",
            "Check template found 3 problems.");
  }

  @Test
  void theHeadsUpsComeAfterTheProblemsUnderTheirHeadingAndThenTheCount() {
    CheckReport report =
        failed(
            List.of(problem(Kind.TAG_REPEATED, List.of(5), SHARED, List.of())),
            List.of(
                new Notice(Notice.Kind.TAG_UNUSED, 9, "autoppt:title-text 3"),
                new Notice(Notice.Kind.TAG_UNUSED, 12, "autoppt:titel-text 2")));

    assertThat(printer.lines(report))
        .containsExactly(
            "Slide 5 has the tag \"autoppt:title-text 2\" more than once in its speaker notes.",
            "Heads-up (these do not fail the check):",
            "Slide 9 has the tag \"autoppt:title-text 3\", which no slide type uses.",
            "Slide 12 has the tag \"autoppt:titel-text 2\", which no slide type uses.",
            "Check template found 1 problem.");
  }

  @Test
  void aReportWithNoProblemPassesWithOrWithoutHeadsUps() {
    assertThat(printer.lines(new CheckReport(List.of(), List.of(), Outcome.PASSED)))
        .containsExactly("Check template passed.");
    Notice unused = new Notice(Notice.Kind.TAG_UNUSED, 9, "autoppt:title-text 3");
    assertThat(printer.lines(new CheckReport(List.of(), List.of(unused), Outcome.PASSED)))
        .containsExactly(
            "Heads-up (these do not fail the check):",
            "Slide 9 has the tag \"autoppt:title-text 3\", which no slide type uses.",
            "Check template passed.");
  }

  @Test
  void noLineOfTheChecksSaysDeck() {
    // security-design D4, NFR18.1.
    ResourceBundle bundle = ResourceBundle.getBundle(UiText.BUNDLE, Locale.ROOT);
    List<String> lines =
        bundle.keySet().stream()
            .filter(key -> key.startsWith("check."))
            .map(bundle::getString)
            .toList();

    assertThat(lines)
        .hasSizeGreaterThan(20)
        .noneMatch(line -> line.toLowerCase(Locale.ROOT).contains("deck"));
  }

  private static CheckReport failed(List<Problem> problems, List<Notice> notices) {
    return new CheckReport(problems, notices, Outcome.FAILED);
  }

  private static Problem problem(
      Kind kind, List<Integer> slides, String subject, List<String> keys) {
    return new Problem(kind, slides, subject, Optional.empty(), Optional.empty(), keys);
  }

  private static Problem hymnTitle(int slide, Anchor anchor) {
    return new Problem(
        Kind.HYMN_TITLE_NOT_TOP,
        List.of(slide),
        "{Title}",
        Optional.empty(),
        Optional.empty(),
        List.of(),
        Optional.empty(),
        false,
        Optional.of(anchor));
  }

  private static Problem placeholder(Kind kind, int slide, String name, Optional<Lack> lack) {
    return new Problem(kind, List.of(slide), name, Optional.of(SHARED), lack, List.of());
  }

  private static Problem inFile(
      Kind kind, String subject, List<String> keys, String file, boolean unknownLayoutKind) {
    return new Problem(
        kind,
        List.of(),
        subject,
        Optional.empty(),
        Optional.empty(),
        keys,
        Optional.of(file),
        unknownLayoutKind);
  }
}
