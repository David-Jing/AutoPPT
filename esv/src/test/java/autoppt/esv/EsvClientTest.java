package autoppt.esv;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import autoppt.core.model.Passage;
import autoppt.core.model.Verse;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import autoppt.core.testing.TestTimeLimits;
import autoppt.core.testing.U2;
import autoppt.core.time.TimeLimits;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@U2
class EsvClientTest {

  /** Only for the test about the limit: 10 s becomes 2 s. */
  private static final TimeLimits SHORT = TestTimeLimits.scaled(0.2);

  /** How long a stalled reply waits: far past the short limit and the standard 10 s. */
  private static final int STALL_MILLIS = 30_000;

  /** The most a timed-out call may take on a slow runner, far below the stall. */
  private static final long BOUND_MILLIS = 6_000;

  private static final String PATH = "/v3/passage/text/";
  private static final String SAVED_KEY = "esv-saved-key-123";

  private static final String JOHN_8_12 =
      """
      {"query": "John 8:12", "canonical": "John 8:12",
       "passage_meta": [{"canonical": "John 8:12", "chapter_start": [43008001, 43008059]}],
       "passages": ["[12] Again Jesus spoke to them, saying, \\u201cI am the light of the world.\\n\
      Whoever follows me will not walk in darkness, but will have the light of life.\\u201d\\n\\n"]}
      """;

  private final WireMockServer esv = new WireMockServer(options().dynamicPort().gzipDisabled(true));

  {
    esv.start();
  }

  private final SecretStore secrets =
      new SecretStore() {
        @Override
        public Optional<Secrets> load() {
          return Optional.of(
              new Secrets(
                  new SetupKeys("client", "secret", SAVED_KEY, "library-token", "o/r"),
                  Optional.empty()));
        }

        @Override
        public void saveKeys(SetupKeys keys) {}

        @Override
        public void saveRefreshToken(String refreshToken) {}

        @Override
        public void removeRefreshToken() {}
      };

  private final EsvClient client = clientWith(TestTimeLimits.generous());

  private EsvClient clientWith(TimeLimits limits) {
    return new EsvClient(secrets, new EsvEndpoints(URI.create(esv.baseUrl() + PATH)), limits);
  }

  @AfterEach
  void stop() {
    esv.stop();
  }

  private void answer(int status, String body) {
    esv.stubFor(
        get(urlPathEqualTo(PATH))
            .willReturn(
                aResponse()
                    .withStatus(status)
                    .withHeader("Content-Type", "application/json")
                    .withBody(body)));
  }

  private PortFailure passageFailure(String reference) {
    return catchThrowableOfType(PortFailure.class, () -> client.passage(reference));
  }

  @Test
  void aPassageSendsTheSavedKeyInTheHeaderAndTheEncodedQueryAndReadsTheVerses() throws Exception {
    answer(200, JOHN_8_12);

    Passage passage = client.passage("John 8:12 ; é");

    assertThat(passage.reference()).isEqualTo("John 8:12 ; é");
    assertThat(passage.canonicalReference()).isEqualTo("John 8:12");
    assertThat(passage.verses())
        .containsExactly(
            new Verse(
                12,
                "Again Jesus spoke to them, saying, \u201cI am the light of the world. Whoever"
                    + " follows me will not walk in darkness, but will have the light of life."
                    + "\u201d"));
    List<LoggedRequest> requests = esv.findAll(getRequestedFor(urlPathEqualTo(PATH)));
    assertThat(requests).hasSize(1);
    LoggedRequest request = requests.get(0);
    assertThat(request.getHeader("Authorization")).isEqualTo("Token " + SAVED_KEY);
    assertThat(request.getUrl())
        .doesNotContain(SAVED_KEY)
        .contains("q=John%208%3A12%20%3B%20%C3%A9");
    assertThat(request.queryParameter("q").firstValue()).isEqualTo("John 8:12 ; é");
    assertThat(request.queryParameter("include-headings").firstValue()).isEqualTo("false");
    assertThat(request.queryParameter("include-footnotes").firstValue()).isEqualTo("false");
    assertThat(request.queryParameter("include-passage-references").firstValue())
        .isEqualTo("false");
    assertThat(request.queryParameter("include-short-copyright").firstValue()).isEqualTo("false");
    assertThat(request.queryParameter("include-selahs").firstValue()).isEqualTo("false");
    assertThat(request.queryParameter("include-verse-numbers").firstValue()).isEqualTo("true");
    assertThat(request.queryParameter("indent-poetry").firstValue()).isEqualTo("false");
    assertThat(request.queryParameter("line-length").firstValue()).isEqualTo("0");
  }

