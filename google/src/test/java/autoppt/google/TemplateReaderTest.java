package autoppt.google;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.model.BoxSize;
import autoppt.core.model.HymnBackground;
import autoppt.core.model.Placeholder;
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.TestTimeLimits;
import autoppt.core.testing.U2;
import autoppt.core.time.TimeLimits;
import java.time.Duration;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@U2
class TemplateReaderTest {

  private static final String PRESENTATION = "/v1/presentations/t1";
  private static final String FILE = "/drive/v3/files/t1";

  /** Only for the tests about the limit: 30 s becomes 3 s. */
  private static final TimeLimits SHORT = TestTimeLimits.scaled(0.1);

  /** How long a stalled reply waits: as long as the standard 30 s, ten times the short limit. */
  private static final int STALL_MILLIS = 30_000;

  /** The most a read that timed out may take on a slow runner, far below the stall. */
  private static final long BOUND_MILLIS = 10_000;

  private final FakeGoogleServer google = new FakeGoogleServer();
  private final FakeGoogleAuth auth = new FakeGoogleAuth();
  private final TemplateReader reader;

  TemplateReaderTest() throws PortFailure {
    auth.signIn();
    reader = readerWith(TestTimeLimits.generous());
  }

  private TemplateReader readerWith(TimeLimits limits) {
    return new TemplateReader(
        new GoogleClients(new JdkHttpTransport(), auth, google.endpoints(), limits));
  }

  /** A reader with the short limit, after a first read outside it warmed up the fake server. */
  private TemplateReader warmedUpTimedReader() throws PortFailure {
    google.wire.stubFor(
        get(urlPathEqualTo(PRESENTATION)).willReturn(okJson(SlidesFixtures.template())));
    reader.read("t1");
    return readerWith(SHORT);
  }

  @AfterEach
  void stop() {
    google.close();
  }

  @Test
  void readsTheTagsAsWrittenAndEachPlaceholderWithItsBoxSizeAndFont() throws Exception {
    google.wire.stubFor(
        get(urlPathEqualTo(PRESENTATION)).willReturn(okJson(SlidesFixtures.template())));

    TemplateInfo info = reader.read("t1");

    assertThat(info.presentationId()).isEqualTo("t1");
    assertThat(info.slides())
        .extracting(TemplateSlide::objectId)
        .containsExactly("s1", "s2", "s3", "s4", "s5", "s6");
    TemplateSlide s1 = info.slides().getFirst();
    assertThat(s1.tags()).containsExactly("autoppt:title-text 2");
    assertThat(s1.placeholder("{Title}"))
        .contains(
            new Placeholder(
                "{Title}", Optional.of(new BoxSize(600, 80, 40)), Optional.of("Century Gothic")));
    assertThat(s1.placeholder("{Text}"))
        .contains(
            new Placeholder(
                "{Text}", Optional.of(new BoxSize(720, 360, 28)), Optional.of("Century Gothic")));
    assertThat(s1.fontsInUse()).containsExactly("Century Gothic");
    assertThat(info.slides().get(5).tags()).containsExactly("autoppt:title-text 2");
    assertThat(info.slides().stream().filter(s -> s.tags().contains("autoppt:title-text 2")))
        .hasSize(2);
    assertThat(info.slideWithTag("autoppt:title-text 2")).contains(s1);
    assertThat(info.slides().get(4).tags()).isEmpty();
    google.wire.verify(
        getRequestedFor(urlPathEqualTo(PRESENTATION))
            .withHeader("Authorization", equalTo("Bearer fake-access")));
  }

  @Test
  void readsTheHymnBackgroundPoolInOrderAndTheScheduleRolesFromTheTable() throws Exception {
    google.wire.stubFor(
        get(urlPathEqualTo(PRESENTATION)).willReturn(okJson(SlidesFixtures.template())));

    TemplateInfo info = reader.read("t1");

    assertThat(info.hymnBackgrounds())
        .containsExactly(new HymnBackground(0, "s2"), new HymnBackground(1, "s3"));
    assertThat(info.scheduleRoles())
        .containsExactly(
            new ScheduleRole("Preacher", "{Preacher}"),
            new ScheduleRole("Worship Leader", "{Worship Leader}"));
    assertThat(info.slides().get(3).placeholder("{Date}")).isPresent();
    // No font size in the template: the box cannot be measured, so the layout reports it (R20).
    assertThat(info.slides().get(1).placeholder("{Text}"))
        .contains(new Placeholder("{Text}", Optional.empty(), Optional.empty()));
  }

  @Test
  void checkAccessAsksDriveOnEveryCallAndAcceptsATemplateThatCanBeCopied() throws Exception {
    google.wire.stubFor(
        get(urlPathEqualTo(FILE))
            .willReturn(okJson("{\"id\": \"t1\", \"capabilities\": {\"canCopy\": true}}")));

    reader.checkAccess("t1");
    reader.checkAccess("t1");

    google.wire.verify(
        2,
        getRequestedFor(urlPathEqualTo(FILE))
            .withQueryParam("fields", equalTo("id,capabilities(canCopy)")));
  }

