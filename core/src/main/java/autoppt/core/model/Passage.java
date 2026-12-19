package autoppt.core.model;

import java.util.List;
import java.util.Objects;

/**
 * One fetched piece of a passage field (contract C5). Kept in memory for the session only and never
 * stored (FR5.11).
 *
 * @param reference the reference as typed
 * @param canonicalReference the reference line the service returned, for example "John 8:12"
 * @param parsedRanges the verse ranges ESV parsed the piece as (U3 Q28), so a verse the ESV omits
 *     never makes the piece look gapped
 * @param verses the verses in order
 */
public record Passage(
    String reference,
    String canonicalReference,
    List<VerseRange> parsedRanges,
    List<Verse> verses) {
  public Passage {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(canonicalReference, "canonicalReference");
    parsedRanges = List.copyOf(parsedRanges);
    verses = List.copyOf(verses);
  }
}
