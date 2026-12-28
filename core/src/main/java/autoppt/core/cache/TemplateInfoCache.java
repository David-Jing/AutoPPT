package autoppt.core.cache;

import autoppt.core.model.TemplateInfo;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.TemplateReaderPort;
import autoppt.core.time.MonotonicClock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * The template's {@link TemplateInfo} for 10 minutes (performance-design D4). {@code checkAccess}
 * and {@code viewersMayCopy} are never cached, so a changed share is seen at once. Cleared on
 * sign-out.
 */
public final class TemplateInfoCache implements TemplateReaderPort {

  /** How long a read template is kept. */
  public static final Duration LIFETIME = Duration.ofMinutes(10);

  private record Entry(TemplateInfo info, long readAtNanos) {}

  private final TemplateReaderPort reader;
  private final MonotonicClock clock;
  private final Map<String, Entry> entries = new HashMap<>();

  /** Raised by every {@link #clear()}; guarded by {@code this}. */
  private long generation;

  /** A cache in front of {@code reader} whose entries age by {@code clock}. */
  public TemplateInfoCache(TemplateReaderPort reader, MonotonicClock clock) {
    this.reader = reader;
    this.clock = clock;
  }

  @Override
  public void checkAccess(String templateId) throws PortFailure {
    reader.checkAccess(templateId);
  }

  @Override
  public TemplateInfo read(String templateId) throws PortFailure {
    long now = clock.nanoTime();
    long startedIn;
    synchronized (this) {
      Entry entry = entries.get(templateId);
      if (entry != null && now - entry.readAtNanos() < LIFETIME.toNanos()) {
        return entry.info();
      }
      startedIn = generation;
    }
    TemplateInfo info = reader.read(templateId);
    synchronized (this) {
      // A clear() during the read (sign-out, another account) means the result belongs to the
      // previous account: it is returned to this caller but never kept.
      if (generation == startedIn) {
        entries.put(templateId, new Entry(info, now));
      }
    }
    return info;
  }

  @Override
  public boolean viewersMayCopy(String templateId) throws PortFailure {
    return reader.viewersMayCopy(templateId);
  }

  /** Empties the cache, on sign-out or when another account signs in. */
  public synchronized void clear() {
    entries.clear();
    generation++;
  }
}
