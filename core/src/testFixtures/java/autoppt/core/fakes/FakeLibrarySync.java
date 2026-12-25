package autoppt.core.fakes;

import autoppt.core.model.Hymn;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.ProgressListener;
import autoppt.core.model.RefreshResult;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** A library with cached files set by the test and scripted failures for each network call. */
public final class FakeLibrarySync implements LibrarySyncPort {

  private final Map<String, LibraryFile> files = new LinkedHashMap<>();
  private final List<Hymn> hymns = new ArrayList<>();
  private final List<String> calls = new ArrayList<>();
  private final FailureScript refresh = new FailureScript();
  private final FailureScript download = new FailureScript();
  private final FailureScript tokenCheck = new FailureScript();
  private RefreshResult refreshResult = new RefreshResult(List.of(), List.of(), List.of());
  private Map<String, LibraryFile> downloadFiles = Map.of();
  private boolean hymnsFail;

  /**
   * Every read of the cached hymns throws an unexpected error until set back to false. Added
   * 2026-12-25, u4-service-builder code-generation, review-01.
   */
  public synchronized void cachedHymnsFail(boolean fail) {
    hymnsFail = fail;
  }

  public FakeLibrarySync withFile(LibraryFile file) {
    files.put(file.path(), file);
    return this;
  }

  public FakeLibrarySync withHymn(Hymn hymn) {
    hymns.add(hymn);
    return this;
  }

  /** The files the first download stores in the cache. */
  public FakeLibrarySync downloads(LibraryFile... toStore) {
    Map<String, LibraryFile> map = new LinkedHashMap<>();
    for (LibraryFile file : toStore) {
      map.put(file.path(), file);
    }
    downloadFiles = map;
    return this;
  }

  public FakeLibrarySync refreshResult(RefreshResult result) {
    refreshResult = result;
    return this;
  }

  public FailureScript refreshFailures() {
    return refresh;
  }

  public FailureScript downloadFailures() {
    return download;
  }

  public FailureScript tokenCheckFailures() {
    return tokenCheck;
  }

  public synchronized List<String> calls() {
    return List.copyOf(calls);
  }

  @Override
  public synchronized RefreshResult refresh() throws PortFailure {
    calls.add("refresh");
    refresh.throwIfScripted();
    return refreshResult;
  }

  @Override
  public void firstDownload(ProgressListener listener) throws PortFailure {
    synchronized (this) {
      calls.add("firstDownload");
    }
    download.throwIfScripted();
    listener.progress(0.5);
    synchronized (this) {
      files.putAll(downloadFiles);
    }
    listener.progress(1.0);
  }

  @Override
  public synchronized void checkToken(String candidateToken, String candidateRepository)
      throws PortFailure {
    calls.add("checkToken " + candidateRepository);
    tokenCheck.throwIfScripted();
  }

  @Override
  public synchronized List<Hymn> cachedHymns() {
    if (hymnsFail) {
      throw new IllegalStateException("cannot read the hymns");
    }
    return List.copyOf(hymns);
  }

  @Override
  public synchronized Optional<LibraryFile> cachedFile(String path) {
    return Optional.ofNullable(files.get(path));
  }
}
