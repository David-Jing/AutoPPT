package autoppt.library;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.Written;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The writes to the shared library (U5 security-design S2 to S4; contracts C2 and C11). */
class HymnStoreTest {

  private static final String TOKEN = "test-secret-abc";
  private static final String FILE = "/repos/church/AutoPPTData/contents/hymns/love-incarnate.md";
  private static final String BASED_ON = "a".repeat(40);
  private static final String NEW_SHA = "b".repeat(40);
  private static final ObjectMapper JSON = new ObjectMapper();

  /** 30 December in UTC and already 31 December in the computer's zone. */
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-30T20:00:00Z"), ZoneId.of("Pacific/Auckland"));

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 31);

  private static final Hymn HYMN =
      new Hymn(
          "love-incarnate",
          "Love Incarnate",
          "en",
          List.of(),
          List.of(new HymnBlock(List.of("Love shall be our token"))),
          Optional.empty(),
          Optional.empty(),
          BASED_ON,
          Map.of("composer", "Rossetti"));

  private final WireMockServer api =
      new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort().gzipDisabled(true));
  private final List<String> logged = new ArrayList<>();
  private final FakeLibrarySync library = new FakeLibrarySync().withHymn(HYMN);
  private HymnStore store;

  private final SecretStore secrets =
      new SecretStore() {
        @Override
        public Optional<Secrets> load() {
          return Optional.of(
              new Secrets(
                  new SetupKeys("client", "secret", "esv", TOKEN, "church/AutoPPTData"),
                  Optional.empty()));
        }

        @Override
        public void saveKeys(SetupKeys keys) {}

        @Override
        public void saveRefreshToken(String refreshToken) {}

        @Override
        public void removeRefreshToken() {}
      };

  @BeforeEach
  void start() {
    api.start();
    store = storeWith(HymnStore.REQUEST_LIMIT);
  }

  @AfterEach
  void stop() {
    api.stop();
  }

  private HymnStore storeWith(Duration limit) {
    LibraryEndpoints endpoints =
        new LibraryEndpoints(
            URI.create("http://127.0.0.1:" + api.port() + "/"),
            URI.create("http://127.0.0.1:" + api.port()));
    return new HymnStore(
        secrets, endpoints, CLOCK, library, limit, (level, line) -> logged.add(line));
  }

  private static ResponseDefinitionBuilder written(int status) {
    return aResponse()
        .withStatus(status)
        .withBody("{\"content\": {\"sha\": \"" + NEW_SHA + "\"}, \"commit\": {}}");
  }

  private LoggedRequest onlyRequest() {
    List<LoggedRequest> requests = api.findAll(anyRequestedFor(anyUrl()));
    assertThat(requests).hasSize(1);
    return requests.get(0);
  }

  private static JsonNode body(LoggedRequest request) throws IOException {
    return JSON.readTree(request.getBody());
  }

  private static PortFailure failureOf(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
    PortFailure failure = catchThrowableOfType(PortFailure.class, call);
    assertThat(failure).isNotNull();
    return failure;
  }

  @Test
  void aSaveSendsOnePutWithTheFileTheVersionItWasBasedOnAndTheName() throws Exception {
    api.stubFor(put(urlPathEqualTo(FILE)).willReturn(written(200)));

    Written result = store.save(HYMN, BASED_ON, "Peter");

    api.verify(1, putRequestedFor(urlPathEqualTo(FILE)));
    LoggedRequest request = onlyRequest();
    assertThat(request.getHeader("Authorization")).isEqualTo("Bearer " + TOKEN);
    assertThat(request.getUrl()).doesNotContain(TOKEN);
    assertThat(request.getBodyAsString()).doesNotContain(TOKEN);
    JsonNode body = body(request);
    assertThat(body.path("message").asText()).isEqualTo("Update hymn: Love Incarnate (by Peter)");
    assertThat(body.path("branch").asText()).isEqualTo("main");
    assertThat(body.path("sha").asText()).isEqualTo(BASED_ON);
    byte[] file = HymnFileWriter.write(HYMN, TODAY, "Peter");
    assertThat(Base64.getDecoder().decode(body.path("content").asText())).isEqualTo(file);
    assertThat(result).isEqualTo(new Written("hymns/love-incarnate.md", file, NEW_SHA));
    assertThat(logged).isEmpty();
  }

  @Test
  void anAddSendsOnePutWithNoVersion() throws Exception {
    api.stubFor(put(urlPathEqualTo(FILE)).willReturn(written(201)));

    Written result = store.create(HYMN, "Peter");

    JsonNode body = body(onlyRequest());
    assertThat(body.has("sha")).isFalse();
    assertThat(body.path("message").asText()).isEqualTo("Add hymn: Love Incarnate (by Peter)");
    assertThat(body.path("branch").asText()).isEqualTo("main");
    assertThat(Base64.getDecoder().decode(body.path("content").asText()))
        .isEqualTo(result.content());
    assertThat(result.sha()).isEqualTo(NEW_SHA);
    assertThat(result.path()).isEqualTo("hymns/love-incarnate.md");
  }

  @Test
  void aDeleteSendsOneDeleteWithTheVersionAndTheTitleInTheMessage() throws Exception {
    api.stubFor(delete(urlPathEqualTo(FILE)).willReturn(aResponse().withStatus(200)));

    store.delete("love-incarnate", BASED_ON, "Peter");

    api.verify(1, deleteRequestedFor(urlPathEqualTo(FILE)));
    LoggedRequest request = onlyRequest();
    assertThat(request.getHeader("Authorization")).isEqualTo("Bearer " + TOKEN);
    JsonNode body = body(request);
    assertThat(body.path("message").asText()).isEqualTo("Delete hymn: Love Incarnate (by Peter)");
    assertThat(body.path("branch").asText()).isEqualTo("main");
    assertThat(body.path("sha").asText()).isEqualTo(BASED_ON);
    assertThat(body.has("content")).isFalse();
  }

  @Test
  void aStaleSaveAStaleDeleteATakenIdAndASaveOfAGoneHymnAreConflicts() {
    api.stubFor(put(urlPathEqualTo(FILE)).willReturn(aResponse().withStatus(409)));
    api.stubFor(delete(urlPathEqualTo(FILE)).willReturn(aResponse().withStatus(409)));

    assertThat(failureOf(() -> store.save(HYMN, BASED_ON, "Peter")).kind())
        .isEqualTo(Kind.Conflict);
    assertThat(failureOf(() -> store.delete("love-incarnate", BASED_ON, "Peter")).kind())
        .isEqualTo(Kind.Conflict);

    api.stubFor(
        put(urlPathEqualTo(FILE))
            .willReturn(
                aResponse()
                    .withStatus(422)
                    .withBody("{\"message\": \"Invalid request. \\\"sha\\\" wasn't supplied.\"}")));
    PortFailure taken = failureOf(() -> store.create(HYMN, "Peter"));
    assertThat(taken.kind()).isEqualTo(Kind.Conflict);
    assertThat(taken.code()).isEqualTo("LIBRARY_HYMN_ADD_422");

    api.stubFor(put(urlPathEqualTo(FILE)).willReturn(aResponse().withStatus(404)));
    assertThat(failureOf(() -> store.save(HYMN, BASED_ON, "Peter")).kind())
        .isEqualTo(Kind.Conflict);
    assertThat(failureOf(() -> store.create(HYMN, "Peter")).kind()).isEqualTo(Kind.Unexpected);
  }

  @Test
  void aDeleteOfAHymnAlreadyGoneSucceedsAndOneNotInTheCopyIsNamedByItsId() throws Exception {
    api.stubFor(
        delete(urlPathEqualTo("/repos/church/AutoPPTData/contents/hymns/gone.md"))
            .willReturn(aResponse().withStatus(404)));

    store.delete("gone", BASED_ON, "Peter");

    assertThat(body(onlyRequest()).path("message").asText())
        .isEqualTo("Delete hymn: gone (by Peter)");
    assertThat(logged).isEmpty();
  }

  @Test
  void otherRepliesMapToTheirFailureKindsAndNothingIsRetried() {
    record Case(ResponseDefinitionBuilder reply, Kind kind) {}
    List<Case> cases =
        List.of(
            new Case(aResponse().withStatus(401), Kind.KeyRejected),
            new Case(
                aResponse()
                    .withStatus(403)
                    .withBody(
                        "{\"message\": \"Resource not accessible by personal access token\"}"),
                Kind.KeyRejected),
            new Case(
                aResponse().withStatus(403).withHeader("x-ratelimit-remaining", "0"),
                Kind.RateLimited),
            new Case(aResponse().withStatus(429).withHeader("Retry-After", "12"), Kind.RateLimited),
            new Case(aResponse().withStatus(500), Kind.ServerBusy),
            new Case(aResponse().withStatus(503), Kind.ServerBusy),
            new Case(aResponse().withStatus(422), Kind.Unexpected),
            new Case(aResponse().withStatus(301), Kind.Unexpected),
            new Case(aResponse().withStatus(200).withBody("not JSON"), Kind.Malformed),
            new Case(aResponse().withStatus(200).withBody("{\"content\": {}}"), Kind.Malformed),
            new Case(aResponse().withFault(Fault.EMPTY_RESPONSE), Kind.ConnectionLost));
    for (Case c : cases) {
      api.resetAll();
      api.stubFor(any(anyUrl()).willReturn(c.reply()));

      PortFailure failure = failureOf(() -> store.save(HYMN, BASED_ON, "Peter"));

      assertThat(failure.kind()).as(failure.code()).isEqualTo(c.kind());
      assertThat(api.findAll(anyRequestedFor(anyUrl()))).as(failure.code()).hasSize(1);
    }
  }

  @Test
  void aReplySlowerThanTheLimitIsATimeOut() {
    api.stubFor(put(urlPathEqualTo(FILE)).willReturn(written(200).withFixedDelay(30_000)));
    HymnStore impatient = storeWith(Duration.ofSeconds(2));

    PortFailure failure = failureOf(() -> impatient.save(HYMN, BASED_ON, "Peter"));

    assertThat(failure.kind()).isEqualTo(Kind.TimedOut);
    assertThat(HymnStore.REQUEST_LIMIT).isEqualTo(Duration.ofSeconds(30));
  }

  @Test
  void anIdThatIsNotAHymnFileNameIsRefusedBeforeAnyRequest() {
    for (String id : List.of("../config/app", "a/b", "a.b", "Love", "-a", "")) {
      Hymn bad =
          new Hymn(
              id,
              "Bad",
              "en",
              List.of(),
              HYMN.blocks(),
              Optional.empty(),
              Optional.empty(),
              BASED_ON);

      for (PortFailure failure :
          List.of(
              failureOf(() -> store.save(bad, BASED_ON, "Peter")),
              failureOf(() -> store.create(bad, "Peter")),
              failureOf(() -> store.delete(id, BASED_ON, "Peter")))) {
        assertThat(failure.kind()).as(id).isEqualTo(Kind.Unexpected);
        assertThat(failure.code()).as(id).isEqualTo("HYMN_ID_INVALID");
      }
    }
    assertThat(api.findAll(anyRequestedFor(anyUrl()))).isEmpty();
  }

  @Test
  void eachFailureIsLoggedWithItsKindAndCodeAndNoKeyLyricsTitleNameOrReply() {
    api.stubFor(
        any(anyUrl())
            .willReturn(aResponse().withStatus(401).withBody("{\"message\": \"" + TOKEN + "\"}")));

    PortFailure save = failureOf(() -> store.save(HYMN, BASED_ON, "Peter"));
    failureOf(() -> store.create(HYMN, "Peter"));
    failureOf(() -> store.delete("love-incarnate", BASED_ON, "Peter"));

    assertThat(logged)
        .containsExactly(
            "library call=hymn-save kind=KeyRejected code=LIBRARY_HYMN_SAVE_401",
            "library call=hymn-add kind=KeyRejected code=LIBRARY_HYMN_ADD_401",
            "library call=hymn-delete kind=KeyRejected code=LIBRARY_HYMN_DELETE_401");
    assertThat(String.join("\n", logged) + save.getMessage())
        .doesNotContain(TOKEN, "Love", "Peter", "token");
  }
}
