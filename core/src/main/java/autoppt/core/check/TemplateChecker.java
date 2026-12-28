package autoppt.core.check;

import autoppt.core.check.Problem.Kind;
import autoppt.core.check.Problem.Lack;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.config.FontMap;
import autoppt.core.config.LayoutKind;
import autoppt.core.config.SettingsCheck;
import autoppt.core.config.SlideType;
import autoppt.core.layout.KindNeeds;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.model.Anchor;
import autoppt.core.model.Placeholder;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Compares the template with the configuration and reports every mistake in one run (FR13.4): the
 * tags (BR1.1 to BR1.4), the placeholders each layout kind needs (BR2.2, BR2.3), the hymn title's
 * anchoring (BR3.2), the fonts (BR3.1, BR3.3), the settings (BR4.1) and sharing (BR4.2), in the
 * report's order (BR5.4). It reads nothing itself and changes nothing.
 */
public final class TemplateChecker {

  private static final String HYMN_BACKGROUND = "autoppt:hymn-background";
  private static final String TITLE = "{Title}";
  private static final String TEXT = "{Text}";
  private static final String SCHEDULE_ROLE = "a schedule role";
  private static final String BOLD = " Bold";

  /** Drive's name for the setting that stops viewers copying a file. */
  private static final String COPY_SETTING = "copyRequiresWriterPermission";

  /**
   * BR5.4: by group; in a group, problems with no slide number first (they sort as slide 0), then
   * by lowest slide number; then by what they name (a file, a slide type, then the tag,
   * placeholder, font or setting); then by kind.
   */
  private static final Comparator<Problem> REPORT_ORDER =
      Comparator.comparing((Problem p) -> p.kind().group())
          .thenComparingInt(p -> p.slideNumbers().stream().findFirst().orElse(0))
          .thenComparing(p -> p.file().orElse(""))
          .thenComparing(p -> p.kind() == Kind.SETTING_MISSING ? String.join("", p.keys()) : "")
          .thenComparing(Problem::subject)
          .thenComparing(Problem::kind);

  private final TextMeasurer measurer;

  /**
   * @param measurer the text measurer the layouts use
   */
  public TemplateChecker(TextMeasurer measurer) {
    this.measurer = Objects.requireNonNull(measurer, "measurer");
  }

  /**
   * @param viewersMayCopy whether people the template is shared with as Viewer may copy it
   */
  public CheckReport check(
      ConfigurationSnapshot config, TemplateInfo template, boolean viewersMayCopy) {
    Map<String, List<SlideType>> named = namedTags(config.slideTypes());
    List<Problem> problems = new ArrayList<>();
    checkTags(named, template.slides(), problems);
    checkPlaceholders(named, template, problems);
    checkHymnTitles(template.slides(), problems);
    checkFonts(named, template.slides(), config.fonts(), problems);
    checkSettings(config, problems);
    if (!viewersMayCopy) {
      problems.add(problem(Kind.VIEWERS_CANNOT_COPY, List.of(), COPY_SETTING));
    }
    problems.sort(REPORT_ORDER);
    return CheckReport.compared(problems, unusedTags(named, template.slides()));
  }

  /**
   * Each tag a slide type names, with the types that name it, in configuration order (BR1.1). A
   * passageTag counts for the sermon kind only, the one kind that writes on it.
   */
  private static Map<String, List<SlideType>> namedTags(List<SlideType> types) {
    Map<String, List<SlideType>> named = new LinkedHashMap<>();
    for (SlideType type : types) {
      List<String> tags = new ArrayList<>(type.tags());
      if (LayoutKind.of(type.layoutKind()).filter(LayoutKind.SERMON::equals).isPresent()) {
        type.passageTag().ifPresent(tags::add);
      }
      tags.stream()
          .distinct()
          .forEach(tag -> named.computeIfAbsent(tag, t -> new ArrayList<>()).add(type));
    }
    return named;
  }

  /** BR1.1, BR1.2 and BR1.4. */
  private static void checkTags(
      Map<String, List<SlideType>> named, List<TemplateSlide> slides, List<Problem> problems) {
    named.forEach(
        (tag, types) -> {
          if (tag.equals(HYMN_BACKGROUND)) {
            return;
          }
          List<Integer> on = slidesWith(slides, tag);
          if (on.isEmpty()) {
            List<String> keys = types.stream().map(SlideType::key).toList();
            problems.add(
                new Problem(
                    Kind.TAG_MISSING, List.of(), tag, Optional.empty(), Optional.empty(), keys));
            return;
          }
          if (on.size() > 1) {
            problems.add(problem(Kind.TAG_NOT_UNIQUE, on, tag));
          }
          for (int number : on) {
            if (Collections.frequency(slides.get(number - 1).tags(), tag) > 1) {
              problems.add(problem(Kind.TAG_REPEATED, List.of(number), tag));
            }
          }
        });
    if (slidesWith(slides, HYMN_BACKGROUND).isEmpty()) {
      problems.add(problem(Kind.NO_HYMN_BACKGROUND, List.of(), HYMN_BACKGROUND));
    }
  }

