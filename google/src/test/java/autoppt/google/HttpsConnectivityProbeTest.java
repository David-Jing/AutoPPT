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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@U2
class HttpsConnectivityProbeTest {

  private static final TimeLimits LIMITS = TestTimeLimits.scaled(0.1); // 5 s becomes 500 ms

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
    long limit = LIMITS.quickCheck().toMillis();
    google.wire.stubFor(
        get(urlPathEqualTo("/generate_204"))
            .willReturn(aResponse().withStatus(204).withFixedDelay((int) limit * 3)));
    long start = System.nanoTime();

    boolean connected = probe.isConnected();

    assertThat(connected).isFalse();
    assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(limit * 2);
  }
}
