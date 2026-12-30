package autoppt.library;

import autoppt.core.config.Configuration;
import autoppt.core.config.SafeParsing;
import autoppt.core.config.SchemaVersionReader;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PrivateFiles;
import autoppt.core.model.Hymn;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.ProgressListener;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.SkippedFile;
import autoppt.core.model.Written;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import autoppt.library.FileService.Missing;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.inject.Inject;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * The shared library's local cache and its downloads (contracts C1 and C11, functional-spec R8 and
 * R9, performance-design D5 and D7). It only reads the shared library.
 *
 * <p><b>Listing:</b> the branch's latest commit, then the tree of that commit, so the listing and a
 * full download come from one snapshot. <b>Refresh</b>: the listing is compared with the per-file
 * SHA index in the marker; at most 20 changed files are fetched, up to 4 at a time on virtual
 * threads, into {@code library/.staging/}, reusing staged files that already have the listed SHA;
 * more than 20 changed files fetch nothing and return {@code fullDownloadNeeded}. <b>Full
 * download</b>: one archive request for the listed commit; the 302 is followed by hand, without the
 * {@code Authorization} header, only to the archive origin; the archive is read with progress by
 * bytes and no size cap, its single top-level folder stripped, and only regular files under {@code
 * hymns/} and {@code config/} are kept (no links, no {@code ..}). <b>Swap:</b> only when every file
 * has arrived, the marker is renamed to {@code complete.json.swapping}, the staged files are moved
 * in, the new marker is written by temporary file and rename, and the {@code .swapping} file is
 * deleted; a start that finds {@code .swapping} treats the cache as not complete. Staged files are
 * not forced to disk one by one, only the marker is; so the first cache read checks every file the
 * marker lists against its SHA, and a missing or changed file makes the cache not complete, as a
 * missing marker does (re-review N12-01). A too-new or unreadable file never replaces a readable
 * cached copy (R9); one bad hymn is skipped and reported (NFR11.5). <b>Time limits:</b> every
 * request has a 10 s connect timeout and a whole-call limit, after which the request is cancelled:
 * 5 minutes for downloads and listings, 5 s for the token check ({@link FileService}; overrides
 * items 16 to 18). An interrupted thread stops before its next staging write, and a refresh waits
 * for its file tasks.
 *
 * <p>Error mapping (C11): 401, a 404 on the listing, the archive or the token check, and a 403
 * saying the token cannot access the resource are {@code KeyRejected}; a 403 with rate-limit
 * headers and a 429 are {@code RateLimited} with the wait until {@code x-ratelimit-reset}; a 404
 * for one file while the listing works is {@code NotFound} and that file is skipped; 5xx is {@code
 * ServerBusy}; a redirect to any other host is {@code Unexpected} and is not followed; an archive
 * with more than one top-level folder, or a reply that cannot be read, is {@code Malformed}; a
 * timeout is {@code TimedOut}; a network failure is {@code ConnectionLost}.
 */
public final class LibrarySync implements LibrarySyncPort {

  private static final Logger LOG = LoggerFactory.getLogger(LibrarySync.class);

  /** The shared library's branch (team.md: AutoPPTData works on {@code main}). */
  static final String BRANCH = "main";

  /** The most changed files one refresh fetches (review S-04). */
  static final int MAX_REFRESH_FILES = 20;

  /** The most file downloads at once (performance-design D5). */
  static final int PARALLEL_DOWNLOADS = 4;

  /** About the compressed size of a 500-hymn archive; scales the progress without a length. */
  static final long EXPECTED_ARCHIVE_BYTES = 1024L * 1024;

  static final String MARKER = "complete.json";
  static final String SWAPPING = "complete.json.swapping";
  static final String STAGING = ".staging";

  /**
   * A too-new or unreadable copy of these with no readable cached copy blocks the configuration
   * (C1, functional-spec R9).
   */
  private static final Set<String> BLOCKING = Set.of(Configuration.APP, Configuration.SLIDE_TYPES);

