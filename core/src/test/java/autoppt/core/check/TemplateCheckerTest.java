package autoppt.core.check;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.check.CheckReport.Outcome;
import autoppt.core.check.Problem.Kind;
import autoppt.core.check.Problem.Lack;
import autoppt.core.config.AppConfig;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.config.FontMap;
import autoppt.core.config.FontMetrics;
import autoppt.core.config.SlideType;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.model.Anchor;
import autoppt.core.model.BoxSize;
import autoppt.core.model.HymnBackground;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.Placeholder;
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.ports.PortFailure;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Check template's comparison (u6-template-check plan Steps 4 and 5; BR1.1 to BR1.4, BR2.2, BR2.3,
 * BR3.1 to BR3.3, BR4.1, BR4.2, BR5.4), against the test copy of the configuration and a template
 * built here.
 */
class TemplateCheckerTest {

  private static final String OPENING = "autoppt:opening-passage";
  private static final String HEADER = "autoppt:title-text 1";
  private static final String SHARED = "autoppt:title-text 2";
  private static final String REFERENCE = "autoppt:title-text 4";
  private static final String CONFESSION = "autoppt:title-text 5";
  private static final String OFFERING = "autoppt:offering";
  private static final String SERMON = "autoppt:title-text 13";
  private static final String HYMN = "autoppt:hymn-background";
  private static final String SCHEDULE = "autoppt:schedule";

  private static final List<String> STATIC_TAGS =
      List.of(
          "autoppt:static lords-prayer 1",
          "autoppt:static lords-prayer 2",
          "autoppt:static holy-communion 1",
          "autoppt:static holy-communion 2",
          "autoppt:static holy-communion 3",
          "autoppt:static creed 1",
          "autoppt:static creed 2",
          "autoppt:static doxology",
          "autoppt:static benediction");

  private static final List<String> SHARED_TAG_TYPES =
      List.of(
          "bible-passage",
          "monthly-scripture",
          "bible-verse-memorization",
          "announcements",
          "supplications",
          "catechism",
          "spiritual-wisdom",
          "chinese-monthly-scripture");

  private static final Optional<BoxSize> BOX = Optional.of(new BoxSize(640, 360, 36));
  private static final Optional<String> FONT = Optional.of("Century Gothic");

  private static ConfigurationSnapshot config;

  @BeforeAll
  static void loadTheTestConfiguration() {
    config = load();
  }

  /** The test configuration without the top-level lines of these keys. */
  private static ConfigurationSnapshot load(String... withoutKeys) {
    FakeLibrarySync library = new FakeLibrarySync();
    for (String path :
        List.of(
            Configuration.APP,
            Configuration.SLIDE_TYPES,
            Configuration.NORMAL_PRESET,
            Configuration.LAYOUT,
            Configuration.FONTS)) {
      String yaml =
          resource(path)
              .lines()
              .filter(
                  line -> List.of(withoutKeys).stream().noneMatch(k -> line.startsWith(k + ":")))
              .collect(Collectors.joining("\n"));
      library.withFile(new LibraryFile(path, "sha-" + path, 1, yaml));
    }
    try {
      return new Configuration(library).load();
    } catch (PortFailure e) {
      throw new AssertionError(e);
    }
  }

