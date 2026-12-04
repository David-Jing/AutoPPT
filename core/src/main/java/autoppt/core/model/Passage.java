package autoppt.core.model;

import java.util.List;
import java.util.Objects;

/**
 * One fetched piece of a passage field (contract C5). Kept in memory for the session only and never
 * stored (FR5.11).
 *
 * @param reference the reference as typed
 * @param canonicalReference the reference line the service returned, for example "John 8:12"
 * @param verses the verses in order
 */
public record Passage(String reference, String canonicalReference, List<Verse> verses) {
  public Passage {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(canonicalReference, "canonicalReference");
    verses = List.copyOf(verses);
  }
}