  @Test
  void theKeyCheckSendsTheCandidateKeyAndRejectsA401OrA403() throws Exception {
    esv.stubFor(
        get(urlPathEqualTo(PATH))
            .withHeader("Authorization", equalTo("Token good-candidate"))
            .willReturn(aResponse().withStatus(200).withBody(JOHN_8_12)));
    esv.stubFor(
        get(urlPathEqualTo(PATH))
            .withHeader("Authorization", equalTo("Token refused-candidate"))
            .willReturn(aResponse().withStatus(401).withBody("{\"detail\": \"Invalid token.\"}")));
    esv.stubFor(
        get(urlPathEqualTo(PATH))
            .withHeader("Authorization", equalTo("Token disabled-candidate"))
            .willReturn(aResponse().withStatus(403).withBody("{\"detail\": \"Disabled.\"}")));

    client.checkKey("good-candidate");
    PortFailure refused =
        catchThrowableOfType(PortFailure.class, () -> client.checkKey("refused-candidate"));
    PortFailure disabled =
        catchThrowableOfType(PortFailure.class, () -> client.checkKey("disabled-candidate"));
    PortFailure blank = catchThrowableOfType(PortFailure.class, () -> client.checkKey(" "));

    assertThat(refused.kind()).isEqualTo(Kind.KeyRejected);
    assertThat(disabled.kind()).isEqualTo(Kind.KeyRejected);
    assertThat(blank.kind()).isEqualTo(Kind.KeyRejected);
    esv.verify(3, getRequestedFor(urlPathEqualTo(PATH)));
    esv.verify(
        0,
        getRequestedFor(urlPathEqualTo(PATH))
            .withHeader("Authorization", equalTo("Token " + SAVED_KEY)));
  }

  @Test
  void anEmptyPassageListOrAReferenceNotUnderstoodIsNotFound() {
    answer(200, "{\"query\": \"Hezekiah 1:1\", \"canonical\": \"\", \"passages\": []}");
    PortFailure empty = passageFailure("Hezekiah 1:1");

    answer(400, "{\"detail\": \"Could not parse the query.\"}");
    PortFailure notUnderstood = passageFailure("!!");

    assertThat(empty.kind()).isEqualTo(Kind.NotFound);
    assertThat(notUnderstood.kind()).isEqualTo(Kind.NotFound);
    assertThat(notUnderstood.code()).doesNotContain("parse");
  }

  @Test
  void aQueryOverFiveHundredVersesIsTooLarge() {
    answer(400, "{\"detail\": \"Queries are limited to 500 verses or half of a book.\"}");

    assertThat(passageFailure("Psalms").kind()).isEqualTo(Kind.TooLarge);
  }

  @Test
  void aThrottleReplyIsRateLimitedWithItsWaitHint() {
    esv.stubFor(
        get(urlPathEqualTo(PATH))
            .willReturn(
                aResponse()
                    .withStatus(429)
                    .withBody(
                        "{\"detail\": \"Request was throttled. Expected available in 59"
                            + " seconds.\"}")));
    PortFailure fromMessage = passageFailure("John 1:1");

    esv.stubFor(
        get(urlPathEqualTo(PATH))
            .willReturn(aResponse().withStatus(429).withHeader("Retry-After", "7")));
    PortFailure fromHeader = passageFailure("John 1:1");

    assertThat(fromMessage.kind()).isEqualTo(Kind.RateLimited);
    assertThat(fromMessage.waitHint()).contains(Duration.ofSeconds(59));
    assertThat(fromHeader.waitHint()).contains(Duration.ofSeconds(7));
  }

  @Test
  void aServerErrorIsServerBusyAndARefusedSavedKeyIsKeyRejected() {
    answer(503, "<html>busy</html>");
    PortFailure busy = passageFailure("John 1:1");

    answer(401, "{\"detail\": \"Invalid token.\"}");
    PortFailure refused = passageFailure("John 1:1");

    assertThat(busy.kind()).isEqualTo(Kind.ServerBusy);
    assertThat(refused.kind()).isEqualTo(Kind.KeyRejected);
    assertThat(refused.code()).isEqualTo("ESV_PASSAGE_401");
  }

  @Test
  void aReplyPastTheTenSecondLimitTimesOutAtTheLimitAndOneJustUnderArrives() throws Exception {
    EsvClient timed = clientWith(SHORT);
    long limit = SHORT.serviceCall().toMillis();
    answer(200, JOHN_8_12);
    // A warm-up outside the short limit: a slow runner's first request can take over a second.
    assertThat(client.passage("John 8:12").verses()).hasSize(1);
    esv.stubFor(
        get(urlPathEqualTo(PATH))
            .willReturn(
                aResponse().withStatus(200).withBody(JOHN_8_12).withFixedDelay((int) limit / 8)));
    assertThat(timed.passage("John 8:12").verses()).hasSize(1);

    esv.stubFor(
        get(urlPathEqualTo(PATH))
            .willReturn(
                aResponse().withStatus(200).withBody(JOHN_8_12).withFixedDelay(STALL_MILLIS)));
    long start = System.nanoTime();
    PortFailure late = catchThrowableOfType(PortFailure.class, () -> timed.passage("John 8:12"));
    long elapsed = (System.nanoTime() - start) / 1_000_000;

    assertThat(late.kind()).isEqualTo(Kind.TimedOut);
    assertThat(elapsed).isLessThan(BOUND_MILLIS);
  }

  @Test
  void anElevenMegabyteReplyOrAnUnreadableReplyIsMalformed() {
    esv.stubFor(
        get(urlPathEqualTo(PATH))
            .willReturn(aResponse().withStatus(200).withBody(new byte[11 * 1024 * 1024])));
    PortFailure tooLarge = passageFailure("John 1:1");

    answer(200, "{not json");
    PortFailure unreadable = passageFailure("John 1:1");

    assertThat(tooLarge.kind()).isEqualTo(Kind.Malformed);
    assertThat(tooLarge.code()).isEqualTo("ESV_PASSAGE_TOO_LARGE");
    assertThat(unreadable.kind()).isEqualTo(Kind.Malformed);
  }
}
