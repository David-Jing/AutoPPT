package autoppt.core.hymns;

import autoppt.core.model.Hymn;
import autoppt.core.model.Written;
import autoppt.core.ports.HymnStorePort;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.time.MonotonicClock;
import jakarta.inject.Inject;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * Save for everyone, Add hymn and Delete for everyone (functional-spec W2, W4, W5, R6 to R10; U5
 * performance-design D2, D4, D7). It runs off the Swing thread on the frozen request, calls the
 * shared library once, records a change in this computer's copy before it returns, and writes one
 * log line with no lyrics, title or name (security-design S1). The version it sends is the
 * request's, never this computer's copy's (S4). Added 2026-12-29, u5-hymns-and-sharing
 * code-generation, Step 7.
 */
public final class ShareHymn {

  private static final Logger LOG = LoggerFactory.getLogger(ShareHymn.class);
  private static final long NANOS_PER_SECOND = 1_000_000_000L;

  private final HymnStorePort store;
  private final LibrarySyncPort library;
  private final MonotonicClock clock;
  private final RandomGenerator random;
  private final BiConsumer<Level, String> log;

  @Inject
  public ShareHymn(HymnStorePort store, LibrarySyncPort library, MonotonicClock clock) {
    this(store, library, clock, new Random(), (level, line) -> LOG.atLevel(level).log("{}", line));
  }

  /** For tests: a source of new ids and a sink for the log lines of their own. */
  ShareHymn(
      HymnStorePort store,
      LibrarySyncPort library,
      MonotonicClock clock,
      RandomGenerator random,
      BiConsumer<Level, String> log) {
    this.store = store;
    this.library = library;
    this.clock = clock;
    this.random = random;
    this.log = log;
  }

  /** Does what the request says, once, and returns how it ended. Nothing is retried. */
  public ShareOutcome run(HymnShareRequest request) {
    long start = clock.nanoTime();
    // A new hymn's id is made now, so it is free in the copy as it is at this save (R7).
    String hymnId =
        request.kind() == ShareKind.ADD ? newId(request.hymn().title()) : request.hymn().hymnId();
    ShareOutcome outcome;
    try {
      outcome =
          switch (request.kind()) {
            case SAVE -> save(request);
            case ADD -> add(request, hymnId);
            case DELETE -> delete(request);
          };
    } catch (PortFailure failure) {
      outcome =
          failure.kind() == PortFailure.Kind.Conflict
              ? new ShareOutcome.Refused()
              : new ShareOutcome.Failed(failure.kind());
    }
    long seconds = (clock.nanoTime() - start) / NANOS_PER_SECOND;
    log.accept(
        Level.INFO,
        "action="
            + request.kind().name().toLowerCase(Locale.ROOT)
            + " hymn="
            + hymnId
            + " result="
            + result(outcome)
            + " seconds="
            + seconds);
    return outcome;
  }

  /** The message the shared library records for a change (FR7.3; security-design S9). */
  public static String message(ShareKind kind, String title, String name) {
    String action =
        switch (kind) {
          case SAVE -> "Update hymn";
          case ADD -> "Add hymn";
          case DELETE -> "Delete hymn";
        };
    return action + ": " + title + " (by " + name + ")";
  }

  private ShareOutcome save(HymnShareRequest request) throws PortFailure {
    Written written =
        store.save(request.hymn(), request.versionSha().orElseThrow(), request.userName());
    library.recordWritten(written);
    return new ShareOutcome.Saved(written.sha());
  }

  private ShareOutcome add(HymnShareRequest request, String hymnId) throws PortFailure {
    Written written = store.create(withId(request.hymn(), hymnId), request.userName());
    library.recordWritten(written);
    return new ShareOutcome.Added(hymnId, written.sha());
  }

  private ShareOutcome delete(HymnShareRequest request) throws PortFailure {
    String hymnId = request.hymn().hymnId();
    store.delete(hymnId, request.versionSha().orElseThrow(), request.userName());
    library.recordDeleted("hymns/" + hymnId + ".md");
    return new ShareOutcome.Deleted();
  }

  private String newId(String title) {
    Set<String> taken =
        library.cachedHymns().stream().map(Hymn::hymnId).collect(Collectors.toSet());
    return HymnIds.make(title, taken, random);
  }

  private static Hymn withId(Hymn hymn, String hymnId) {
    return new Hymn(
        hymnId,
        hymn.title(),
        hymn.language(),
        hymn.aliases(),
        hymn.blocks(),
        hymn.updated(),
        hymn.updatedBy(),
        hymn.sha(),
        hymn.extraFrontMatter());
  }

  private static String result(ShareOutcome outcome) {
    return switch (outcome) {
      case ShareOutcome.Saved saved -> "saved";
      case ShareOutcome.Added added -> "saved";
      case ShareOutcome.Deleted deleted -> "deleted";
      case ShareOutcome.Refused refused -> "refused";
      case ShareOutcome.Failed failed -> failed.kind().name();
    };
  }
}