  /**
   * BR2.1 to BR2.3, for each named tag found: on its first slide, as the run uses that one, and on
   * every hymn background. A tag several types share is checked once, for all they need.
   */
  private static void checkPlaceholders(
      Map<String, List<SlideType>> named, TemplateInfo template, List<Problem> problems) {
    named.forEach(
        (tag, types) -> {
          KindNeeds needs = needsOf(tag, types);
          slidesWith(template.slides(), tag).stream()
              .limit(tag.equals(HYMN_BACKGROUND) ? Long.MAX_VALUE : 1)
              .forEach(
                  number -> {
                    TemplateSlide slide = template.slides().get(number - 1);
                    checkSlide(number, tag, slide, withTitleBox(needs, types, slide), problems);
                    if (needs.scheduleRole() && template.scheduleRoles().isEmpty()) {
                      problems.add(missing(number, tag, SCHEDULE_ROLE));
                    }
                  });
        });
  }

  /** Everything any of the types that name the tag needs on its slide. */
  private static KindNeeds needsOf(String tag, List<SlideType> types) {
    return types.stream().map(type -> KindNeeds.of(type, tag)).reduce(KindNeeds::and).orElseThrow();
  }

  /**
   * A {Title} box the table does not list, on a slide of a kind that writes a title (the Opening
   * Passage's), is checked as a measured one too (BR2.1). Only a box that is there is added, so a
   * missing one is never reported.
   */
  private static KindNeeds withTitleBox(
      KindNeeds needs, List<SlideType> types, TemplateSlide slide) {
    boolean listed = needs.placeholders().stream().anyMatch(n -> n.placeholder().equals(TITLE));
    if (listed
        || slide.placeholder(TITLE).isEmpty()
        || types.stream().noneMatch(TemplateChecker::writesTitle)) {
      return needs;
    }
    return needs.and(new KindNeeds(List.of(new KindNeeds.Need(TITLE, true, false)), false));
  }

  private static boolean writesTitle(SlideType type) {
    return LayoutKind.of(type.layoutKind())
        .filter(kind -> kind != LayoutKind.STATIC && kind != LayoutKind.SCHEDULE)
        .isPresent();
  }

  private static void checkSlide(
      int number, String tag, TemplateSlide slide, KindNeeds needs, List<Problem> problems) {
    for (KindNeeds.Need need : needs.placeholders()) {
      String name = need.placeholder();
      Optional<Placeholder> found = slide.placeholder(name);
      if (found.isEmpty()) {
        if (!(need.tableCellAllowed() && slide.cellPlaceholders().contains(name))) {
          problems.add(missing(number, tag, name));
        }
      } else if (need.measured()) {
        if (found.get().box().isEmpty()) {
          problems.add(unmeasurable(number, tag, name, Lack.BOX_SIZE));
        }
        if (found.get().fontFamily().isEmpty()) {
          problems.add(unmeasurable(number, tag, name, Lack.FONT));
        }
      }
    }
  }

  /** BR3.2: a title box that says nothing about its anchoring is drawn at the top. */
  private static void checkHymnTitles(List<TemplateSlide> slides, List<Problem> problems) {
    for (int number : slidesWith(slides, HYMN_BACKGROUND)) {
      slides
          .get(number - 1)
          .placeholder(TITLE)
          .flatMap(Placeholder::anchor)
          .filter(anchor -> anchor != Anchor.TOP)
          .ifPresent(
              anchor -> problems.add(problem(Kind.HYMN_TITLE_NOT_TOP, List.of(number), TITLE)));
    }
  }

  /**
   * BR3.1: each font key the layouts look up has a measurement font. BR3.3: each of those is one
   * the app has; one problem for each it does not, with every checked font key that names it.
   */
  private void checkFonts(
      Map<String, List<SlideType>> named,
      List<TemplateSlide> slides,
      FontMap fonts,
      List<Problem> problems) {
    Map<String, List<String>> notBundled = new TreeMap<>();
    fontKeys(named, slides)
        .forEach(
            (key, on) -> {
              Optional<String> font = fonts.measurementFont(key);
              if (font.isEmpty()) {
                problems.add(problem(Kind.FONT_UNMAPPED, List.copyOf(on), key));
              } else if (!measurer.supports(font.get())) {
                notBundled.computeIfAbsent(font.get(), f -> new ArrayList<>()).add(key);
              }
            });
    notBundled.forEach(
        (font, keys) ->
            problems.add(
                new Problem(
                    Kind.MEASUREMENT_FONT_NOT_BUNDLED,
                    List.of(),
                    font,
                    Optional.empty(),
                    Optional.empty(),
                    keys,
                    Optional.of(Configuration.FONTS),
                    false)));
  }

