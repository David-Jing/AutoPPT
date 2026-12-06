package autoppt.google;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.testing.TestTimeLimits;
import autoppt.core.testing.U2;
import autoppt.core.time.TimeLimits;
import java.net.ServerSocket;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

@U2
class HttpsConnectivityProbeTest {

  private static final TimeLimits LIMITS = TestTimeLimits.generous();

  /**
   * Only for the test about the limit: the 5 s quick check becomes 2 s, still room for a slow
   * runner's request, and the other limits stay generous.
   */
  private static final TimeLimits SHORT =
      new TimeLimits(
          Duration.ofSeconds(2),
          LIMITS.serviceCall(),
          LIMITS.googleCall(),
          LIMITS.signIn(),
          LIMITS.fullDownload());

  /** How long a stalled answer waits: far past the short limit and the standard 5 s. */
  private static final int STALL_MILLIS = 30_000;

  /** The most a check that timed out may take on a slow runner, far below the stall. */
  private static final long BOUND_MILLIS = 5_000;

  private final FakeGoogleServer google = new FakeGoogleServer();
  private final HttpsConnectivityProbe probe =
      new HttpsConnectivityProbe(google.endpoints(), LIMITS);

  @AfterEach
  void stop() {
    google.close();
  }

  private void answer(int status, String body) {
    google.wire.stubFor(
        get(urlPathEqualTo("/generate_204"))
            .willReturn(aResponse().withStatus(status).withBody(body)));
  }

  @Test
  void a204FromGoogleMeansConnectedWithOneRequest() {
    answer(204, "");

    assertThat(probe.isConnected()).isTrue();
    google.wire.verify(1, getRequestedFor(urlPathEqualTo("/generate_204")));
  }

  /**
   * The google tests have no SLF4J provider, so the level is checked through the decision itself:
   * each request's line is DEBUG, and INFO only when the request took over 1 s.
   */
  @Test
  void eachRequestLogsAtDebugAndASlowOneOverOneSecondAtInfo() {
    assertThat(HttpsConnectivityProbe.probeLogLevel(0)).isEqualTo(Level.DEBUG);
    assertThat(HttpsConnectivityProbe.probeLogLevel(1_000)).isEqualTo(Level.DEBUG);
    assertThat(HttpsConnectivityProbe.probeLogLevel(1_001)).isEqualTo(Level.INFO);
    assertThat(HttpsConnectivityProbe.probeLogLevel(5_000)).isEqualTo(Level.INFO);
  }

  @Test
  void aCaptivePortalPageInsteadOfThe204MeansNotConnected() {
    answer(200, "<html>Sign in to the hotel network</html>");

    assertThat(probe.isConnected()).isFalse();
  }

  @Test
  void aRedirectToALoginPageIsNotFollowedAndMeansNotConnected() {
    google.wire.stubFor(
        get(urlPathEqualTo("/generate_204"))
            .willReturn(aResponse().withStatus(302).withHeader("Location", "/login")));
    google.wire.stubFor(get(urlPathEqualTo("/login")).willReturn(aResponse().withStatus(204)));

    assertThat(probe.isConnected()).isFalse();
    google.wire.verify(0, getRequestedFor(urlPathEqualTo("/login")));
  }

  @Test
  void noServerAtTheAddressMeansNotConnectedWithoutThrowing() throws Exception {
    int closedPort;
    try (ServerSocket socket = new ServerSocket(0)) {
      closedPort = socket.getLocalPort();
    }
    GoogleEndpoints nowhere =
        new GoogleEndpoints(
            google.endpoints().authorization(),
            google.endpoints().token(),
            google.endpoints().slidesRoot(),
            google.endpoints().driveRoot(),
            URI.create("http://127.0.0.1:" + closedPort + "/generate_204"));

    assertThat(new HttpsConnectivityProbe(nowhere, LIMITS).isConnected()).isFalse();
  }

  @Test
  void anAnswerPastTheFiveSecondLimitMeansNotConnectedAtTheLimit() {
    HttpsConnectivityProbe timed = new HttpsConnectivityProbe(google.endpoints(), SHORT);
    // A warm-up before the measured call: a slow runner's first request can take over a second.
    answer(204, "");
    assertThat(timed.isConnected()).isTrue();
    google.wire.resetRequests();
    google.wire.stubFor(
        get(urlPathEqualTo("/generate_204"))
            .willReturn(aResponse().withStatus(204).withFixedDelay(STALL_MILLIS)));
    long start = System.nanoTime();

    boolean connected = timed.isConnected();

    assertThat(connected).isFalse();
    assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(BOUND_MILLIS);
    google.wire.verify(1, getRequestedFor(urlPathEqualTo("/generate_204")));
  }
}