  private static String resource(String path) {
    try (InputStream in =
        Objects.requireNonNull(
            TemplateCheckerTest.class.getResourceAsStream("/autopptdata/" + path),
            "missing " + path)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Test
  void aTemplateThatMatchesTheConfigurationPassesWithNoProblemAndNoHeadsUp() {
    CheckReport report = check(matchingSlides());

    assertThat(report.problems()).isEmpty();
    assertThat(report.notices()).isEmpty();
    assertThat(report.outcome()).isEqualTo(Outcome.PASSED);
  }

  @Test
  void aTagOnNoSlideIsReportedWithEveryTypeThatNamesIt() {
    List<TemplateSlide> slides = matchingSlides();
    tag(slides, 4);

    CheckReport report = check(slides);

    // The sermon names it as its passage tag; no placeholder of a missing tag is checked.
    assertThat(report.problems())
        .containsExactly(missingTag(REFERENCE, "call-to-worship", "sermon"));
    assertThat(report.outcome()).isEqualTo(Outcome.FAILED);
  }

  @Test
  void anUntaggedTemplateReportsEveryTagAndNoHymnBackground() {
    List<TemplateSlide> slides = matchingSlides();
    for (int number = 1; number <= slides.size(); number++) {
      tag(slides, number);
    }

    CheckReport report = check(slides);

    List<String> named = new ArrayList<>(STATIC_TAGS);
    named.addAll(
        List.of(OPENING, HEADER, SHARED, REFERENCE, CONFESSION, OFFERING, SERMON, SCHEDULE));
    assertThat(report.problems())
        .filteredOn(p -> p.kind() == Kind.TAG_MISSING)
        .extracting(Problem::subject)
        .containsExactlyInAnyOrderElementsOf(named);
    assertThat(report.problems())
        .filteredOn(p -> p.subject().equals(SHARED))
        .containsExactly(missingTag(SHARED, SHARED_TAG_TYPES.toArray(String[]::new)));
    assertThat(report.problems())
        .filteredOn(p -> p.kind() != Kind.TAG_MISSING)
        .containsExactly(tagProblem(Kind.NO_HYMN_BACKGROUND, HYMN));
    assertThat(report.notices()).isEmpty();
  }

  @Test
  void aUsedTagOnTwoSlidesOrTwiceOnOneSlideIsAProblem() {
    List<TemplateSlide> slides = matchingSlides();
    // Offering: written twice on its one slide. Title-text 5: on two slides, and twice on the
    // first of them, so it gets both problems.
    tag(slides, 6, OFFERING, OFFERING);
    tag(slides, 5, CONFESSION, CONFESSION);
    slides.add(slide(CONFESSION, title(), text()));

    CheckReport report = check(slides);

    assertThat(report.problems())
        .containsExactlyInAnyOrder(
            tagProblem(Kind.TAG_NOT_UNIQUE, CONFESSION, 5, 20),
            tagProblem(Kind.TAG_REPEATED, CONFESSION, 5),
            tagProblem(Kind.TAG_REPEATED, OFFERING, 6));
  }

  @Test
  void anUnusedTagIsOnlyAHeadsUpHoweverOftenItIsWritten() {
    List<TemplateSlide> slides = matchingSlides();
    // The unused layout 3 slide (contract C10), written twice and on two slides, and a typo.
    slides.add(slide("autoppt:title-text 3"));
    tag(slides, 20, "autoppt:title-text 3", "autoppt:title-text 3");
    slides.add(slide("autoppt:title-text 3"));
    tag(slides, 3, SHARED, "autoppt:titel-text 2");

    CheckReport report = check(slides);

    assertThat(report.problems()).isEmpty();
    assertThat(report.notices())
        .containsExactly(
            unused(3, "autoppt:titel-text 2"),
            unused(20, "autoppt:title-text 3"),
            unused(21, "autoppt:title-text 3"));
    assertThat(report.outcome()).isEqualTo(Outcome.PASSED);
  }

  @Test
  void noHymnBackgroundIsOneProblemInPlaceOfAMissingTag() {
    List<TemplateSlide> slides = matchingSlides();
    tag(slides, 8);
    tag(slides, 9);

    assertThat(check(slides).problems()).containsExactly(tagProblem(Kind.NO_HYMN_BACKGROUND, HYMN));
  }

  @Test
  void aSharedTagSlideWithoutAPlaceholderIsReportedOnceAndTheFirstSlideIsTheOneChecked() {
    List<TemplateSlide> slides = matchingSlides();
    remove(slides, 3, "{Text}");
    // The second slide with the tag has everything; the run uses the first.
    slides.add(slide(SHARED, title(), text()));
    // And a second Offering slide that lacks everything is not looked at.
    slides.add(slide(OFFERING));

    CheckReport report = check(slides);

    assertThat(report.problems())
        .filteredOn(p -> p.kind() == Kind.PLACEHOLDER_MISSING)
        .containsExactly(missingPlaceholder(3, SHARED, "{Text}"));
    assertThat(report.problems())
        .filteredOn(p -> p.kind() != Kind.PLACEHOLDER_MISSING)
        .containsExactlyInAnyOrder(
            tagProblem(Kind.TAG_NOT_UNIQUE, SHARED, 3, 20),
            tagProblem(Kind.TAG_NOT_UNIQUE, OFFERING, 6, 21));
  }

  @Test
  void everyHymnBackgroundIsChecked() {
    List<TemplateSlide> slides = matchingSlides();
    remove(slides, 9, "{Text}");

    assertThat(check(slides).problems()).containsExactly(missingPlaceholder(9, HYMN, "{Text}"));
  }

  @Test
  void onlyTheDateMayBeInATableCell() {
    List<TemplateSlide> slides = matchingSlides();
    // The matching template has {Date} in a table cell; here the Offering's {Title} is in one too.
    TemplateSlide offering = slides.get(5);
    slides.set(
        5,
        new TemplateSlide(
            offering.objectId(),
            offering.tags(),
            List.of(text()),
            offering.fontsInUse(),
            Set.of("{Title}")));

    assertThat(check(slides).problems())
        .containsExactly(missingPlaceholder(6, OFFERING, "{Title}"));
  }

  @Test
  void aScheduleWithNoDateAndNoRoleLacksBoth() {
    List<TemplateSlide> slides = matchingSlides();
    slides.set(9, slide(SCHEDULE));

    CheckReport report = check(slides, List.of());

    assertThat(report.problems())
        .containsExactlyInAnyOrder(
            missingPlaceholder(10, SCHEDULE, "{Date}"),
            missingPlaceholder(10, SCHEDULE, "a schedule role"));
  }

  @Test
  void aMeasuredPlaceholderNeedsABoxSizeAndAFont() {
    List<TemplateSlide> slides = matchingSlides();
    put(slides, 1, new Placeholder("{Text}", Optional.empty(), FONT));
    put(slides, 4, new Placeholder("{Title}", BOX, Optional.empty()));
    put(slides, 8, new Placeholder("{Text}", Optional.empty(), Optional.empty()));

    CheckReport report = check(slides);

    assertThat(report.problems())
        .containsExactlyInAnyOrder(
            unmeasurable(1, OPENING, "{Text}", Lack.BOX_SIZE),
            unmeasurable(4, REFERENCE, "{Title}", Lack.FONT),
            unmeasurable(8, HYMN, "{Text}", Lack.BOX_SIZE),
            unmeasurable(8, HYMN, "{Text}", Lack.FONT));
  }

  @Test
  void aTitleBoxOnTheOpeningPassageSlideNeedsABoxSizeAndAFont() {
    // BR2.1: the slide needs {Text} only, but a {Title} box it has is checked as measured.
    List<TemplateSlide> noSize = matchingSlides();
    noSize.set(0, slide(OPENING, new Placeholder("{Title}", Optional.empty(), FONT), text()));
    List<TemplateSlide> noFont = matchingSlides();
    noFont.set(0, slide(OPENING, new Placeholder("{Title}", BOX, Optional.empty()), text()));

    assertThat(check(noSize).problems())
        .containsExactly(unmeasurable(1, OPENING, "{Title}", Lack.BOX_SIZE));
    assertThat(check(noFont).problems())
        .containsExactly(unmeasurable(1, OPENING, "{Title}", Lack.FONT));
  }

  @Test
  void aFullTitleBoxOnTheOpeningPassageSlidePasses() {
    // With none it passes too: the matching template has no {Title} there.
    List<TemplateSlide> slides = matchingSlides();
    slides.set(0, slide(OPENING, title(), text()));

    CheckReport report = check(slides);

    assertThat(report.problems()).isEmpty();
    assertThat(report.outcome()).isEqualTo(Outcome.PASSED);
  }

  @Test
  void aHymnTitleAnchoredInTheMiddleAtTheBottomOrUnsupportedIsAProblem() {
    List<TemplateSlide> slides = matchingSlides();
    slides.set(7, hymnSlide(Optional.of(Anchor.MIDDLE)));
    slides.set(8, hymnSlide(Optional.of(Anchor.BOTTOM)));
    slides.add(hymnSlide(Optional.of(Anchor.UNSUPPORTED)));
    // Top, said or not, is fine; so is a middle anchor on a slide that is no hymn background.
    slides.add(hymnSlide(Optional.of(Anchor.TOP)));
    slides.add(hymnSlide(Optional.empty()));
    put(slides, 3, anchored("{Title}", Optional.of(Anchor.MIDDLE)));

    assertThat(check(slides).problems()).containsExactly(notTop(8), notTop(9), notTop(20));
  }

  @Test
  void tagProblemsComeBeforePlaceholderProblemsAndTheCheckFails() {
    List<TemplateSlide> slides = matchingSlides();
    remove(slides, 1, "{Text}");
    tag(slides, 19);

    CheckReport report = check(slides);

    assertThat(report.problems())
        .containsExactly(
            missingTag("autoppt:static benediction", "benediction"),
            missingPlaceholder(1, OPENING, "{Text}"));
    assertThat(report.outcome()).isEqualTo(Outcome.FAILED);
  }

  @Test
  void aFontWithNoMeasurementFontIsReportedOnceWithEverySlideItIsOn() {
    List<TemplateSlide> slides = matchingSlides();
    // Slide 2's {Text} is not measured; its font is still one of the slide's fonts in use.
    fonts(slides, 2, "Century Gothic", "Arial");
    fonts(slides, 9, "Arial");

    assertThat(check(slides).problems()).containsExactly(fontUnmapped("Arial", 2, 9));
  }

  @Test
  void aBoldMeasuredPlaceholderNeedsTheBoldFontKey() {
    ConfigurationSnapshot arial = withFonts(Map.of("Arial", TextMeasurer.BUNDLED_FAMILY));
    List<TemplateSlide> slides = matchingSlides();
    put(slides, 4, bold("{Title}", "Arial"));
    // Neither the header's {Text} nor the Sermon Header's {Title} is measured.
    put(slides, 2, bold("{Text}", "Arial"));
    put(slides, 7, bold("{Title}", "Arial"));

    assertThat(check(arial, slides).problems()).containsExactly(fontUnmapped("Arial Bold", 4));
  }

  @Test
  void theTextOfATextBlocksOrQuoteSlideNeedsTheBoldFontKeyEvenWhenItIsNotBold() {
    // The quote type on a tag of its own, so each of the two kinds is alone on a slide.
    ConfigurationSnapshot arial =
        withType(
            withFonts(Map.of("Arial", TextMeasurer.BUNDLED_FAMILY)),
            "spiritual-wisdom",
            type -> tagged(type, "autoppt:title-text 3"));
    Placeholder inArial = new Placeholder("{Text}", BOX, Optional.of("Arial"));
    List<TemplateSlide> slides = matchingSlides();
    put(slides, 3, inArial);
    // A passage slide's {Text} needs no bold face.
    put(slides, 5, inArial);
    slides.add(slide("autoppt:title-text 3", title(), inArial));

    assertThat(check(arial, slides).problems()).containsExactly(fontUnmapped("Arial Bold", 3, 20));
  }

  @Test
  void aFontOnlyInStaticTextOrOnASlideNoTypeNamesIsNeverReported() {
    List<TemplateSlide> slides = matchingSlides();
    // Slides 11 to 19 are static: they have no placeholder box, so the reader gives no font.
    assertThat(slides.subList(10, 19)).allSatisfy(s -> assertThat(s.fontsInUse()).isEmpty());
    Placeholder comic = new Placeholder("{Text}", BOX, Optional.of("Comic Sans MS"), true);
    slides.add(slide("autoppt:title-text 3", comic));
    slides.add(new TemplateSlide("untagged", List.of(), List.of(comic), Set.of("Comic Sans MS")));

    assertThat(check(slides).problems()).isEmpty();
  }

  @Test
  void aMeasurementFontTheAppDoesNotHaveIsReportedOnceWithEveryKeyThatNamesIt() {
    // Verdana is on no slide, so its measurement font is not checked.
    ConfigurationSnapshot typo =
        withFonts(
            Map.of(
                "Century Gothic", "TeX Gyre Adventr",
                "Century Gothic Bold", "TeX Gyre Adventr",
                "Arial", "Arial MT",
                "Verdana", "Nope"));
    List<TemplateSlide> slides = matchingSlides();
    fonts(slides, 2, "Century Gothic", "Arial");

    assertThat(check(typo, slides).problems())
        .containsExactly(
            notBundled("Arial MT", "Arial"),
            notBundled("TeX Gyre Adventr", "Century Gothic", "Century Gothic Bold"));
  }

  @Test
  void aMissingSettingOfAnySlideTypeIsReportedWithItsFileTypeAndSetting() {
    ConfigurationSnapshot broken =
        withType(
            withType(config, "bible-passage", TemplateCheckerTest::unnamed),
            "hymn",
            TemplateCheckerTest::withoutSmallScale);

    assertThat(check(broken, matchingSlides()).problems())
        .containsExactly(
            setting(Configuration.SLIDE_TYPES, "bible-passage", "name"),
            setting(Configuration.SLIDE_TYPES, "hymn", "titleSmallScale"));
  }

  @Test
  void aMissingPptNameIsReportedWithNoSlideType() {
    ConfigurationSnapshot noName = load("pptName");
    assertThat(noName.app()).isEqualTo(new AppConfig(config.app().templates(), Optional.empty()));

    assertThat(check(noName, matchingSlides()).problems())
        .containsExactly(setting(Configuration.APP, "", "pptName"));
  }

  @Test
  void aLayoutKindTheAppDoesNotKnowIsReportedAsSuch() {
    ConfigurationSnapshot unknown = withType(config, "doxology", type -> ofKind(type, "statik"));

    assertThat(check(unknown, matchingSlides()).problems())
        .containsExactly(
            new Problem(
                Kind.SETTING_MISSING,
                List.of(),
                "statik",
                Optional.empty(),
                Optional.empty(),
                List.of("doxology"),
                Optional.of(Configuration.SLIDE_TYPES),
                true));
  }

  @Test
  void aTemplateViewersMayNotCopyFailsTheCheck() {
    CheckReport report = check(config, matchingSlides(), false);

    assertThat(report.problems()).containsExactly(viewersCannotCopy());
    assertThat(report.outcome()).isEqualTo(Outcome.FAILED);
  }

  @Test
  void theGroupsAreTagsPlaceholdersFontsSettingsThenSharing() {
    List<TemplateSlide> slides = matchingSlides();
    fonts(slides, 2, "Century Gothic", "Arial");
    remove(slides, 3, "{Text}");
    tag(slides, 19);

    CheckReport report = check(load("pptName"), slides, false);

    assertThat(report.problems())
        .containsExactly(
            missingTag("autoppt:static benediction", "benediction"),
            missingPlaceholder(3, SHARED, "{Text}"),
            fontUnmapped("Arial", 2),
            setting(Configuration.APP, "", "pptName"),
            viewersCannotCopy());
  }

  @Test
  void inAGroupNoSlideComesFirstThenTheLowestSlideThenWhatIsNamed() {
    ConfigurationSnapshot broken =
        withType(
            withType(
                load("pptName", "emptyRoleText"),
                "bible-passage",
                type -> withoutSmallScale(unnamed(type))),
            "hymn",
            TemplateCheckerTest::unnamed);
    broken = withFonts(broken, Map.of("Verdana", "Nope"));
    List<TemplateSlide> slides = matchingSlides();
    tag(slides, 4);
    tag(slides, 5, CONFESSION, CONFESSION);
    slides.add(slide(OFFERING, title(), text()));
    fonts(slides, 1, "Zapfino");
    fonts(slides, 5, "Courier", "Arial");
    fonts(slides, 7, "Verdana");

    assertThat(check(broken, slides).problems())
        .containsExactly(
            missingTag(REFERENCE, "call-to-worship", "sermon"),
            tagProblem(Kind.TAG_REPEATED, CONFESSION, 5),
            tagProblem(Kind.TAG_NOT_UNIQUE, OFFERING, 6, 20),
            notBundled("Nope", "Verdana"),
            fontUnmapped("Zapfino", 1),
            fontUnmapped("Arial", 5),
            fontUnmapped("Courier", 5),
            setting(Configuration.APP, "", "pptName"),
            setting(Configuration.LAYOUT, "next-week-schedule", "emptyRoleText"),
            setting(Configuration.SLIDE_TYPES, "bible-passage", "name"),
            setting(Configuration.SLIDE_TYPES, "bible-passage", "titleSmallScale"),
            setting(Configuration.SLIDE_TYPES, "hymn", "name"));
  }

  @Test
  void twoProblemsAtOnePlaceAreOrderedByTheirKind() {
    List<TemplateSlide> slides = matchingSlides();
    tag(slides, 5, CONFESSION, CONFESSION);
    slides.add(slide(CONFESSION, title(), text()));
    put(
        slides,
        8,
        new Placeholder(
            "{Title}",
            BOX,
            Optional.empty(),
            false,
            Placeholder.SINGLE_SPACING,
            Optional.of(Anchor.MIDDLE)));

    assertThat(check(slides).problems())
        .containsExactly(
            tagProblem(Kind.TAG_NOT_UNIQUE, CONFESSION, 5, 20),
            tagProblem(Kind.TAG_REPEATED, CONFESSION, 5),
            unmeasurable(8, HYMN, "{Title}", Lack.FONT),
            notTop(8));
  }

  @Test
  void headsUpsAreListedBySlideThenTagAndTheCheckStillPasses() {
    List<TemplateSlide> slides = matchingSlides();
    tag(slides, 3, SHARED, "autoppt:zzz", "autoppt:aaa");
    tag(slides, 1, OPENING, "autoppt:mmm");

    CheckReport report = check(slides);

    assertThat(report.notices())
        .containsExactly(
            unused(1, "autoppt:mmm"), unused(3, "autoppt:aaa"), unused(3, "autoppt:zzz"));
    assertThat(report.outcome()).isEqualTo(Outcome.PASSED);
  }

  // The template the test configuration describes. Slide numbers count from 1:
  // 1 opening passage, 2 headers, 3 shared title and text, 4 reference passage, 5 confession,
  // 6 offering, 7 sermon header, 8 and 9 hymn backgrounds, 10 schedule, 11 to 19 static.
  private static List<TemplateSlide> matchingSlides() {
    List<TemplateSlide> slides = new ArrayList<>();
    slides.add(slide(OPENING, text()));
    slides.add(slide(HEADER, title(), unmeasured("{Text}")));
    slides.add(slide(SHARED, title(), text()));
    slides.add(slide(REFERENCE, title(), text()));
    slides.add(slide(CONFESSION, title(), text()));
    slides.add(slide(OFFERING, title(), text()));
    slides.add(slide(SERMON, unmeasured("{Title}"), unmeasured("{Text}")));
    slides.add(hymnSlide(Optional.empty()));
    slides.add(hymnSlide(Optional.of(Anchor.TOP)));
    slides.add(
        new TemplateSlide("schedule", List.of(SCHEDULE), List.of(), Set.of(), Set.of("{Date}")));
    STATIC_TAGS.forEach(tag -> slides.add(slide(tag)));
    return slides;
  }

  private static CheckReport check(List<TemplateSlide> slides) {
    return check(slides, List.of(new ScheduleRole("Preacher", "preacher")));
  }

  private static CheckReport check(List<TemplateSlide> slides, List<ScheduleRole> roles) {
    return check(config, slides, roles, true);
  }

  private static CheckReport check(
      ConfigurationSnapshot configuration, List<TemplateSlide> slides) {
    return check(configuration, slides, true);
  }

  private static CheckReport check(
      ConfigurationSnapshot configuration, List<TemplateSlide> slides, boolean viewersMayCopy) {
    return check(
        configuration, slides, List.of(new ScheduleRole("Preacher", "preacher")), viewersMayCopy);
  }

  private static CheckReport check(
      ConfigurationSnapshot configuration,
      List<TemplateSlide> slides,
      List<ScheduleRole> roles,
      boolean viewersMayCopy) {
    List<HymnBackground> backgrounds = new ArrayList<>();
    for (TemplateSlide slide : slides) {
      if (slide.tags().contains(HYMN)) {
        backgrounds.add(new HymnBackground(backgrounds.size(), slide.objectId()));
      }
    }
    return new TemplateChecker(TextMeasurer.bundled())
        .check(
            configuration,
            new TemplateInfo("template", slides, roles, backgrounds),
            viewersMayCopy);
  }

  /** The test configuration with these fonts.yaml entries added or changed. */
  private static ConfigurationSnapshot withFonts(Map<String, String> changed) {
    return withFonts(config, changed);
  }

  /** Each changed font gets Century Gothic's metrics, so no setting is missing for it. */
  private static ConfigurationSnapshot withFonts(
      ConfigurationSnapshot base, Map<String, String> changed) {
    Map<String, String> fonts = new HashMap<>(base.fonts().fonts());
    Map<String, FontMetrics> metrics = new HashMap<>(base.fonts().metrics());
    changed.forEach(
        (font, measurement) -> {
          fonts.put(font, measurement);
          metrics.put(font, base.fonts().metrics("Century Gothic"));
        });
    return new ConfigurationSnapshot(
        base.app(),
        base.slideTypes(),
        base.normalPreset(),
        base.layout(),
        new FontMap(fonts, metrics));
  }

  private static ConfigurationSnapshot withType(
      ConfigurationSnapshot base, String key, UnaryOperator<SlideType> change) {
    assertThat(base.slideType(key)).isPresent();
    List<SlideType> types =
        base.slideTypes().stream()
            .map(type -> type.key().equals(key) ? change.apply(type) : type)
            .toList();
    return new ConfigurationSnapshot(
        base.app(), types, base.normalPreset(), base.layout(), base.fonts());
  }

  private static SlideType unnamed(SlideType t) {
    return copy(t, Optional.empty(), t.tags(), t.layoutKind(), t.titleSmallScale());
  }

  private static SlideType withoutSmallScale(SlideType t) {
    return copy(t, t.name(), t.tags(), t.layoutKind(), OptionalDouble.empty());
  }

  private static SlideType tagged(SlideType t, String tag) {
    return copy(t, t.name(), List.of(tag), t.layoutKind(), t.titleSmallScale());
  }

  private static SlideType ofKind(SlideType t, String layoutKind) {
    return copy(t, t.name(), t.tags(), layoutKind, t.titleSmallScale());
  }

  private static SlideType copy(
      SlideType t,
      Optional<String> name,
      List<String> tags,
      String layoutKind,
      OptionalDouble titleSmallScale) {
    return new SlideType(
        t.key(),
        name,
        tags,
        layoutKind,
        t.editor(),
        t.defaultTitle(),
        t.titleMaxLength(),
        titleSmallScale,
        t.numberedItems(),
        t.passageTag());
  }

  private static TemplateSlide slide(String tag, Placeholder... placeholders) {
    Set<String> fonts =
        List.of(placeholders).stream()
            .flatMap(p -> p.fontFamily().stream())
            .collect(Collectors.toSet());
    return new TemplateSlide(tag, List.of(tag), List.of(placeholders), fonts);
  }

  private static TemplateSlide hymnSlide(Optional<Anchor> titleAnchor) {
    return slide(HYMN, anchored("{Title}", titleAnchor), text());
  }

  private static Placeholder title() {
    return new Placeholder("{Title}", BOX, FONT);
  }

  private static Placeholder text() {
    return new Placeholder("{Text}", BOX, FONT);
  }

  /** A placeholder with neither box size nor font, which only a measured one needs. */
  private static Placeholder unmeasured(String name) {
    return new Placeholder(name, Optional.empty(), Optional.empty());
  }

  private static Placeholder anchored(String name, Optional<Anchor> anchor) {
    return new Placeholder(name, BOX, FONT, false, Placeholder.SINGLE_SPACING, anchor);
  }

  private static Placeholder bold(String name, String font) {
    return new Placeholder(name, BOX, Optional.of(font), true);
  }

  /** Sets the fonts in use on slide {@code number}, as the reader would list them. */
  private static void fonts(List<TemplateSlide> slides, int number, String... fontsInUse) {
    TemplateSlide old = slides.get(number - 1);
    slides.set(
        number - 1,
        new TemplateSlide(
            old.objectId(),
            old.tags(),
            old.placeholders(),
            Set.of(fontsInUse),
            old.cellPlaceholders()));
  }

  /** Writes these tags, and no others, in the speaker notes of slide {@code number}. */
  private static void tag(List<TemplateSlide> slides, int number, String... tags) {
    TemplateSlide old = slides.get(number - 1);
    slides.set(
        number - 1,
        new TemplateSlide(
            old.objectId(),
            List.of(tags),
            old.placeholders(),
            old.fontsInUse(),
            old.cellPlaceholders()));
  }

  /** Puts the placeholder in place of the one with its name on slide {@code number}. */
  private static void put(List<TemplateSlide> slides, int number, Placeholder placeholder) {
    replace(slides, number, placeholder.name(), Optional.of(placeholder));
  }

  private static void remove(List<TemplateSlide> slides, int number, String name) {
    replace(slides, number, name, Optional.empty());
  }

  private static void replace(
      List<TemplateSlide> slides, int number, String name, Optional<Placeholder> with) {
    TemplateSlide old = slides.get(number - 1);
    List<Placeholder> placeholders = new ArrayList<>(old.placeholders());
    assertThat(placeholders.removeIf(p -> p.name().equals(name))).isTrue();
    with.ifPresent(placeholders::add);
    slides.set(
        number - 1,
        new TemplateSlide(
            old.objectId(), old.tags(), placeholders, old.fontsInUse(), old.cellPlaceholders()));
  }

  private static Problem missingTag(String tag, String... slideTypeKeys) {
    return new Problem(
        Kind.TAG_MISSING,
        List.of(),
        tag,
        Optional.empty(),
        Optional.empty(),
        List.of(slideTypeKeys));
  }

  private static Problem tagProblem(Kind kind, String tag, Integer... slideNumbers) {
    return new Problem(
        kind, List.of(slideNumbers), tag, Optional.empty(), Optional.empty(), List.of());
  }

  private static Problem missingPlaceholder(int number, String tag, String placeholder) {
    return new Problem(
        Kind.PLACEHOLDER_MISSING,
        List.of(number),
        placeholder,
        Optional.of(tag),
        Optional.empty(),
        List.of());
  }

  private static Problem unmeasurable(int number, String tag, String placeholder, Lack lack) {
    return new Problem(
        Kind.PLACEHOLDER_UNMEASURABLE,
        List.of(number),
        placeholder,
        Optional.of(tag),
        Optional.of(lack),
        List.of());
  }

  private static Problem notTop(int number) {
    return new Problem(
        Kind.HYMN_TITLE_NOT_TOP,
        List.of(number),
        "{Title}",
        Optional.empty(),
        Optional.empty(),
        List.of());
  }

  private static Problem fontUnmapped(String fontKey, Integer... slideNumbers) {
    return tagProblem(Kind.FONT_UNMAPPED, fontKey, slideNumbers);
  }

  private static Problem notBundled(String measurementFont, String... fontKeys) {
    return new Problem(
        Kind.MEASUREMENT_FONT_NOT_BUNDLED,
        List.of(),
        measurementFont,
        Optional.empty(),
        Optional.empty(),
        List.of(fontKeys),
        Optional.of(Configuration.FONTS),
        false);
  }

  private static Problem setting(String file, String slideTypeKey, String setting) {
    return new Problem(
        Kind.SETTING_MISSING,
        List.of(),
        setting,
        Optional.empty(),
        Optional.empty(),
        slideTypeKey.isEmpty() ? List.of() : List.of(slideTypeKey),
        Optional.of(file),
        false);
  }

  private static Problem viewersCannotCopy() {
    return tagProblem(Kind.VIEWERS_CANNOT_COPY, "copyRequiresWriterPermission");
  }

  private static Notice unused(int number, String tag) {
    return new Notice(Notice.Kind.TAG_UNUSED, number, tag);
  }
}
