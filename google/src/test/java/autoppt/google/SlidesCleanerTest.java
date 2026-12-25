package autoppt.google;

import static autoppt.google.TemplateReaderTest.assertKind;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.model.DriveFile;
import autoppt.core.model.SlidesFile;
import autoppt.core.ports.PortFailure.Kind;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.api.client.http.javanet.NetHttpTransport;
import java.net.URI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The clean-up after a finished run against recorded Drive requests (W7; security-design S6;
 * contracts C2, C11). Added 2026-12-25, u4-service-builder code-generation, Step 6. No real Google
 * service is called.
 */
class SlidesCleanerTest {

  private static final String LIST = "/drive/v3/files";
  private static final String UPDATE = "/drive/v3/files/old1";

  private final FakeGoogleServer google = new FakeGoogleServer();
  private final FakeGoogleAuth auth = new FakeGoogleAuth();
  private final SlidesCleaner cleaner;
  private final SlidesFile justMade =
      new SlidesFile(
          "new1",
          URI.create("https://docs.google.com/presentation/d/new1/edit"),
          SlidesFile.State.FINISHED);

  SlidesCleanerTest() throws Exception {
    auth.signIn();
    cleaner =
        new SlidesCleaner(new GoogleClients(new NetHttpTransport(), auth, google.endpoints()));
  }

  @AfterEach
  void stop() {
    google.close();
  }

  private void listReturns(String json) {
    google.wire.stubFor(get(urlPathEqualTo(LIST)).willReturn(okJson(json)));
  }

  private static String query(String marker) {
    return "'me' in owners and trashed = false and appProperties has { key='autoppt' and value='"
        + marker
        + "' }";
  }

  @Test
  void lastWeeksSlidesAreTheNewestOfTheUsersOwnFinishedFilesOtherThanTheOneJustMade()
      throws Exception {
    listReturns(
        """
        {"files": [{"id": "new1", "name": "Service 27 Sep"},
                   {"id": "old1", "name": "Service 20 Sep"},
                   {"id": "old0", "name": "Service 13 Sep"}]}
        """);

    assertThat(cleaner.mostRecentEarlier(justMade))
        .contains(new DriveFile("old1", "Service 20 Sep"));

    google.wire.verify(
        getRequestedFor(urlPathEqualTo(LIST))
            .withQueryParam("q", equalTo(query("slides")))
            .withQueryParam("orderBy", equalTo("createdTime desc"))
            .withQueryParam("fields", equalTo("files(id,name)"))
            .withQueryParam("pageSize", equalTo("100")));
  }

  @Test
  void withNoEarlierFinishedFileThereIsNoLastWeek() throws Exception {
    listReturns("{\"files\": [{\"id\": \"new1\", \"name\": \"Service 27 Sep\"}]}");
    assertThat(cleaner.mostRecentEarlier(justMade)).isEmpty();

    google.wire.resetAll();
    listReturns("{}");
    assertThat(cleaner.mostRecentEarlier(justMade)).isEmpty();
  }

  @Test
  void leftoversAreTheUsersOwnInProgressFilesOtherThanTheOneJustMade() throws Exception {
    listReturns(
        """
        {"files": [{"id": "half2", "name": "Copy of template"},
                   {"id": "new1", "name": "Service 27 Sep"},
                   {"id": "half1"}]}
        """);

    assertThat(cleaner.leftoversInProgress(justMade))
        .containsExactly(new DriveFile("half2", "Copy of template"), new DriveFile("half1", ""));

    google.wire.verify(
        getRequestedFor(urlPathEqualTo(LIST))
            .withQueryParam("q", equalTo(query("in-progress")))
            .withQueryParam("orderBy", equalTo("createdTime desc")));
  }

  @Test
  void aFileIsMovedToTheTrashByIdAndNeverDeleted() throws Exception {
    google.wire.stubFor(
        post(urlPathEqualTo(UPDATE))
            .withHeader("X-HTTP-Method-Override", equalTo("PATCH"))
            .willReturn(okJson("{\"id\": \"old1\"}")));

    cleaner.moveToTrash("old1");

    JsonNode body =
        google
            .jsonBodies(
                postRequestedFor(urlPathEqualTo(UPDATE))
                    .withHeader("X-HTTP-Method-Override", equalTo("PATCH")))
            .getFirst();
    assertThat(body.get("trashed").asBoolean()).isTrue();
    google.wire.verify(0, deleteRequestedFor(anyUrl()));
  }

  @Test
  void aFileAlreadyGoneCountsAsMoved() throws Exception {
    google.wire.stubFor(
        post(urlPathEqualTo(UPDATE))
            .willReturn(
                aResponse()
                    .withStatus(404)
                    .withHeader("Content-Type", "application/json")
                    .withBody(FakeGoogleServer.error(404, "notFound"))));

    cleaner.moveToTrash("old1");

    google.wire.verify(1, postRequestedFor(urlPathEqualTo(UPDATE)));
  }

  @Test
  void anExpiredSignInIsSignInExpired() {
    google.wire.stubFor(
        get(urlPathEqualTo(LIST))
            .willReturn(
                aResponse()
                    .withStatus(401)
                    .withHeader("Content-Type", "application/json")
                    .withBody(FakeGoogleServer.error(401, "authError"))));

    assertKind(
        () -> cleaner.mostRecentEarlier(justMade), Kind.SignInExpired, "DRIVE_LAST_WEEK_401");
  }

  @Test
  void aBusyServiceIsServerBusyAndIsNotRetried() {
    google.wire.stubFor(
        get(urlPathEqualTo(LIST))
            .willReturn(
                aResponse()
                    .withStatus(503)
                    .withHeader("Content-Type", "application/json")
                    .withBody(FakeGoogleServer.error(503, "backendError"))));
    google.wire.stubFor(
        post(urlPathEqualTo(UPDATE))
            .willReturn(
                aResponse()
                    .withStatus(503)
                    .withHeader("Content-Type", "application/json")
                    .withBody(FakeGoogleServer.error(503, "backendError"))));

    assertKind(() -> cleaner.leftoversInProgress(justMade), Kind.ServerBusy, "DRIVE_LEFTOVERS_503");
    assertKind(() -> cleaner.moveToTrash("old1"), Kind.ServerBusy, "DRIVE_CLEAN_TRASH_503");
    google.wire.verify(1, getRequestedFor(urlPathEqualTo(LIST)));
    google.wire.verify(1, postRequestedFor(urlPathEqualTo(UPDATE)));
  }
}
