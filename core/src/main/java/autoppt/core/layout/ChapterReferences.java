package autoppt.core.layout;

import autoppt.core.model.Verse;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The reference line of each chapter of a passage (rules V6 and V7 as changed 2026-12-05): "Psalm
 * 1-2" ends chapter 1 with "Psalm 1" and chapter 2 with "Psalm 2", like "Psalm 1; Psalm 2". The
 * book and the chapters come from the canonical reference ESV returned. A chapter the canonical
 * covers whole is the book and the chapter; a chapter it starts or ends inside is the chapter and
 * the first and last verse returned, for example "Genesis 1:30–31", or "Genesis 2:1" for one verse.
 * A passage in one chapter keeps the canonical reference as it is.
 */
final class ChapterReferences {

  /** A range across chapters: book, first chapter, optional first verse, last chapter, verse. */
  private static final Pattern ACROSS =
      Pattern.compile("(.+?) (\\d+)(?::(\\d+))?[-\u2013](\\d+)(?::(\\d+))?");

  private ChapterReferences() {}

  /** One reference for each chapter's verses, in order. */
  static List<String> of(String canonical, List<List<Verse>> chapters) {
    Matcher range = ACROSS.matcher(canonical);
    if (chapters.size() == 1 || !range.matches()) {
      return Collections.nCopies(chapters.size(), canonical);
    }
    String book = range.group(1);
    int first = Integer.parseInt(range.group(2));
    boolean startsInside = range.group(3) != null;
    boolean endsInside = range.group(5) != null;
    String[] references = new String[chapters.size()];
    for (int i = 0; i < chapters.size(); i++) {
      int chapter = first + i;
      boolean whole = !(i == 0 && startsInside) && !(i == chapters.size() - 1 && endsInside);
      references[i] = book + " " + (whole ? chapter : chapter + ":" + verses(chapters.get(i)));
    }
    return List.of(references);
  }

  private static String verses(List<Verse> verses) {
    int from = verses.getFirst().number();
    int to = verses.getLast().number();
    return from == to ? Integer.toString(from) : from + "\u2013" + to;
  }
}