  private static final Pattern OWNER = Pattern.compile("[A-Za-z0-9][A-Za-z0-9-]{0,38}");
  private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9._-]{0,99}");

  private final SecretStore secrets;
  private final LibraryEndpoints endpoints;
  private final AppDataLocation location;
  private final PrivateFiles files;
  private final Clock clock;
  private final FileService service;
  private final StagingWriter stagingWriter;
  private final BiConsumer<Level, String> copyLog;
  private final ReentrantLock lock = new ReentrantLock();
  private final Object hymnLock = new Object();
  private List<Hymn> hymns; // guarded by hymnLock; null until read, and after every swap
  private final Object verdictLock = new Object();
  // Guarded by verdictLock: the marker text last checked against the cached files, and the result.
  private String checkedMarker;
  private boolean checkedMarkerMatches;

  /** The cache under {@code location}, reading the token and repository from {@code secrets}. */
  @Inject
  public LibrarySync(
      SecretStore secrets,
      LibraryEndpoints endpoints,
      AppDataLocation location,
      PrivateFiles files) {
    this(secrets, endpoints, location, files, Clock.systemUTC());
  }

  LibrarySync(
      SecretStore secrets,
      LibraryEndpoints endpoints,
      AppDataLocation location,
      PrivateFiles files,
      Clock clock) {
    this(
        secrets,
        endpoints,
        location,
        files,
        clock,
        files::writeAtomicallyUnforced,
        FileService.LIMIT);
  }

  /** For tests: a staging writer and a whole-call limit of their own. */
  LibrarySync(
      SecretStore secrets,
      LibraryEndpoints endpoints,
      AppDataLocation location,
      PrivateFiles files,
      Clock clock,
      StagingWriter stagingWriter,
      Duration limit) {
    this(
        secrets,
        endpoints,
        location,
        files,
        clock,
        stagingWriter,
        limit,
        (level, line) -> LOG.atLevel(level).log("{}", line));
  }

  /**
   * For tests: as above, with a sink for the lines of {@link #recordWritten} and {@link
   * #recordDeleted}, which tests have no log provider for.
   */
  LibrarySync(
      SecretStore secrets,
      LibraryEndpoints endpoints,
      AppDataLocation location,
      PrivateFiles files,
      Clock clock,
      StagingWriter stagingWriter,
      Duration limit,
      BiConsumer<Level, String> copyLog) {
    this.copyLog = Objects.requireNonNull(copyLog, "copyLog");
    this.secrets = Objects.requireNonNull(secrets, "secret store");
    this.endpoints = Objects.requireNonNull(endpoints, "endpoints");
    this.location = Objects.requireNonNull(location, "location");
    this.files = Objects.requireNonNull(files, "files");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.stagingWriter = Objects.requireNonNull(stagingWriter, "stagingWriter");
    this.service = new FileService(clock, limit);
  }

  /**
   * Writes one file into {@code .staging}. In the app it is {@link
   * PrivateFiles#writeAtomicallyUnforced}: staged files are disposable and checked by SHA, so they
   * are not forced to disk one by one (re-review N12-01); a test puts in a write that fails or is
   * held (review R7-04).
   */
  @FunctionalInterface
  interface StagingWriter {
    void write(Path target, byte[] content) throws IOException;
  }

  record Repository(String owner, String name) {
    static Repository parse(String value) throws PortFailure {
      String[] parts = value == null ? new String[0] : value.trim().split("/", -1);
      if (parts.length != 2
          || !OWNER.matcher(parts[0]).matches()
          || !NAME.matcher(parts[1]).matches()) {
        throw new PortFailure(Kind.KeyRejected, "LIBRARY_REPOSITORY_INVALID");
      }
      return new Repository(parts[0], parts[1]);
    }
  }

  /** The saved key and repository; {@code HymnStore} reads them the same way. */
  record Access(String token, Repository repository) {
    @Override
    public String toString() {
      return "Access[[removed]]";
    }
  }

  private record Commit(String sha, String treeSha) {}

  private record Listing(Commit commit, Map<String, String> files) {}

  private record Fetched(
      Listing listing, Set<String> staged, Set<String> notFound, Set<String> removed) {}

  private record Archive(Commit commit, Map<String, String> files) {}

  /**
   * The blocking configuration files stored with no readable copy (R9). Both kinds end as {@code
   * NeedsAppUpdate}, which start-up shows as Update required (UR): R9 and screen UR treat a too-new
   * and an unreadable {@code app.yaml} or {@code slide-types.yaml} alike. The code tells them apart
   * in the log.
   */
  private static final class Blocking {
    private boolean tooNew;
    private boolean unreadable;

    void add(String path, Kind problem) {
      if (!BLOCKING.contains(path)) {
        return;
      }
      if (problem == Kind.NeedsAppUpdate) {
        tooNew = true;
      } else {
        unreadable = true;
      }
    }

    void throwIfAny() throws PortFailure {
      if (tooNew) {
        throw new PortFailure(Kind.NeedsAppUpdate, "LIBRARY_CONFIG_TOO_NEW");
      }
      if (unreadable) {
        throw new PortFailure(Kind.NeedsAppUpdate, "LIBRARY_CONFIG_UNREADABLE");
      }
    }
  }

  // ---------------------------------------------------------------- refresh

  @Override
  public RefreshResult refresh() throws PortFailure {
    lock.lock();
    long start = System.nanoTime();
    try {
      Optional<CacheMarker> marker = completeMarker();
      if (marker.isEmpty()) {
        LOG.info("library call=refresh result=not-complete");
        return RefreshResult.needsFullDownload();
      }
      Access access = savedAccess();
      Optional<Fetched> fetched = fetchChanges(access, marker.get());
      if (fetched.isEmpty()) {
        LOG.info("library call=refresh result=full-download-needed ms={}", millisSince(start));
        return RefreshResult.needsFullDownload();
      }
      RefreshResult result = applyRefresh(marker.get(), fetched.get());
      LOG.info(
          "library call=refresh changed={} skipped={} ms={}",
          result.changedPaths().size(),
          result.skipped().size(),
          millisSince(start));
      return result;
    } catch (PortFailure failure) {
      logFailure("refresh", failure, start);
      throw failure;
    } finally {
      lock.unlock();
    }
  }

  private Optional<Fetched> fetchChanges(Access access, CacheMarker marker) throws PortFailure {
    Listing listing = listing(access);
    Set<String> changed = new TreeSet<>();
    listing
        .files()
        .forEach(
            (path, sha) -> {
              if (!sha.equals(marker.files().get(path))) {
                changed.add(path);
              }
            });
    Set<String> removed = new TreeSet<>(marker.files().keySet());
    removed.removeAll(listing.files().keySet());
    if (changed.size() > MAX_REFRESH_FILES) {
      return Optional.empty();
    }
    Set<String> notFound = stageFiles(access, listing, changed);
    Set<String> staged = new TreeSet<>(changed);
    staged.removeAll(notFound);
    return Optional.of(new Fetched(listing, staged, notFound, removed));
  }

  /** Fetches the changed files not already staged; returns the ones the service does not have. */
  private Set<String> stageFiles(Access access, Listing listing, Set<String> paths)
      throws PortFailure {
    List<String> toFetch = new ArrayList<>();
    for (String path : paths) {
      if (!isStaged(path, listing.files().get(path))) {
        toFetch.add(path);
      }
    }
    if (toFetch.isEmpty()) {
      return Set.of();
    }
    try {
      for (String path : toFetch) {
        stopIfCancelled();
        ensureFolder(staging(path).getParent());
      }
    } catch (IOException e) {
      throw new PortFailure(Kind.Unexpected, "LIBRARY_DISK", e);
    }
    Set<String> notFound = ConcurrentHashMap.newKeySet();
    Semaphore permits = new Semaphore(PARALLEL_DOWNLOADS);
    ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
    try {
      List<Future<Void>> downloads = new ArrayList<>();
      for (String path : toFetch) {
        String sha = listing.files().get(path);
        downloads.add(
            pool.submit(
                () -> {
                  permits.acquire();
                  try {
                    if (!fetchFile(access, path, sha)) {
                      notFound.add(path);
                    }
                  } finally {
                    permits.release();
                  }
                  return null;
                }));
      }
      for (Future<Void> download : downloads) {
        try {
          download.get();
        } catch (ExecutionException e) {
          pool.shutdownNow();
          throw asFailure(e.getCause());
        }
      }
    } catch (InterruptedException e) {
      pool.shutdownNow();
      Thread.currentThread().interrupt();
      throw new PortFailure(Kind.TimedOut, "LIBRARY_REFRESH_CANCELLED");
    } finally {
      // close() waits for every download task to end, also after shutdownNow() and on an
      // interrupted thread, so no task outlives the refresh (review R7-04).
      pool.close();
    }
    return notFound;
  }

  /** Fetches one file by its SHA into staging; false when the service does not have it. */
  private boolean fetchFile(Access access, String path, String sha)
      throws PortFailure, IOException {
    String code = "LIBRARY_FILE";
    HttpRequest request =
        service
            .apiRequest(api(access, "git/blobs/" + sha), access.token())
            .setHeader("Accept", "application/vnd.github.raw+json")
            .build();
    HttpResponse<byte[]> reply = service.send(request, code);
    if (reply.statusCode() == 404) {
      return false;
    }
    service.requireOk(code, reply, Missing.NOT_FOUND);
    byte[] content = reply.body();
    if (!LibraryPaths.blobSha(content).equals(sha)) {
      throw new PortFailure(Kind.Malformed, code + "_SHA_MISMATCH");
    }
    stopIfCancelled();
    stagingWriter.write(staging(path), content);
    return true;
  }

  private boolean isStaged(String path, String sha) {
    Path staged = staging(path);
    try {
      return Files.isRegularFile(staged)
          && LibraryPaths.blobSha(Files.readAllBytes(staged)).equals(sha);
    } catch (IOException e) {
      return false;
    }
  }

  private RefreshResult applyRefresh(CacheMarker marker, Fetched fetched) throws PortFailure {
    Map<String, String> index = new TreeMap<>(marker.files());
    List<String> moves = new ArrayList<>();
    List<String> deletions = new ArrayList<>(fetched.removed());
    List<String> stored = new ArrayList<>();
    List<SkippedFile> skipped = new ArrayList<>();
    List<String> tooNew = new ArrayList<>();
    Set<String> keptStaged = new HashSet<>();
    Blocking blocking = new Blocking();
    for (String path : fetched.staged()) {
      String sha = fetched.listing().files().get(path);
      Optional<Kind> problem = problem(path, readFile(staging(path)));
      if (problem.isEmpty()) {
        moves.add(path);
        index.put(path, sha);
        stored.add(path);
        continue;
      }
      skipped.add(new SkippedFile(path, problem.get()));
      if (problem.get() == Kind.NeedsAppUpdate) {
        tooNew.add(path);
      }
      if (hasReadableCopy(path, marker) || LibraryPaths.isHymn(path)) {
        // The readable copy stays; the staged file is kept so the next refresh needs no download.
        keptStaged.add(path);
        continue;
      }
      // A configuration file with no readable copy is stored, so the configuration reports it (R9).
      moves.add(path);
      index.put(path, sha);
      blocking.add(path, problem.get());
    }
    fetched.notFound().forEach(path -> skipped.add(new SkippedFile(path, Kind.NotFound)));
    fetched.removed().forEach(index::remove);
    if (!moves.isEmpty() || !deletions.isEmpty()) {
      swap(
          moves,
          deletions,
          new CacheMarker(
              fetched.listing().commit().sha(),
              fetched.listing().commit().treeSha(),
              clock.instant(),
              index));
    }
    cleanStaging(keptStaged);
    blocking.throwIfAny();
    return new RefreshResult(stored, skipped, tooNew);
  }

  // ---------------------------------------------------------------- full download

  @Override
  public void firstDownload(ProgressListener listener) throws PortFailure {
    Objects.requireNonNull(listener, "listener");
    lock.lock();
    long start = System.nanoTime();
    try {
      Access access = savedAccess();
      Optional<CacheMarker> existing = completeMarker();
      listener.progress(0.0);
      Archive archive = downloadArchive(access, listener);
      Blocking blocking = applyFull(existing, archive);
      listener.progress(1.0);
      LOG.info("library call=download files={} ms={}", archive.files().size(), millisSince(start));
      blocking.throwIfAny();
    } catch (PortFailure failure) {
      logFailure("download", failure, start);
      throw failure;
    } finally {
      lock.unlock();
    }
  }

  private Archive downloadArchive(Access access, ProgressListener listener) throws PortFailure {
    Commit commit = commit(access, "LIBRARY_DOWNLOAD");
    byte[] bytes = archiveBytes(access, commit, listener);
    Map<String, byte[]> kept = ArchiveExtractor.extract(bytes);
    Map<String, String> shas = new TreeMap<>();
    try {
      stopIfCancelled();
      resetStaging();
      for (Map.Entry<String, byte[]> file : kept.entrySet()) {
        stopIfCancelled();
        ensureFolder(staging(file.getKey()).getParent());
        stagingWriter.write(staging(file.getKey()), file.getValue());
        shas.put(file.getKey(), LibraryPaths.blobSha(file.getValue()));
      }
    } catch (IOException e) {
      throw new PortFailure(Kind.Unexpected, "LIBRARY_DISK", e);
    }
    listener.progress(0.95);
    return new Archive(commit, shas);
  }

  private byte[] archiveBytes(Access access, Commit commit, ProgressListener listener)
      throws PortFailure {
    ProgressBody.Progress progress =
        (received, total) -> listener.progress(0.05 + 0.85 * downloadedPart(received, total));
    URI tarball = api(access, "tarball/" + commit.sha());
    HttpRequest request = service.apiRequest(tarball, access.token()).build();
    // No progress from this reply: it is normally the 302, and its body is not the archive.
    HttpResponse<byte[]> reply = service.send(request, "LIBRARY_DOWNLOAD");
    int status = reply.statusCode();
    if (status == 200) {
      return reply.body();
    }
    if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308) {
      throw service.failure("LIBRARY_DOWNLOAD", reply, Missing.KEY_REJECTED);
    }
    URI target = redirectTarget(tarball, reply);
    // Followed by hand and without the Authorization header: the link carries its own access.
    HttpRequest follow = service.plainRequest(target).build();
    HttpResponse<byte[]> archive =
        service.send(follow, new ProgressBody(progress), "LIBRARY_ARCHIVE");
    service.requireOk("LIBRARY_ARCHIVE", archive, Missing.KEY_REJECTED);
    return archive.body();
  }

  /**
   * The part of the archive read so far, from 0 to 1. With a {@code Content-Length} it is exact.
   * Without one (the archive is usually sent in chunks) it grows towards 1 as bytes arrive,
   * reaching one half at {@link #EXPECTED_ARCHIVE_BYTES}, so the bar moves by bytes read.
   */
  static double downloadedPart(long received, OptionalLong total) {
    if (total.isPresent() && total.getAsLong() > 0) {
      return Math.min(1.0, (double) received / total.getAsLong());
    }
    return (double) received / (received + EXPECTED_ARCHIVE_BYTES);
  }

  private URI redirectTarget(URI from, HttpResponse<byte[]> reply) throws PortFailure {
    String location =
        reply
            .headers()
            .firstValue("Location")
            .orElseThrow(() -> new PortFailure(Kind.Malformed, "LIBRARY_DOWNLOAD_NO_LOCATION"));
    URI target;
    try {
      target = from.resolve(location);
    } catch (IllegalArgumentException e) {
      throw new PortFailure(Kind.Malformed, "LIBRARY_DOWNLOAD_BAD_LOCATION");
    }
    if (!endpoints.isArchiveOrigin(target)) {
      throw new PortFailure(Kind.Unexpected, "LIBRARY_DOWNLOAD_REDIRECT_REFUSED");
    }
    return target;
  }

  /** Swaps the downloaded set in; returns the blocking configuration files it stored. */
  private Blocking applyFull(Optional<CacheMarker> existing, Archive archive) throws PortFailure {
    Map<String, String> index = new TreeMap<>();
    List<String> moves = new ArrayList<>();
    Set<String> keepOld = new HashSet<>();
    Blocking blocking = new Blocking();
    for (Map.Entry<String, String> file : archive.files().entrySet()) {
      String path = file.getKey();
      Optional<Kind> problem = problem(path, readFile(staging(path)));
      if (problem.isEmpty()) {
        moves.add(path);
        index.put(path, file.getValue());
      } else if (existing.isPresent() && hasReadableCopy(path, existing.get())) {
        keepOld.add(path);
        index.put(path, existing.get().files().get(path));
      } else if (!LibraryPaths.isHymn(path)) {
        // A configuration file with no readable copy is stored, so the configuration reports it.
        moves.add(path);
        index.put(path, file.getValue());
        blocking.add(path, problem.get());
      }
    }
    Set<String> deletions = cachedPaths();
    deletions.removeAll(keepOld);
    deletions.removeAll(moves);
    swap(
        moves,
        deletions,
        new CacheMarker(
            archive.commit().sha(), archive.commit().treeSha(), clock.instant(), index));
    cleanStaging(Set.of());
    return blocking;
  }

  // ---------------------------------------------------------------- a hymn saved or deleted

  @Override
  public void recordWritten(Written written) {
    String path = written.path();
    changeCopy(
        "record-written",
        path,
        index -> {
          ensureFolder(cache(path).getParent());
          files.writeAtomically(cache(path), written.content());
          index.put(path, written.sha());
        });
  }

  @Override
  public void recordDeleted(String path) {
    changeCopy(
        "record-deleted",
        path,
        index -> {
          Files.deleteIfExists(cache(path));
          index.remove(path);
        });
  }

  /** A change to one hymn file of the cache and to its entry in the marker's index. */
  @FunctionalInterface
  private interface CopyChange {
    void apply(Map<String, String> index) throws IOException;
  }

  /**
   * Changes the hymn file, then the marker, so the next {@link #cachedHymns()} reads the change (U5
   * performance-design D4; security-design S6). No request is sent. A file error is logged and not
   * thrown: the shared library already has the change, so the caller must not report a failure. A
   * copy left part way is repaired by the next refresh or start. Added 2026-12-30,
   * u5-hymns-and-sharing code-generation, Step 12.
   *
   * @throws IllegalArgumentException when the path is not a hymn file
   */
  private void changeCopy(String call, String path, CopyChange change) {
    if (!LibraryPaths.isHymn(path)) {
      throw new IllegalArgumentException("not a hymn file");
    }
    lock.lock();
    try {
      Optional<CacheMarker> marker = completeMarker();
      if (marker.isEmpty()) {
        // Nothing to keep up to date: the next start runs the full download.
        copyLog.accept(Level.WARN, "library call=" + call + " path=" + path + " kind=NotComplete");
        return;
      }
      Map<String, String> index = new TreeMap<>(marker.get().files());
      change.apply(index);
      byte[] json =
          new CacheMarker(marker.get().commitSha(), marker.get().treeSha(), clock.instant(), index)
              .toJson();
      files.writeAtomically(location.libraryFolder().resolve(MARKER), json);
      markerChecked(json);
    } catch (IOException e) {
      copyLog.accept(
          Level.WARN,
          "library call="
              + call
              + " path="
              + path
              + " kind="
              + Kind.Unexpected
              + " code=LIBRARY_DISK cause="
              + e.getClass().getSimpleName());
    } finally {
      synchronized (hymnLock) {
        hymns = null;
      }
      lock.unlock();
    }
  }

  // ---------------------------------------------------------------- token check and listing

  @Override
  public void checkToken(String candidateLibraryToken, String candidateLibraryRepository)
      throws PortFailure {
    long start = System.nanoTime();
    try {
      if (candidateLibraryToken == null || candidateLibraryToken.isBlank()) {
        throw new PortFailure(Kind.KeyRejected, "LIBRARY_TOKEN_EMPTY");
      }
      Access access =
          new Access(candidateLibraryToken, Repository.parse(candidateLibraryRepository));
      HttpResponse<byte[]> reply =
          service.send(
              FileService.apiRequest(
                      api(access, "commits/" + BRANCH),
                      access.token(),
                      FileService.TOKEN_CHECK_LIMIT)
                  .build(),
              "LIBRARY_TOKEN_CHECK");
      service.requireOk("LIBRARY_TOKEN_CHECK", reply, Missing.KEY_REJECTED);
      LOG.info("library call=token-check ms={}", millisSince(start));
    } catch (PortFailure failure) {
      logFailure("token-check", failure, start);
      throw failure;
    }
  }

  private Commit commit(Access access, String code) throws PortFailure {
    HttpResponse<byte[]> reply =
        service.send(
            service.apiRequest(api(access, "commits/" + BRANCH), access.token()).build(), code);
    JsonNode root = service.json(code, reply, Missing.KEY_REJECTED);
    reply
        .headers()
        .firstValue("x-ratelimit-remaining")
        .ifPresent(left -> LOG.info("library call={} ratelimit-remaining={}", code, left));
    String sha = root.path("sha").asText("");
    String treeSha = root.path("commit").path("tree").path("sha").asText("");
    if (!LibraryPaths.isSha(sha) || !LibraryPaths.isSha(treeSha)) {
      throw new PortFailure(Kind.Malformed, code + "_MALFORMED");
    }
    return new Commit(sha, treeSha);
  }

  private Listing listing(Access access) throws PortFailure {
    String code = "LIBRARY_LIST";
    Commit commit = commit(access, code);
    HttpResponse<byte[]> reply =
        service.send(
            service
                .apiRequest(
                    api(access, "git/trees/" + commit.treeSha() + "?recursive=1"), access.token())
                .build(),
            code);
    JsonNode root = service.json(code, reply, Missing.KEY_REJECTED);
    if (root.path("truncated").asBoolean(false)) {
      throw new PortFailure(Kind.Malformed, code + "_TRUNCATED");
    }
    Map<String, String> listed = new TreeMap<>();
    for (JsonNode entry : root.path("tree")) {
      String path = entry.path("path").asText("");
      String sha = entry.path("sha").asText("");
      if ("blob".equals(entry.path("type").asText(""))
          && LibraryPaths.isKept(path)
          && LibraryPaths.isSha(sha)) {
        listed.put(path, sha);
      }
    }
    return new Listing(commit, listed);
  }

  private URI api(Access access, String rest) {
    return address(endpoints, access, rest);
  }

  /** The address of {@code rest} in the repository. */
  static URI address(LibraryEndpoints endpoints, Access access, String rest) {
    Repository repository = access.repository();
    return endpoints
        .api()
        .resolve("repos/" + repository.owner() + "/" + repository.name() + "/" + rest);
  }

  private Access savedAccess() throws PortFailure {
    return savedAccess(secrets);
  }

  /** The key and repository read from {@code secrets} for one call. */
  static Access savedAccess(SecretStore secrets) throws PortFailure {
    SetupKeys keys =
        secrets
            .load()
            .map(Secrets::keys)
            .orElseThrow(() -> new PortFailure(Kind.KeyRejected, "LIBRARY_KEYS_MISSING"));
    return new Access(keys.libraryToken(), Repository.parse(keys.libraryRepository()));
  }

  // ---------------------------------------------------------------- the cache readers

  /**
   * True when the cache is complete: the marker exists and can be read, no {@code
   * complete.json.swapping} is left from a swap that did not finish (R8, verification N-4), and
   * every file the marker lists has the listed SHA. Start-up runs the full download otherwise.
   */
  public boolean cacheComplete() {
    return completeMarker().isPresent();
  }

  @Override
  public List<Hymn> cachedHymns() {
    synchronized (hymnLock) {
      if (hymns != null) {
        return hymns;
      }
      Optional<CacheMarker> marker = completeMarker();
      if (marker.isEmpty()) {
        return List.of();
      }
      List<Hymn> read = new ArrayList<>();
      for (Map.Entry<String, String> file : marker.get().files().entrySet()) {
        if (!LibraryPaths.isHymn(file.getKey())) {
          continue;
        }
        try {
          read.add(HymnFile.parse(file.getKey(), readFile(cache(file.getKey())), file.getValue()));
        } catch (PortFailure failure) {
          LOG.warn("library cached hymn unreadable code={}", failure.code());
        }
      }
      hymns = List.copyOf(read);
      return hymns;
    }
  }

  @Override
  public Optional<LibraryFile> cachedFile(String path) {
    Optional<CacheMarker> marker = completeMarker();
    String sha = marker.map(m -> m.files().get(path)).orElse(null);
    if (sha == null) {
      return Optional.empty();
    }
    try {
      String text = new String(Files.readAllBytes(cache(path)), StandardCharsets.UTF_8);
      return Optional.of(new LibraryFile(path, sha, schemaVersion(path, text), text));
    } catch (IOException e) {
      LOG.warn("library cached file unreadable");
      return Optional.empty();
    }
  }

  private static int schemaVersion(String path, String text) {
    String yaml = LibraryPaths.isHymn(path) ? HymnFile.frontMatter(text).orElse("") : text;
    try {
      JsonNode root = SafeParsing.yaml().readTree(yaml);
      return root == null ? 0 : root.path("schemaVersion").asInt(0);
    } catch (IOException | RuntimeException e) {
      return 0;
    }
  }

  /**
   * The marker of a complete cache, or empty. Besides the marker checks of {@link #cacheComplete},
   * every file the marker lists must be in the cache with the listed blob SHA: staged files are not
   * forced to disk, so after a crash the forced marker can list a file whose content never arrived.
   * The files are checked once for each marker text and the result kept, so later reads cost one
   * marker read.
   */
  private Optional<CacheMarker> completeMarker() {
    Path library = location.libraryFolder();
    Path marker = library.resolve(MARKER);
    if (Files.exists(library.resolve(SWAPPING)) || !Files.isRegularFile(marker)) {
      return Optional.empty();
    }
    String text;
    try {
      text = Files.readString(marker, StandardCharsets.UTF_8);
    } catch (IOException e) {
      return Optional.empty();
    }
    Optional<CacheMarker> parsed = CacheMarker.parse(text);
    if (parsed.isEmpty()) {
      return parsed;
    }
    synchronized (verdictLock) {
      if (!text.equals(checkedMarker)) {
        checkedMarkerMatches = filesMatch(parsed.get());
        checkedMarker = text;
        if (!checkedMarkerMatches) {
          LOG.warn("library cache files do not match the marker; the cache is not complete");
        }
      }
      return checkedMarkerMatches ? parsed : Optional.empty();
    }
  }

  /** True when every file the marker lists is in the cache with the listed blob SHA. */
  private boolean filesMatch(CacheMarker marker) {
    for (Map.Entry<String, String> file : marker.files().entrySet()) {
      Path path = cache(file.getKey());
      try {
        if (!Files.isRegularFile(path)
            || !LibraryPaths.blobSha(Files.readAllBytes(path)).equals(file.getValue())) {
          return false;
        }
      } catch (IOException e) {
        return false;
      }
    }
    return true;
  }

  /** Keeps a marker this process has just written, over files it has just put in, as checked. */
  private void markerChecked(byte[] json) {
    synchronized (verdictLock) {
      checkedMarker = new String(json, StandardCharsets.UTF_8);
      checkedMarkerMatches = true;
    }
  }

  // ---------------------------------------------------------------- files

  /**
   * What is wrong with a file's content, if anything: {@code Malformed} or {@code NeedsAppUpdate}.
   */
  private static Optional<Kind> problem(String path, byte[] content) {
    try {
      if (LibraryPaths.isHymn(path)) {
        HymnFile.parse(path, content, "0".repeat(40));
      } else {
        new SchemaVersionReader()
            .readYaml(new String(content, StandardCharsets.UTF_8), Configuration.KNOWN_VERSION);
      }
      return Optional.empty();
    } catch (PortFailure failure) {
      return Optional.of(
          failure.kind() == Kind.NeedsAppUpdate ? Kind.NeedsAppUpdate : Kind.Malformed);
    }
  }

  private boolean hasReadableCopy(String path, CacheMarker marker) {
    if (!marker.files().containsKey(path) || !Files.isRegularFile(cache(path))) {
      return false;
    }
    try {
      return problem(path, readFile(cache(path))).isEmpty();
    } catch (PortFailure failure) {
      return false;
    }
  }

  /**
   * The swap of R8: the old marker is renamed to {@code complete.json.swapping}, the files are
   * deleted and moved in, the new marker is written by temporary file and rename, and the {@code
   * .swapping} file is deleted. A failure part way leaves {@code .swapping}, so the cache counts as
   * not complete and the next start runs the full download. The moves are renames and the moved
   * files are not synced first: a crash that loses their content leaves a marker over files with
   * the wrong SHA, which the next start's check finds ({@link #completeMarker}).
   */
  private void swap(Collection<String> moves, Collection<String> deletions, CacheMarker marker)
      throws PortFailure {
    Path library = location.libraryFolder();
    Path current = library.resolve(MARKER);
    Path swapping = library.resolve(SWAPPING);
    // Checked once before the swap starts, not between its moves: stopping part way would leave
    // the cache not complete, which costs a full download.
    stopIfCancelled();
    try {
      if (Files.exists(current)) {
        Files.move(
            current, swapping, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      }
      for (String path : deletions) {
        Files.deleteIfExists(cache(path));
      }
      for (String path : moves) {
        ensureFolder(cache(path).getParent());
        Files.move(
            staging(path),
            cache(path),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING);
      }
      byte[] json = marker.toJson();
      files.writeAtomically(current, json);
      markerChecked(json);
      Files.deleteIfExists(swapping);
    } catch (IOException e) {
      throw new PortFailure(Kind.Unexpected, "LIBRARY_SWAP_FAILED", e);
    } finally {
      synchronized (hymnLock) {
        hymns = null;
      }
    }
  }

  /** Every file now in the cache's hymns and config folders, as library paths. */
  private Set<String> cachedPaths() throws PortFailure {
    Path library = location.libraryFolder();
    Set<String> paths = new TreeSet<>();
    for (String folder : List.of("hymns", "config")) {
      Path root = library.resolve(folder);
      if (!Files.isDirectory(root)) {
        continue;
      }
      try (Stream<Path> walk = Files.walk(root)) {
        walk.filter(Files::isRegularFile)
            .map(p -> library.relativize(p).toString().replace('\\', '/'))
            .forEach(paths::add);
      } catch (IOException e) {
        throw new PortFailure(Kind.Unexpected, "LIBRARY_DISK", e);
      }
    }
    return paths;
  }

  private void resetStaging() throws IOException {
    deleteTree(location.libraryFolder().resolve(STAGING));
    ensureFolder(location.libraryFolder().resolve(STAGING));
  }

  /** Deletes every staged file except the given library paths. */
  private void cleanStaging(Set<String> keep) {
    Path root = location.libraryFolder().resolve(STAGING);
    if (!Files.isDirectory(root)) {
      return;
    }
    try (Stream<Path> walk = Files.walk(root)) {
      List<Path> stale =
          walk.filter(Files::isRegularFile)
              .filter(p -> !keep.contains(root.relativize(p).toString().replace('\\', '/')))
              .toList();
      for (Path path : stale) {
        Files.deleteIfExists(path);
      }
    } catch (IOException e) {
      // Stale staged files cost only space; a later full download clears them.
      LOG.warn("library staging cleanup failed");
    }
  }

  private static void deleteTree(Path root) throws IOException {
    if (!Files.exists(root)) {
      return;
    }
    try (Stream<Path> walk = Files.walk(root)) {
      for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(path);
      }
    }
  }

  /** Creates each missing folder from the library folder down, owner-only (security-design S1). */
  private void ensureFolder(Path folder) throws IOException {
    Path library = location.libraryFolder();
    if (!Files.isDirectory(library)) {
      files.ownerOnlyFolder(library);
    }
    Path current = library;
    for (Path name : library.relativize(folder)) {
      current = current.resolve(name);
      if (!Files.isDirectory(current)) {
        files.ownerOnlyFolder(current);
      }
    }
  }

  private Path staging(String path) {
    return location.libraryFolder().resolve(STAGING).resolve(path);
  }

  private Path cache(String path) {
    return location.libraryFolder().resolve(path);
  }

  private static byte[] readFile(Path path) throws PortFailure {
    try {
      return Files.readAllBytes(path);
    } catch (IOException e) {
      throw new PortFailure(Kind.Unexpected, "LIBRARY_DISK", e);
    }
  }

  /**
   * Stops a cancelled download before its next change to the disk (review R7-04). An interrupt (for
   * example the app closing) need not stop a file write, so the download checks before each step
   * that writes. The interrupt flag is kept.
   */
  private static void stopIfCancelled() throws PortFailure {
    if (Thread.currentThread().isInterrupted()) {
      throw new PortFailure(Kind.TimedOut, "LIBRARY_CANCELLED");
    }
  }

  private static PortFailure asFailure(Throwable cause) {
    if (cause instanceof PortFailure failure) {
      return failure;
    }
    if (cause instanceof IOException) {
      return new PortFailure(Kind.Unexpected, "LIBRARY_DISK", cause);
    }
    return new PortFailure(Kind.Unexpected, "LIBRARY_UNEXPECTED", cause);
  }

  private static void logFailure(String call, PortFailure failure, long start) {
    LOG.info(
        "library call={} kind={} code={} ms={}",
        call,
        failure.kind(),
        failure.code(),
        millisSince(start));
  }

  private static long millisSince(long start) {
    return (System.nanoTime() - start) / 1_000_000;
  }
}
