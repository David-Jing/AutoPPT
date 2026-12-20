package autoppt.core.layout;

import autoppt.core.model.Passage;
import autoppt.core.model.Verse;
import autoppt.core.model.VerseRange;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The reference of each chapter of a piece, without the leading dash (BR2.7): always the full
 * chapter and verses, worked out from the ranges ESV parsed the piece as, never from gaps in the
 * returned verse numbers (U3 Q28). A dash between two verse numbers is an en dash; a title writes
 * it as a hyphen.
 *
 * <ul>
 *   <li>A piece within one chapter that ESV parsed as more than one range keeps ESV's reference
 *       ("John 3:16, 18").
 *   <li>Otherwise each chapter is "Book chapter:" and its part of each range that reaches it,
 *       joined by ", " ("Genesis 1:30–31", "Genesis 2:1–3, 5", "Psalm 1:1–6", "John 3:16").
 * </ul>
 *
 * <p>The book is the one in ESV's reference, with "Psalms" written "Psalm", as one chapter of the
 * Psalms is named. A range that runs past a chapter, or past the chapter's last verse, ends there
 * at the last verse ESV returned in it, and one that starts before a chapter starts there at verse
 * 1.
 */
final class ChapterReferences {

  private static final String EN_DASH = "\u2013";

  /** The book: everything before the first chapter number. */
  private static final Pattern BOOK = Pattern.compile("(.+?) \\d");

  private ChapterReferences() {}

  /** One reference for each chapter's verses, in order. */
  static List<String> of(Passage piece, List<List<Verse>> chapters) {
    List<VerseRange> ranges = piece.parsedRanges();
    if (chapters.size() == 1 && ranges.size() > 1 && withinOneChapter(ranges)) {
      return List.of(piece.canonicalReference());
    }
    String book = book(piece.canonicalReference());
    List<String> references = new ArrayList<>();
    for (List<Verse> verses : chapters) {
      int chapter = verses.getFirst().chapter();
      List<String> parts = new ArrayList<>();
      for (VerseRange range : ranges) {
        int firstChapter = chapterOf(range.first());
        int lastChapter = chapterOf(range.last());
        if (chapter < firstChapter || chapter > lastChapter) {
          continue;
        }
        int from = chapter == firstChapter ? verseOf(range.first()) : 1;
        // Clipped to the chapter (BR2.7): never past the last verse ESV returned in it, also when
        // ESV parsed the range past the chapter's end ("Psalm 23:1-10" gives "Psalm 23:1-6").
        int lastReturned = verses.getLast().number();
        int to =
            chapter == lastChapter ? Math.min(verseOf(range.last()), lastReturned) : lastReturned;
        parts.add(from == to ? Integer.toString(from) : from + EN_DASH + to);
      }
      if (parts.isEmpty()) {
        // No parsed range reaches this chapter: name the verses returned.
        int from = verses.getFirst().number();
        int to = verses.getLast().number();
        parts.add(from == to ? Integer.toString(from) : from + EN_DASH + to);
      }
      references.add(book + " " + chapter + ":" + String.join(", ", parts));
    }
    return List.copyOf(references);
  }

  /** True when a verse lies inside one of the ranges; the book is not compared. */
  static boolean inside(Verse verse, List<VerseRange> ranges) {
    int id = verse.chapter() * 1000 + verse.number();
    for (VerseRange range : ranges) {
      if (range.first() % 1_000_000 <= id && id <= range.last() % 1_000_000) {
        return true;
      }
    }
    return false;
  }

  /**
   * True when the ranges ESV parsed a piece as run from one book into another, read from the book
   * part of the verse ids BBCCCVVV (BR2.9, Q22).
   */
  static boolean crossesBooks(List<VerseRange> ranges) {
    if (ranges.isEmpty()) {
      return false;
    }
    int book = bookOf(ranges.getFirst().first());
    for (VerseRange range : ranges) {
      if (bookOf(range.first()) != book || bookOf(range.last()) != book) {
        return true;
      }
    }
    return false;
  }

  private static int bookOf(int id) {
    return id / 1_000_000;
  }

  private static boolean withinOneChapter(List<VerseRange> ranges) {
    int chapter = chapterOf(ranges.getFirst().first());
    for (VerseRange range : ranges) {
      if (chapterOf(range.first()) != chapter || chapterOf(range.last()) != chapter) {
        return false;
      }
    }
    return true;
  }

  private static String book(String canonical) {
    Matcher matcher = BOOK.matcher(canonical);
    String book = matcher.lookingAt() ? matcher.group(1) : canonical;
    return book.equals("Psalms") ? "Psalm" : book;
  }

  /** The chapter of a verse id BBCCCVVV. */
  private static int chapterOf(int id) {
    return id / 1000 % 1000;
  }

  /** The verse of a verse id BBCCCVVV. */
  private static int verseOf(int id) {
    return id % 1000;
  }
}
