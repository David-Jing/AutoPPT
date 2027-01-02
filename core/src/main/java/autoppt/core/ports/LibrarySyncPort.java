package autoppt.core.ports;

import autoppt.core.model.Hymn;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.ProgressListener;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.Written;
import java.util.List;
import java.util.Optional;

/**
 * Implemented in library (LibrarySync). Used by Startup, Configuration, ServiceBuilder,
 * SetupService and the hymn actions. It never writes to the shared library. "Reset all local hymn
 * edits" is {@link #firstDownload}; {@link #recordWritten} and {@link #recordDeleted} change this
 * computer's copy after a hymn was saved or deleted.
 */
public interface LibrarySyncPort {
  /**
   * Lists the library, downloads only files whose SHA changed, and updates the cache. Time limit 5
   * s. Every file it can read is kept in the cache even when other files are too new or malformed;
   * those are listed in the result. It throws NeedsAppUpdate only when a too-new app.yaml or
   * slide-types.yaml leaves no readable cached copy of that file.
   */
  RefreshResult refresh() throws PortFailure;

  /**
   * First full download (the setup wizard's download step). Reports progress 0..1. Each request has
   * a 5-minute limit, as {@code FileService.LIMIT} is (the download is expected to take about 30
   * s). Uses the saved keys.
   */
  void firstDownload(ProgressListener listener) throws PortFailure;

  /**
   * Checks a CANDIDATE library token and repository with one inexpensive request, before anything
   * is saved. KeyRejected if refused. Time limit 10 s.
   */
  void checkToken(String candidateLibraryToken, String candidateLibraryRepository)
      throws PortFailure;

  /** Reads from the cache. No network. */
  List<Hymn> cachedHymns();

  /** Reads one file from the cache. No network. */
  Optional<LibraryFile> cachedFile(String path);

  /**
   * Puts a hymn file just saved or added into the cache: its exact bytes and new SHA, so the next
   * {@link #cachedHymns()} reads the new version. No network.
   */
  void recordWritten(Written written);

  /** Removes a hymn file just deleted from the cache. No network. */
  void recordDeleted(String path);
}
