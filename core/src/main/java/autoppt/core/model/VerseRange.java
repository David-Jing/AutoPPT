package autoppt.core.model;

/**
 * One range ESV parsed a query as (contract C5; U3 Q28): the first and last verse ids, each a
 * BBCCCVVV number (book, chapter, verse), so ids order verses across chapters and books.
 */
public record VerseRange(int first, int last) {
  public VerseRange {
    if (first < 1 || last < first) {
      throw new IllegalArgumentException("a verse range runs from a verse id to one not before it");
    }
  }
}
