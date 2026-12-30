package autoppt.library;

import autoppt.core.config.SafeParsing;
import autoppt.core.hymns.HymnIds;
import autoppt.core.hymns.ShareHymn;
import autoppt.core.hymns.ShareKind;
import autoppt.core.model.Hymn;
import autoppt.core.model.Written;
import autoppt.core.ports.HymnStorePort;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.SecretStore;
import autoppt.library.FileService.Missing;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.inject.Inject;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * The writes to the shared library (contracts C2 and C11; U5 security-design S2 to S5): one {@code
 * PUT} to save or add a hymn, one {@code DELETE} to delete it, on {@code hymns/<id>.md} only, with
 * no retry. The first save wins: a save and a delete send the version they were based on, and the
 * service refuses another one. The key is read for each call and goes only into the {@code
 * Authorization} header. A failure is logged with its kind and code only. Added 2026-12-30,
 * u5-hymns-and-sharing code-generation, Step 11.
 *
 * <p>Error mapping: 409, a 422 on an add and a 404 on a save are {@code Conflict}; a 404 on a
 * delete means the hymn is already gone, so the delete succeeded; a 404 on an add is {@code
 * Unexpected}; every other status is mapped as {@link FileService#failure} maps it.
 */
public final class HymnStore implements HymnStorePort {

  private static final Logger LOG = LoggerFactory.getLogger(HymnStore.class);

  /** The request timeout and whole-call limit of each write (NFR3.1); connecting has 10 s. */
  static final Duration REQUEST_LIMIT = Duration.ofSeconds(30);

  private final SecretStore secrets;
  private final LibraryEndpoints endpoints;
  private final LibrarySyncPort library;
  private final Clock clock;
  private final Duration limit;
  private final BiConsumer<Level, String> log;
  private final FileService service;

  /**
   * The writes with the saved key; a save is dated in the computer's time zone, and {@code library}
   * gives the title of a hymn being deleted, for its message.
   */
  @Inject
  public HymnStore(
      SecretStore secrets, LibraryEndpoints endpoints, Clock clock, LibrarySyncPort library) {
    this(
        secrets,
        endpoints,
        clock.withZone(ZoneId.systemDefault()),
        library,
        REQUEST_LIMIT,
        (level, line) -> LOG.atLevel(level).log("{}", line));
  }

  /**
   * For tests: a clock whose zone gives the date, a shorter limit and a sink for the log lines,
   * which tests have no log provider for.
   */
  HymnStore(
      SecretStore secrets,
      LibraryEndpoints endpoints,
      Clock clock,
      LibrarySyncPort library,
      Duration limit,
      BiConsumer<Level, String> log) {
    this.secrets = Objects.requireNonNull(secrets, "secret store");
    this.endpoints = Objects.requireNonNull(endpoints, "endpoints");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.library = Objects.requireNonNull(library, "library");
    this.limit = Objects.requireNonNull(limit, "limit");
    this.log = Objects.requireNonNull(log, "log");
    this.service = new FileService(clock, limit);
  }

  @Override
  public Written save(Hymn edited, String lastKnownSha, String userName) throws PortFailure {
    Objects.requireNonNull(lastKnownSha, "lastKnownSha");
    return logged(ShareKind.SAVE, () -> put(ShareKind.SAVE, edited, lastKnownSha, userName));
  }

  @Override
  public Written create(Hymn added, String userName) throws PortFailure {
    return logged(ShareKind.ADD, () -> put(ShareKind.ADD, added, null, userName));
  }

  @Override
  public void delete(String hymnId, String lastKnownSha, String userName) throws PortFailure {
    Objects.requireNonNull(lastKnownSha, "lastKnownSha");
    logged(
        ShareKind.DELETE,
        () -> {
          String path = path(hymnId);
          ObjectNode body = body(ShareKind.DELETE, title(hymnId), userName);
          body.put("sha", lastKnownSha);
          HttpResponse<byte[]> reply = send(ShareKind.DELETE, path, body);
          // 404: someone else deleted it already, which is what was asked for (S4).
          if (reply.statusCode() != 200 && reply.statusCode() != 404) {
            throw failure(ShareKind.DELETE, reply);
          }
          return null;
        });
  }

  /** Saves ({@code sha} given) or adds (no {@code sha}) the hymn's file. */
  private Written put(ShareKind kind, Hymn hymn, String sha, String userName) throws PortFailure {
    String path = path(hymn.hymnId());
    byte[] content = HymnFileWriter.write(hymn, LocalDate.now(clock), userName);
    ObjectNode body = body(kind, hymn.title(), userName);
    body.put("content", Base64.getEncoder().encodeToString(content));
    if (sha != null) {
      body.put("sha", sha);
    }
    HttpResponse<byte[]> reply = send(kind, path, body);
    if (reply.statusCode() != 200 && reply.statusCode() != 201) {
      throw failure(kind, reply);
    }
    String written =
        FileService.object(code(kind), reply.body()).path("content").path("sha").asText("");
    if (!LibraryPaths.isSha(written)) {
      throw new PortFailure(Kind.Malformed, code(kind) + "_MALFORMED");
    }
    return new Written(path, content, written);
  }

  /**
   * The hymn's file, always under {@code hymns/}; another id is refused before any request (S3).
   */
  private static String path(String hymnId) throws PortFailure {
    if (!HymnIds.isValid(hymnId)) {
      throw new PortFailure(Kind.Unexpected, "HYMN_ID_INVALID");
    }
    return "hymns/" + hymnId + ".md";
  }

  /** The title in this computer's copy, or the id when the copy no longer has the hymn. */
  private String title(String hymnId) {
    return library.cachedHymns().stream()
        .filter(hymn -> hymn.hymnId().equals(hymnId))
        .map(Hymn::title)
        .findFirst()
        .orElse(hymnId);
  }

  private static ObjectNode body(ShareKind kind, String title, String userName) {
    ObjectNode body = SafeParsing.json().createObjectNode();
    body.put("message", ShareHymn.message(kind, title, userName));
    body.put("branch", LibrarySync.BRANCH);
    return body;
  }

  private HttpResponse<byte[]> send(ShareKind kind, String path, ObjectNode body)
      throws PortFailure {
    LibrarySync.Access access = LibrarySync.savedAccess(secrets);
    byte[] json;
    try {
      json = SafeParsing.json().writeValueAsBytes(body);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("the request is always writable", e);
    }
    HttpRequest request =
        FileService.apiRequest(
                LibrarySync.address(endpoints, access, "contents/" + path), access.token(), limit)
            .header("Content-Type", "application/json")
            .method(
                kind == ShareKind.DELETE ? "DELETE" : "PUT",
                HttpRequest.BodyPublishers.ofByteArray(json))
            .build();
    return service.send(request, code(kind));
  }

  /** The failure of a reply that is not a success (C2, C11, S4). */
  private PortFailure failure(ShareKind kind, HttpResponse<byte[]> reply) {
    int status = reply.statusCode();
    String code = code(kind) + "_" + status;
    if (status == 409 || (status == 422 && kind == ShareKind.ADD)) {
      return new PortFailure(Kind.Conflict, code);
    }
    if (status == 404) {
      // A save of a file that is gone was based on a version that no longer exists.
      return new PortFailure(kind == ShareKind.SAVE ? Kind.Conflict : Kind.Unexpected, code);
    }
    return service.failure(code(kind), reply, Missing.NOT_FOUND);
  }

  private static String code(ShareKind kind) {
    return "LIBRARY_HYMN_" + kind.name();
  }

  /** One write that may fail with a {@link PortFailure}. */
  @FunctionalInterface
  private interface Step<T> {
    T run() throws PortFailure;
  }

  private <T> T logged(ShareKind kind, Step<T> step) throws PortFailure {
    try {
      return step.run();
    } catch (PortFailure failure) {
      log.accept(
          Level.INFO,
          "library call=hymn-"
              + kind.name().toLowerCase(Locale.ROOT)
              + " kind="
              + failure.kind()
              + " code="
              + failure.code());
      throw failure;
    }
  }
}
