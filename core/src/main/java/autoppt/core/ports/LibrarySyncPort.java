package autoppt.core.ports;

import autoppt.core.model.Hymn;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.ProgressListener;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.TemporaryLibrary;
import java.util.List;
import java.util.Optional;

/**
 * Implemented in library (LibrarySync). Used by Startup, Configuration, ServiceBuilder,
 * SetupService and ReloadAllHymns. It never writes to the shared library.
 */
public interface LibrarySyncPort {
  /**
   * Syncs the library on a start with a cache (changed 2026-12-06, simplification): downloads the
   * whole library into a temporary folder, checks that config/ parses, then replaces the cache. A
   * failure leaves the old cache as it was; a too-new config/ is NeedsAppUpdate. A malformed or
   * too-new hymn is skipped and listed in the result.
   */
  RefreshResult refresh() throws PortFailure;

  /** The same sync, with progress 0..1, on the first start (wizard step 4) or with no cache. */
  void firstDownload(ProgressListener listener) throws PortFailure;

  /**
   * Checks a CANDIDATE library token and repository with one inexpensive request, before anything
   * is saved (FR2.4, FR2.9). KeyRejected if refused. Time limit 10 s.
   */
  void checkToken(String candidateLibraryToken, String candidateLibraryRepository)
      throws PortFailure;

  /**
   * Reload step 1: downloads every hymn into a temporary copy and never touches the cache. Time
   * limit 60 s. A malformed or too-new hymn is skipped and listed in the copy; it does not fail the
   * reload. A failed transfer of any other hymn fails the call and keeps nothing.
   */
  TemporaryLibrary downloadAllToTemporary(ProgressListener listener) throws PortFailure;

  /**
   * Reload step 2: replaces the cache with the temporary copy in one step. Local only, no network,
   * no time limit.
   */
  void swapIn(TemporaryLibrary copy) throws PortFailure;

  /**
   * Records a hymn the app has just written, with its new SHA, so the next save sends the new SHA.
   * Local only. Called by HymnStore after a successful write (same module).
   */
  void recordWritten(Hymn hymn, String newSha);

  /** Removes a hymn the app has just deleted from the cache. Local only. */
  void recordDeleted(String hymnId);

  /** Reads from the cache. No network. */
  List<Hymn> cachedHymns();

  /** Reads one file from the cache. No network. */
  Optional<LibraryFile> cachedFile(String path);
}
