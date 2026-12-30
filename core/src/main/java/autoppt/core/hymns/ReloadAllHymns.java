package autoppt.core.hymns;

import autoppt.core.model.ProgressListener;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.time.MonotonicClock;
import jakarta.inject.Inject;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * Reload all hymns (functional-spec W8, R15; U5 performance-design D5, D7). It runs off the Swing
 * thread, downloads the whole shared library again into this computer's copy, and writes one log
 * line. It never writes to the shared library, and it clears no hymn edit: the caller clears them
 * after {@link Result.Reloaded}, on the Swing thread. Added 2026-12-30, u5-hymns-and-sharing
 * code-generation, Step 9.
 */
public final class ReloadAllHymns {

  /** How a reload ended. */
  public sealed interface Result {
    /** Every file arrived and this computer's copy was replaced. */
    record Reloaded() implements Result {}

    /** The download failed, so this computer's copy is as it was. */
    record Failed(PortFailure.Kind kind) implements Result {}
  }

  private static final Logger LOG = LoggerFactory.getLogger(ReloadAllHymns.class);
  private static final long NANOS_PER_SECOND = 1_000_000_000L;

  private final LibrarySyncPort library;
  private final MonotonicClock clock;
  private final BiConsumer<Level, String> log;

  @Inject
  public ReloadAllHymns(LibrarySyncPort library, MonotonicClock clock) {
    this(library, clock, (level, line) -> LOG.atLevel(level).log("{}", line));
  }

  /** For tests: a sink for the log lines of their own. */
  ReloadAllHymns(LibrarySyncPort library, MonotonicClock clock, BiConsumer<Level, String> log) {
    this.library = library;
    this.clock = clock;
    this.log = log;
  }

  /**
   * Downloads the library once; nothing is retried.
   *
   * @param listener gets the download's progress, on the calling thread
   */
  public Result run(ProgressListener listener) {
    long start = clock.nanoTime();
    Result result;
    String ended;
    try {
      library.firstDownload(listener);
      result = new Result.Reloaded();
      ended = "reloaded";
    } catch (PortFailure failure) {
      result = new Result.Failed(failure.kind());
      ended = failure.kind().name();
    }
    long seconds = (clock.nanoTime() - start) / NANOS_PER_SECOND;
    log.accept(Level.INFO, "action=reload result=" + ended + " seconds=" + seconds);
    return result;
  }
}
