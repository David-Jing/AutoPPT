package autoppt.library;

import autoppt.core.config.Configuration;
import autoppt.core.config.SafeParsing;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PrivateFiles;
import autoppt.core.http.LimitedBodyHandler;
import autoppt.core.model.Hymn;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.ProgressListener;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.SkippedFile;
import autoppt.core.model.TemporaryLibrary;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import autoppt.core.time.CallDeadline;
import autoppt.core.time.TimeLimits;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The shared library's local cache and its sync (contracts C1 and C11, functional-spec R6 and R8,
 * performance-design D5; changed 2026-12-06, simplification). It only reads the shared library.
 *
 * <p>Each sync, on the first start and on every later start, makes one archive request ({@code
 * tarball/main}); the redirect is followed by hand, without the {@code Authorization} header, only
 * to the archive origin. The archive is read by {@link ArchiveExtractor}. The configuration files
 * are checked by loading them as the app does; a hymn that cannot be read is skipped and reported.
 * The files are written to a temporary folder next to the cache folder, the old cache folder is
 * deleted, and the temporary folder is renamed to the cache folder. A failure before the delete
 * leaves the old cache as it was. If the app stops between the delete and the rename, the next
 * start finds no cache and runs the first download again; a leftover temporary folder is deleted
 * first.
 *
 * <p>Error mapping (C11): 401, a 404 on the archive or the token check, and a 403 saying the token
 * cannot access the resource are {@code KeyRejected}; a 403 with rate-limit headers and a 429 are
 * {@code RateLimited}; 5xx is {@code ServerBusy}; a redirect to any other host is {@code
 * Unexpected} and is not followed; an archive that cannot be read is {@code Malformed}; a too-new
 * configuration file is {@code NeedsAppUpdate}; the limit is {@code TimedOut}; a network failure is
 * {@code ConnectionLost}.
 */
public final class LibrarySync implements LibrarySyncPort {

  private static final Logger LOG = LoggerFactory.getLogger(LibrarySync.class);

  /** The shared library's branch (team.md: AutoPPTData works on {@code main}). */
  static final String BRANCH = "main";

  /** The archive's cap on the HTTP body; removed with the body handler in S6. */
  static final long ARCHIVE_LIMIT_BYTES = 50L * 1024 * 1024;

  /** About the compressed size of a 500-hymn archive; scales the progress without a length. */
  static final long EXPECTED_ARCHIVE_BYTES = 1024L * 1024;

  /** The temporary folder a sync writes, next to the cache folder. */
  static final String DOWNLOAD_FOLDER = "library-download";