  /**
   * The font keys to check, each with the numbers of its slides: every slide with a tag a type
   * names. Static text is in no slide's fonts in use.
   */
  private static SortedMap<String, SortedSet<Integer>> fontKeys(
      Map<String, List<SlideType>> named, List<TemplateSlide> slides) {
    SortedMap<String, SortedSet<Integer>> keys = new TreeMap<>();
    for (int i = 0; i < slides.size(); i++) {
      int number = i + 1;
      TemplateSlide slide = slides.get(i);
      for (String tag : slide.tags()) {
        if (named.containsKey(tag)) {
          fontKeys(slide, tag, named.get(tag))
              .forEach(key -> keys.computeIfAbsent(key, k -> new TreeSet<>()).add(number));
        }
      }
    }
    return keys;
  }

  /**
   * The fonts in use on the slide; the bold face of each measured placeholder that is bold; and the
   * bold face of a text-blocks or quote {Text}, whose bold Markdown is measured in it.
   */
  private static Stream<String> fontKeys(TemplateSlide slide, String tag, List<SlideType> types) {
    Stream<Placeholder> measuredBold =
        needsOf(tag, types).placeholders().stream()
            .filter(KindNeeds.Need::measured)
            .flatMap(need -> slide.placeholder(need.placeholder()).stream())
            .filter(Placeholder::bold);
    Stream<Placeholder> markdown =
        types.stream().anyMatch(TemplateChecker::takesBoldMarkdown)
            ? slide.placeholder(TEXT).stream()
            : Stream.empty();
    Stream<String> boldKeys =
        Stream.concat(measuredBold, markdown)
            .flatMap(placeholder -> placeholder.fontFamily().stream())
            .map(family -> family + BOLD);
    return Stream.concat(slide.fontsInUse().stream(), boldKeys);
  }

  private static boolean takesBoldMarkdown(SlideType type) {
    return LayoutKind.of(type.layoutKind())
        .filter(kind -> kind == LayoutKind.TEXT_BLOCKS || kind == LayoutKind.QUOTE)
        .isPresent();
  }

  /** BR4.1: Make slides' own settings check, over every slide type. */
  private static void checkSettings(ConfigurationSnapshot config, List<Problem> problems) {
    for (SettingsCheck.Missing missing : SettingsCheck.missing(config, config.slideTypes())) {
      // SettingsCheck gives an unknown layout kind as the setting, so tell the two apart here.
      boolean unknownKind =
          config
              .slideType(missing.slideTypeKey())
              .map(SlideType::layoutKind)
              .filter(kind -> kind.equals(missing.key()) && LayoutKind.of(kind).isEmpty())
              .isPresent();
      problems.add(
          new Problem(
              Kind.SETTING_MISSING,
              List.of(),
              missing.key(),
              Optional.empty(),
              Optional.empty(),
              Stream.of(missing.slideTypeKey()).filter(key -> !key.isEmpty()).toList(),
              Optional.of(missing.file()),
              unknownKind));
    }
  }

  /** BR1.3: each tag no slide type names, once for each slide it is on; by slide, then tag. */
  private static List<Notice> unusedTags(
      Map<String, List<SlideType>> named, List<TemplateSlide> slides) {
    List<Notice> notices = new ArrayList<>();
    for (int i = 0; i < slides.size(); i++) {
      int number = i + 1;
      slides.get(i).tags().stream()
          .distinct()
          .sorted()
          .filter(tag -> !named.containsKey(tag) && !tag.equals(HYMN_BACKGROUND))
          .forEach(tag -> notices.add(new Notice(Notice.Kind.TAG_UNUSED, number, tag)));
    }
    return notices;
  }

  /** The numbers, from 1, of the slides whose speaker notes hold the tag. */
  private static List<Integer> slidesWith(List<TemplateSlide> slides, String tag) {
    return IntStream.range(0, slides.size())
        .filter(i -> slides.get(i).tags().contains(tag))
        .mapToObj(i -> i + 1)
        .toList();
  }

  private static Problem problem(Kind kind, List<Integer> slideNumbers, String subject) {
    return new Problem(kind, slideNumbers, subject, Optional.empty(), Optional.empty(), List.of());
  }

  private static Problem missing(int number, String tag, String placeholder) {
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
}
