package autoppt.app.migration;

import autoppt.core.hymns.HymnLyrics;
import autoppt.core.model.HymnBlock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.poi.sl.usermodel.Placeholder;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextShape;

/**
 * The hymn slides of one PPT, found by their titles and never by their position (FR8.3, FR8.4;
 * functional-spec M1 to M3). Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 19.
 */
final class HymnSlides {

  /**
   * A counter "(n/N)" at the end of a title, spaces allowed. The full-width brackets and slash of
   * Chinese typing count as the plain ones, and {@code \d} takes full-width digits too.
   */
  private static final Pattern COUNTER =
      Pattern.compile(
          "[(\uFF08]\\s*\\d+\\s*[/\uFF0F]\\s*\\d+\\s*[)\uFF09]\\s*$",
          Pattern.UNICODE_CHARACTER_CLASS);

  private static final Pattern SPACES = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

  private static final Pattern END_SPACES =
      Pattern.compile("^\\s+|\\s+$", Pattern.UNICODE_CHARACTER_CLASS);

  /** Everything two titles are not compared by: spaces, punctuation and symbols. */
  private static final Pattern NOT_COMPARED = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");

  /** A line break inside a paragraph. */
  private static final Pattern LINE_BREAK = Pattern.compile("\\R|\\u000B");

  /** A slide's title on one line, and the paragraphs of its body. */
  record SlideText(int number, String title, List<String> body) {}

  /** A hymn as one PPT holds it: the title without its counter, and the blocks in sung order. */
  record PptHymn(String key, String title, List<HymnBlock> blocks) {}

  /**
   * The hymns of a PPT, the numbers of the hymn slides that gave no lyrics, and the titles sung in
   * two or more separate places, for the developer to check.
   */
  record Found(
      List<PptHymn> hymns,
      List<Integer> slidesWithoutLyrics,
      List<String> titlesInSeparatePlaces) {}

  private HymnSlides() {}

  /**
   * The title placeholder's text and the body placeholder's paragraphs. A second body box starts
   * after an empty paragraph, so its text is a block of its own. When no body placeholder holds
   * text, the paragraphs are those of the other text shape with the most visible characters, the
   * title aside, as in a slide exported from Google Slides (Changed 2026-12-30,
   * u5-hymns-and-sharing code-generation, Step 22).
   */
  static SlideText read(XSLFSlide slide, int number) {
    String title = "";
    List<String> body = new ArrayList<>();
    XSLFTextShape largest = null;
    int most = 0;
    for (XSLFShape shape : slide.getShapes()) {
      if (shape instanceof XSLFTextShape box) {
        Placeholder type = box.getTextType();
        if (type == Placeholder.TITLE || type == Placeholder.CENTERED_TITLE) {
          title = title.isEmpty() ? oneLine(box.getText()) : title;
        } else if (type == Placeholder.BODY || type == Placeholder.CONTENT) {
          if (!body.isEmpty()) {
            body.add("");
          }
          body.addAll(paragraphs(box));
        } else if (visibleCharacters(box.getText()) > most) {
          largest = box;
          most = visibleCharacters(box.getText());
        }
      }
    }
    if (largest != null && visibleCharacters(String.join("", body)) == 0) {
      body = paragraphs(largest);
    }
    return new SlideText(number, title, List.copyOf(body));
  }

  private static List<String> paragraphs(XSLFTextShape box) {
    return box.getTextParagraphs().stream().map(XSLFTextParagraph::getText).toList();
  }

  private static int visibleCharacters(String text) {
    String visible = SPACES.matcher(text).replaceAll("");
    return visible.codePointCount(0, visible.length());
  }

  /** What two titles are compared by: no counter, case, spaces or punctuation (M1). */
  static String key(String title) {
    return NOT_COMPARED.matcher(withoutCounter(title).toLowerCase(Locale.ROOT)).replaceAll("");
  }

  /** The keys of the titles that carry a counter on these slides (M2's first pass). */
  static Set<String> countedTitles(List<SlideText> slides) {
    return slides.stream()
        .map(SlideText::title)
        .filter(title -> COUNTER.matcher(title).find())
        .map(HymnSlides::key)
        .collect(Collectors.toSet());
  }

  /**
   * The hymns of one PPT, in the order first sung. A slide is a hymn slide when its title has a
   * counter, or is a title that has one somewhere in the archive (M1, M2). Consecutive hymn slides
   * with the same title are one hymn. A title sung in two separate places gives the longer of the
   * two, the first when they are as long, so a repeated last chorus does not replace the hymn.
   */
  static Found find(List<SlideText> slides, Set<String> countedTitles) {
    Map<String, PptHymn> hymns = new LinkedHashMap<>();
    List<Integer> withoutLyrics = new ArrayList<>();
    Set<String> started = new HashSet<>();
    Map<String, String> separate = new LinkedHashMap<>();
    String runKey = "";
    String runTitle = "";
    List<HymnBlock> run = new ArrayList<>();
    for (SlideText slide : slides) {
      String key = key(slide.title());
      if (!COUNTER.matcher(slide.title()).find() && !countedTitles.contains(key)) {
        key = "";
      }
      if (!key.equals(runKey)) {
        keep(hymns, new PptHymn(runKey, runTitle, run));
        runKey = key;
        runTitle = withoutCounter(slide.title());
        run = new ArrayList<>();
        if (!key.isEmpty() && !started.add(key)) {
          separate.putIfAbsent(key, runTitle);
        }
      }
      if (!key.isEmpty()) {
        List<HymnBlock> blocks = blocks(slide.body());
        if (blocks.isEmpty()) {
          withoutLyrics.add(slide.number());
        }
        run.addAll(blocks);
      }
    }
    keep(hymns, new PptHymn(runKey, runTitle, run));
    return new Found(
        List.copyOf(hymns.values()), List.copyOf(withoutLyrics), List.copyOf(separate.values()));
  }

  private static void keep(Map<String, PptHymn> hymns, PptHymn run) {
    if (!run.blocks().isEmpty()) {
      hymns.merge(
          run.key(),
          new PptHymn(run.key(), run.title(), List.copyOf(run.blocks())),
          (first, again) -> again.blocks().size() > first.blocks().size() ? again : first);
    }
  }

  /**
   * One slide's blocks, or a database hymn's: an empty paragraph or line ends a block, and each
   * line is as written but for the white space at its ends (M3).
   */
  static List<HymnBlock> blocks(List<String> paragraphs) {
    String lines =
        paragraphs.stream()
            .flatMap(paragraph -> Arrays.stream(LINE_BREAK.split(paragraph, -1)))
            .map(line -> END_SPACES.matcher(line).replaceAll(""))
            .collect(Collectors.joining("\n"));
    return HymnLyrics.blocks(lines);
  }

  static String withoutCounter(String title) {
    return COUNTER.matcher(title).replaceFirst("").strip();
  }

  private static String oneLine(String text) {
    return SPACES.matcher(text).replaceAll(" ").strip();
  }
}
