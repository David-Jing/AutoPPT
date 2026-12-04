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
   * Lists the library, downloads only files whose SHA changed, and updates the cache. Time limit 5
   * s (FR1.4). Every file it can read is kept in the cache even when other files are too new or
   * malformed; those are listed in the result. It throws NeedsAppUpdate only when a too-new
   * app.yaml or slide-types.yaml leaves no readable cached copy of that file.
   */
  RefreshResult refresh() throws PortFailure;

  /**
   * First full download (wizard step 4). Reports progress 0..1. Time limit 60 s (the NFR3 target
   * stays 30 s). Uses the saved keys.
   */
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