  private static final Pattern OWNER = Pattern.compile("[A-Za-z0-9][A-Za-z0-9-]{0,38}");
  private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9._-]{0,99}");

  private final SecretStore secrets;
  private final LibraryEndpoints endpoints;
  private final TimeLimits limits;
  private final AppDataLocation location;
  private final PrivateFiles files;
  private final FileService service;
  private final ReentrantLock lock = new ReentrantLock();
  private final Object hymnLock = new Object();
  private List<Hymn> hymns; // guarded by hymnLock; null until read, and after every sync

  /** The cache under {@code location}, reading the token and repository from {@code secrets}. */
  @Inject
  public LibrarySync(
      SecretStore secrets,
      LibraryEndpoints endpoints,
      TimeLimits limits,
      AppDataLocation location,
      PrivateFiles files) {
    this(secrets, endpoints, limits, location, files, Clock.systemUTC());
  }

  LibrarySync(
      SecretStore secrets,
      LibraryEndpoints endpoints,
      TimeLimits limits,
      AppDataLocation location,
      PrivateFiles files,
      Clock clock) {
    this.secrets = Objects.requireNonNull(secrets, "secret store");
    this.endpoints = Objects.requireNonNull(endpoints, "endpoints");
    this.limits = Objects.requireNonNull(limits, "limits");
    this.location = Objects.requireNonNull(location, "location");
    this.files = Objects.requireNonNull(files, "files");
    this.service = new FileService(limits.quickCheck(), Objects.requireNonNull(clock, "clock"));
  }

  private record Repository(String owner, String name) {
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

  private record Access(String token, Repository repository) {
    @Override
    public String toString() {
      return "Access[[removed]]";
    }
  }

  // ---------------------------------------------------------------- the sync

  @Override
  public RefreshResult refresh() throws PortFailure {
    return sync(ProgressListener.none());
  }

  @Override
  public void firstDownload(ProgressListener listener) throws PortFailure {
    sync(Objects.requireNonNull(listener, "listener"));
  }

  private RefreshResult sync(ProgressListener listener) throws PortFailure {
    lock.lock();
    long start = System.nanoTime();
    Path download = location.root().resolve(DOWNLOAD_FOLDER);
    try {
      Access access = savedAccess();
      deleteTree(download);
      listener.progress(0.0);
      byte[] archive =
          CallDeadline.run(
              limits.fullDownload(), "LIBRARY_DOWNLOAD", () -> archiveBytes(access, listener));
      Map<String, byte[]> archived = ArchiveExtractor.extract(archive);
      checkConfiguration(archived);
      List<SkippedFile> skipped = new ArrayList<>();
      List<Hymn> read = new ArrayList<>();
      writeFolder(download, archived, skipped, read);
      replaceCache(download);
      synchronized (hymnLock) {
        hymns = List.copyOf(read);
      }
      listener.progress(1.0);
      LOG.info(
          "library call=sync files={} skipped={} ms={}",
          archived.size(),
          skipped.size(),
          millisSince(start));
      List<String> tooNew =
          skipped.stream()
              .filter(s -> s.reason() == Kind.NeedsAppUpdate)
              .map(SkippedFile::path)
              .toList();
      return new RefreshResult(skipped, tooNew);
    } catch (PortFailure failure) {
      deleteQuietly(download);
      LOG.info(
          "library call=sync kind={} code={} ms={}",
          failure.kind(),
          failure.code(),
          millisSince(start));
      throw failure;
    } catch (IOException e) {
      deleteQuietly(download);
      throw new PortFailure(Kind.Unexpected, "LIBRARY_DISK", e);
    } finally {
      lock.unlock();
    }
  }

  /** Loads the archive's configuration files as the app does; a failure stops the sync. */
  private static void checkConfiguration(Map<String, byte[]> archived) throws PortFailure {
    new Configuration(
            path ->
                Optional.ofNullable(archived.get(path))
                    .map(bytes -> new String(bytes, StandardCharsets.UTF_8)))
        .load();
  }

  /** Writes the configuration and every readable hymn into {@code folder}. */
  private void writeFolder(
      Path folder, Map<String, byte[]> archived, List<SkippedFile> skipped, List<Hymn> read)
      throws IOException {
    files.ownerOnlyFolder(folder);
    for (Map.Entry<String, byte[]> file : archived.entrySet()) {
      String path = file.getKey();
      if (LibraryPaths.isHymn(path)) {
        try {
          read.add(HymnFile.parse(path, file.getValue()));
        } catch (PortFailure failure) {
          skipped.add(new SkippedFile(path, skipKind(failure)));
          continue;
        }
      }
      Path target = folder.resolve(path);
      ensureFolders(folder, target.getParent());
      files.writeAtomicallyUnforced(target, file.getValue());
    }
  }

  /** Deletes the old cache folder and renames the downloaded folder into its place. */
  private void replaceCache(Path download) throws IOException {
    Path library = location.libraryFolder();
    deleteTree(library);
    Files.move(download, library, StandardCopyOption.ATOMIC_MOVE);
  }

  private byte[] archiveBytes(Access access, ProgressListener listener) throws PortFailure {
    LimitedBodyHandler.Progress progress =
        (received, total) -> listener.progress(0.05 + 0.85 * downloadedPart(received, total));
    URI tarball = api(access, "tarball/" + BRANCH);
    HttpRequest request =
        FileService.apiRequest(tarball, access.token(), limits.fullDownload()).build();
    // No progress from this reply: it is normally the 302, and its body is not the archive.
    HttpResponse<byte[]> reply =
        service.send(request, new LimitedBodyHandler(ARCHIVE_LIMIT_BYTES), "LIBRARY_DOWNLOAD");
    int status = reply.statusCode();
    if (status == 200) {
      return reply.body();
    }
    if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308) {
      throw service.failure("LIBRARY_DOWNLOAD", reply, Missing.KEY_REJECTED);
    }
    URI target = redirectTarget(tarball, reply);
    // Followed by hand and without the Authorization header: the link carries its own access.
    HttpRequest follow =
        HttpRequest.newBuilder(target)
            .timeout(limits.fullDownload())
            .header("User-Agent", "AutoPPT")
            .GET()
            .build();
    HttpResponse<byte[]> archive =
        service.send(
            follow, new LimitedBodyHandler(ARCHIVE_LIMIT_BYTES, progress), "LIBRARY_ARCHIVE");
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

  // ---------------------------------------------------------------- token check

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
      CallDeadline.run(
          limits.serviceCall(),
          "LIBRARY_TOKEN_CHECK",
          () -> {
            HttpResponse<byte[]> reply =
                service.send(
                    FileService.apiRequest(
                            api(access, "commits/" + BRANCH), access.token(), limits.serviceCall())
                        .build(),
                    new LimitedBodyHandler(LimitedBodyHandler.REPLY_LIMIT_BYTES),
                    "LIBRARY_TOKEN_CHECK");
            service.requireOk("LIBRARY_TOKEN_CHECK", reply, Missing.KEY_REJECTED);
            return null;
          });
      LOG.info("library call=token-check ms={}", millisSince(start));
    } catch (PortFailure failure) {
      LOG.info(
          "library call=token-check kind={} code={} ms={}",
          failure.kind(),
          failure.code(),
          millisSince(start));
      throw failure;
    }
  }

  private URI api(Access access, String rest) {
    Repository repository = access.repository();
    return endpoints
        .api()
        .resolve("repos/" + repository.owner() + "/" + repository.name() + "/" + rest);
  }

  private Access savedAccess() throws PortFailure {
    SetupKeys keys =
        secrets
            .load()
            .map(Secrets::keys)
            .orElseThrow(() -> new PortFailure(Kind.KeyRejected, "LIBRARY_KEYS_MISSING"));
    return new Access(keys.libraryToken(), Repository.parse(keys.libraryRepository()));
  }

  // ---------------------------------------------------------------- not in U2

  /** Not built in U2: Reload all hymns is U5's. */
  @Override
  public TemporaryLibrary downloadAllToTemporary(ProgressListener listener) throws PortFailure {
    throw new PortFailure(Kind.Unexpected, "NOT_IN_U2");
  }

  /** Not built in U2: Reload all hymns is U5's. */
  @Override
  public void swapIn(TemporaryLibrary copy) throws PortFailure {
    throw new PortFailure(Kind.Unexpected, "NOT_IN_U2");
  }

  /**
   * Not built in U2: hymn writes are U5's. The port declares no failure here, so the {@code
   * Unexpected} failure is the cause of an unchecked exception.
   */
  @Override
  public void recordWritten(Hymn hymn, String newSha) {
    throw notInU2();
  }

  /** Not built in U2: hymn deletes are U5's. See {@link #recordWritten}. */
  @Override
  public void recordDeleted(String hymnId) {
    throw notInU2();
  }

  private static UnsupportedOperationException notInU2() {
    return new UnsupportedOperationException(
        "NOT_IN_U2", new PortFailure(Kind.Unexpected, "NOT_IN_U2"));
  }

  // ---------------------------------------------------------------- the cache readers

  /** True when there is a cache: the cache folder holds {@code config/}, which a sync put there. */
  public boolean cacheComplete() {
    return Files.isDirectory(location.libraryFolder().resolve("config"));
  }

  @Override
  public List<Hymn> cachedHymns() {
    synchronized (hymnLock) {
      if (hymns != null) {
        return hymns;
      }
      List<Hymn> read = new ArrayList<>();
      for (Map.Entry<String, byte[]> file : cachedFiles("hymns").entrySet()) {
        try {
          read.add(HymnFile.parse(file.getKey(), file.getValue()));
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
    if (!LibraryPaths.isKept(path)) {
      return Optional.empty();
    }
    Path file = location.libraryFolder().resolve(path);
    if (!Files.isRegularFile(file)) {
      return Optional.empty();
    }
    try {
      String text = Files.readString(file, StandardCharsets.UTF_8);
      return Optional.of(new LibraryFile(path, schemaVersion(path, text), text));
    } catch (IOException e) {
      LOG.warn("library cached file unreadable");
      return Optional.empty();
    }
  }

  /** The regular files under one folder of the cache, by library path. */
  private Map<String, byte[]> cachedFiles(String folder) {
    Path library = location.libraryFolder();
    Map<String, byte[]> found = new TreeMap<>();
    Path root = library.resolve(folder);
    if (!Files.isDirectory(root)) {
      return found;
    }
    try (Stream<Path> walk = Files.walk(root)) {
      for (Path path : walk.filter(Files::isRegularFile).toList()) {
        found.put(library.relativize(path).toString().replace('\\', '/'), Files.readAllBytes(path));
      }
    } catch (IOException e) {
      LOG.warn("library cache unreadable");
    }
    return found;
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

  // ---------------------------------------------------------------- files

  private static Kind skipKind(PortFailure failure) {
    return failure.kind() == Kind.NeedsAppUpdate ? Kind.NeedsAppUpdate : Kind.Malformed;
  }

  /** Creates each missing folder from {@code root} down to {@code folder}, owner-only (S1). */
  private void ensureFolders(Path root, Path folder) throws IOException {
    Path current = root;
    for (Path name : root.relativize(folder)) {
      current = current.resolve(name);
      if (!Files.isDirectory(current)) {
        files.ownerOnlyFolder(current);
      }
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

  private static void deleteQuietly(Path root) {
    try {
      deleteTree(root);
    } catch (IOException e) {
      LOG.warn("library download folder not removed; the next sync removes it");
    }
  }

  private static long millisSince(long start) {
    return (System.nanoTime() - start) / 1_000_000;
  }
}
