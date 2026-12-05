package autoppt.core.cache;

import autoppt.core.model.Passage;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.PortFailure;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The session's passages, in memory only (performance-design D4, FR5.11): at most 500 verses in
 * all, the oldest dropped first, keyed by the reference as typed. Failures are never cached.
 */
public final class PassageCache implements BibleSource {

  /** The most verses kept at once. */
  public static final int MAX_VERSES = 500;

  private final BibleSource source;
  private final Map<String, Passage> passages = new LinkedHashMap<>();
  private int verses;

  /** A session cache in front of {@code source}. */
  public PassageCache(BibleSource source) {
    this.source = source;
  }

  @Override
  public Passage passage(String reference) throws PortFailure {
    synchronized (this) {
      Passage cached = passages.get(reference);
      if (cached != null) {
        return cached;
      }
    }
    Passage fetched = source.passage(reference);
    remember(fetched);
    return fetched;
  }

  @Override
  public void checkKey(String candidateEsvKey) throws PortFailure {
    source.checkKey(candidateEsvKey);
  }

  /** The number of verses held now. */
  public synchronized int verseCount() {
    return verses;
  }

  /** Empties the cache. */
  public synchronized void clear() {
    passages.clear();
    verses = 0;
  }

  private synchronized void remember(Passage passage) {
    int size = passage.verses().size();
    if (size > MAX_VERSES || passages.containsKey(passage.reference())) {
      return;
    }
    Iterator<Passage> oldest = passages.values().iterator();
    while (verses + size > MAX_VERSES && oldest.hasNext()) {
      verses -= oldest.next().verses().size();
      oldest.remove();
    }
    passages.put(passage.reference(), passage);
    verses += size;
  }
}
