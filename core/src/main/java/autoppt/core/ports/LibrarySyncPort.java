package autoppt.core.ports;

import autoppt.core.model.Hymn;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.ProgressListener;
import autoppt.core.model.RefreshResult;
import java.util.List;
import java.util.Optional;

/**
 * Implemented in library (LibrarySync). Used by Startup, Configuration, ServiceBuilder and
 * SetupService. It never writes to the shared library. U5 adds the Reload all hymns steps and the
 * hymn-write bookkeeping when it builds them (changed 2026-12-06, simplification).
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

  /** Reads from the cache. No network. */
  List<Hymn> cachedHymns();

  /** Reads one file from the cache. No network. */
  Optional<LibraryFile> cachedFile(String path);
}