  @Test
  void aTemplateThatIsNotSharedOrCannotBeCopiedIsRefused() {
    google.wire.stubFor(
        get(urlPathEqualTo(FILE))
            .willReturn(okJson("{\"id\": \"t1\", \"capabilities\": {\"canCopy\": false}}")));
    assertKind(() -> reader.checkAccess("t1"), Kind.AccessDenied, "DRIVE_TEMPLATE_NO_COPY");

    stubFile(404, "notFound");
    assertKind(() -> reader.checkAccess("t1"), Kind.NotFound, "DRIVE_TEMPLATE_ACCESS_404");

    stubFile(403, "forbidden");
    assertKind(() -> reader.checkAccess("t1"), Kind.AccessDenied, "DRIVE_TEMPLATE_ACCESS_403");

    stubFile(403, "insufficientFilePermissions");
    assertKind(() -> reader.checkAccess("t1"), Kind.AccessDenied, "DRIVE_TEMPLATE_ACCESS_403");
  }

  @Test
  void eachErrorReplyOfTheReadHasItsKind() {
    stubRead(403, FakeGoogleServer.error(403, "ACCESS_TOKEN_SCOPE_INSUFFICIENT"), null);
    assertKind(() -> reader.read("t1"), Kind.SignInExpired, "SLIDES_TEMPLATE_READ_403_SCOPE");

    stubRead(401, FakeGoogleServer.error(401, "authError"), null);
    assertKind(() -> reader.read("t1"), Kind.SignInExpired, "SLIDES_TEMPLATE_READ_401");

    stubRead(429, FakeGoogleServer.error(429, "rateLimitExceeded"), "7");
    assertThatThrownBy(() -> reader.read("t1"))
        .isInstanceOfSatisfying(
            PortFailure.class,
            f -> {
              assertThat(f.kind()).isEqualTo(Kind.RateLimited);
              assertThat(f.waitHint()).contains(Duration.ofSeconds(7));
            });

    stubRead(503, "{}", null);
    assertKind(() -> reader.read("t1"), Kind.ServerBusy, "SLIDES_TEMPLATE_READ_503");

    stubRead(200, "{not json", null);
    assertKind(() -> reader.read("t1"), Kind.Malformed, "SLIDES_TEMPLATE_READ_MALFORMED");
  }

  @Test
  void aReplyPastTheLimitOrADribbledBodyEndsAsTimedOutAtTheLimit() throws Exception {
    TemplateReader timed = warmedUpTimedReader();
    google.wire.stubFor(
        get(urlPathEqualTo(PRESENTATION))
            .willReturn(okJson(SlidesFixtures.template()).withFixedDelay(STALL_MILLIS)));
    long start = System.nanoTime();
    assertKind(() -> timed.read("t1"), Kind.TimedOut, "SLIDES_TEMPLATE_READ_TIMED_OUT");
    assertThat(elapsedMillis(start)).isLessThan(BOUND_MILLIS);

    google.wire.stubFor(
        get(urlPathEqualTo(PRESENTATION))
            .willReturn(
                okJson(SlidesFixtures.template()).withChunkedDribbleDelay(30, STALL_MILLIS)));
    start = System.nanoTime();
    assertKind(() -> timed.read("t1"), Kind.TimedOut, "SLIDES_TEMPLATE_READ_TIMED_OUT");
    assertThat(elapsedMillis(start)).isLessThan(BOUND_MILLIS);
  }

  @Test
  void aReplyJustUnderTheLimitIsReadAndAnElevenMegabyteReplyIsMalformed() throws Exception {
    TemplateReader timed = warmedUpTimedReader();
    google.wire.stubFor(
        get(urlPathEqualTo(PRESENTATION))
            .willReturn(okJson(SlidesFixtures.template()).withFixedDelay(millis(0.25))));
    assertThat(timed.read("t1").slides()).hasSize(6);

    google.wire.stubFor(
        get(urlPathEqualTo(PRESENTATION))
            .willReturn(aResponse().withStatus(200).withBody(new byte[11 * 1024 * 1024])));
    assertKind(() -> reader.read("t1"), Kind.Malformed, "SLIDES_TEMPLATE_READ_TOO_LARGE");
  }

  private static int millis(double timesTheLimit) {
    return (int) Math.round(SHORT.googleCall().toMillis() * timesTheLimit);
  }

  private static long elapsedMillis(long start) {
    return (System.nanoTime() - start) / 1_000_000;
  }

  private void stubFile(int status, String reason) {
    google.wire.stubFor(
        get(urlPathEqualTo(FILE))
            .willReturn(
                aResponse()
                    .withStatus(status)
                    .withHeader("Content-Type", "application/json")
                    .withBody(FakeGoogleServer.error(status, reason))));
  }

  private void stubRead(int status, String body, String retryAfter) {
    var reply =
        aResponse()
            .withStatus(status)
            .withHeader("Content-Type", "application/json")
            .withBody(body);
    if (retryAfter != null) {
      reply = reply.withHeader("Retry-After", retryAfter);
    }
    google.wire.stubFor(get(urlPathEqualTo(PRESENTATION)).willReturn(reply));
  }

  static void assertKind(ThrowingCallable call, Kind kind, String code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            PortFailure.class,
            f -> {
              assertThat(f.kind()).isEqualTo(kind);
              assertThat(f.code()).isEqualTo(code);
            });
  }
}
