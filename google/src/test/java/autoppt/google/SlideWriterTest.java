package autoppt.google;

import static autoppt.google.TemplateReaderTest.assertKind;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.patch;
import static com.github.tomakehurst.wiremock.client.WireMock.patchRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.RowId;
import autoppt.core.model.SlideRef;
import autoppt.core.model.SlidesFile;
import autoppt.core.model.Style;
import autoppt.core.model.StyledRange;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.TestTimeLimits;
import autoppt.core.testing.U2;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@U2
class SlideWriterTest {

  private static final String COPY = "/drive/v3/files/t1/copy";
  private static final String UPDATE = "/drive/v3/files/copy1";
  private static final String READ = "/v1/presentations/copy1";
  private static final String BATCH = "/v1/presentations/copy1:batchUpdate";
  private static final RowId ROW = new RowId("r1");
  private static final String TEXT = "12 I am the light\n\u2014John 8:12";

  private final FakeGoogleServer google = new FakeGoogleServer();
  private final FakeGoogleAuth auth = new FakeGoogleAuth();
  private final SlideWriter writer;
  private final SlidesFile copy =
      new SlidesFile(
          "copy1",
          URI.create("https://docs.google.com/presentation/d/copy1/edit"),
          SlidesFile.State.IN_PROGRESS);

  SlideWriterTest() throws Exception {
    auth.signIn();
    writer =
        new SlideWriter(
            new GoogleClients(
                new JdkHttpTransport(), auth, google.endpoints(), TestTimeLimits.generous()));
  }

  @AfterEach
  void stop() {
    google.close();
  }

  private static PlannedRow passageRow() {
    PlannedSlide slide =
        new PlannedSlide(
            "autoppt:title-text 2",
            OptionalInt.empty(),
            Map.of("{Title}", "Light", "{Text}", TEXT),
            List.of(
                new StyledRange("{Text}", 0, 2, new Style.Superscript()),
                new StyledRange("{Text}", 18, TEXT.length(), new Style.AlignEnd(18)),
                new StyledRange("{Title}", 0, 0, new Style.Bold())),
            "");
    return new PlannedRow(ROW, List.of(slide));
  }

  private void readyCopy() throws Exception {
    google.wire.stubFor(get(urlPathEqualTo(READ)).willReturn(okJson(SlidesFixtures.template())));
    google.wire.stubFor(
        post(urlPathEqualTo(BATCH)).willReturn(okJson("{\"presentationId\": \"copy1\"}")));
    writer.clearNotes(copy);
    google.wire.resetRequests();
  }

  private List<JsonNode> batches() {
    return google.jsonBodies(postRequestedFor(urlPathEqualTo(BATCH)));
  }

  @Test
  void theCopyIsMarkedInProgressAndItsLinkIsBuiltFromTheCheckedId() throws Exception {
    google.wire.stubFor(post(urlPathEqualTo(COPY)).willReturn(okJson("{\"id\": \"copy1\"}")));

    SlidesFile made = writer.copyTemplate("t1");

    assertThat(made).isEqualTo(copy);
    assertThat(writer.link(made)).isEqualTo(copy.link());
    JsonNode body = google.jsonBodies(postRequestedFor(urlPathEqualTo(COPY))).getFirst();
    assertThat(body.at("/appProperties/autoppt").asText()).isEqualTo("in-progress");
    google.wire.verify(
        postRequestedFor(urlPathEqualTo(COPY)).withQueryParam("fields", equalTo("id")));
    SlidesFile bad = new SlidesFile("copy1/../x", copy.link(), SlidesFile.State.IN_PROGRESS);
    assertThatThrownBy(() -> writer.link(bad)).isInstanceOf(IllegalArgumentException.class);

    google.wire.stubFor(post(urlPathEqualTo(COPY)).willReturn(okJson("{\"id\": \"a b\"}")));
    assertKind(() -> writer.copyTemplate("t1"), Kind.Malformed, "DRIVE_COPY_BAD_ID");
  }

  @Test
  void aFailedCopyIsSentOnceAndNeverRetried() {
    google.wire.stubFor(post(urlPathEqualTo(COPY)).willReturn(aResponse().withStatus(503)));

    assertKind(() -> writer.copyTemplate("t1"), Kind.ServerBusy, "DRIVE_COPY_503");

    google.wire.verify(1, postRequestedFor(urlPathEqualTo(COPY)));
  }

  @Test
  void eachCopyErrorReplyHasItsKind() {
    stubCopy(404, "notFound");
    assertKind(() -> writer.copyTemplate("t1"), Kind.NotFound, "DRIVE_COPY_404");
    stubCopy(403, "cannotCopyFile");
    assertKind(() -> writer.copyTemplate("t1"), Kind.AccessDenied, "DRIVE_COPY_403");
    stubCopy(403, "storageQuotaExceeded");
    assertKind(() -> writer.copyTemplate("t1"), Kind.DriveFull, "DRIVE_COPY_403_STORAGE");
    stubCopy(403, "userRateLimitExceeded");
    assertKind(() -> writer.copyTemplate("t1"), Kind.RateLimited, "DRIVE_COPY_403_RATE");
    stubCopy(429, "rateLimitExceeded");
    assertKind(() -> writer.copyTemplate("t1"), Kind.RateLimited, "DRIVE_COPY_429");
    stubCopy(401, "authError");
    assertKind(() -> writer.copyTemplate("t1"), Kind.SignInExpired, "DRIVE_COPY_401");
  }

  @Test
  void clearNotesDeletesTheTextOfEveryNotesShapeThatHasTextInOneBatch() throws Exception {
    google.wire.stubFor(get(urlPathEqualTo(READ)).willReturn(okJson(SlidesFixtures.template())));
    google.wire.stubFor(post(urlPathEqualTo(BATCH)).willReturn(okJson("{}")));

    writer.clearNotes(copy);

    List<JsonNode> sent = batches();
    assertThat(sent).hasSize(1);
    List<String> cleared = new ArrayList<>();
    for (JsonNode request : sent.getFirst().get("requests")) {
      assertThat(request.at("/deleteText/textRange/type").asText()).isEqualTo("ALL");
      cleared.add(request.at("/deleteText/objectId").asText());
    }
    // s5 has no notes page; every other slide has a tag in its notes.
    assertThat(cleared).containsExactly("n1", "n2", "n3", "n4", "n6");
  }

  @Test
  void aRowIsOneBatchDuplicatingWithDerivedIdsReplacingOnTheNewSlideAndStylingTheNewShapes()
      throws Exception {
    readyCopy();

    List<SlideRef> refs = writer.writeRow(copy, passageRow());

    List<JsonNode> sent = batches();
    assertThat(sent).hasSize(1);
    JsonNode requests = sent.getFirst().get("requests");
    JsonNode duplicate = requests.get(0).get("duplicateObject");
    assertThat(duplicate.get("objectId").asText()).isEqualTo("s1");
    JsonNode ids = duplicate.get("objectIds");
    assertThat(fieldNames(ids)).containsExactly("s1", "title1", "body1", "grp1", "logo1", "cap1");
    String newSlide = ids.get("s1").asText();
    assertThat(refs).containsExactly(new SlideRef(newSlide));
    ids.forEach(
        id ->
            assertThat(id.asText())
                .hasSizeBetween(5, 50)
                .matches(DerivedIds.ALLOWED)
                .isEqualTo(DerivedIds.derive(keyOf(ids, id.asText()), ROW, 0)));

    assertThat(requests.get(1).at("/replaceAllText/containsText/text").asText())
        .isEqualTo("{Text}");
    assertThat(requests.get(1).at("/replaceAllText/replaceText").asText()).isEqualTo(TEXT);
    assertThat(requests.get(1).at("/replaceAllText/pageObjectIds/0").asText()).isEqualTo(newSlide);
    assertThat(requests.get(1).at("/replaceAllText/containsText/matchCase").asBoolean()).isTrue();
    assertThat(requests.get(2).at("/replaceAllText/containsText/text").asText())
        .isEqualTo("{Title}");
    assertThat(requests.get(2).at("/replaceAllText/pageObjectIds").size()).isEqualTo(1);

    JsonNode superscript = requests.get(3).get("updateTextStyle");
    assertThat(superscript.get("objectId").asText()).isEqualTo(ids.get("body1").asText());
    assertThat(superscript.at("/style/baselineOffset").asText()).isEqualTo("SUPERSCRIPT");
    assertThat(superscript.at("/textRange/startIndex").asInt()).isZero();
    assertThat(superscript.at("/textRange/endIndex").asInt()).isEqualTo(2);
    JsonNode alignEnd = requests.get(4).get("updateParagraphStyle");
    assertThat(alignEnd.at("/style/alignment").asText()).isEqualTo("END");
    assertThat(alignEnd.at("/style/indentEnd/magnitude").asDouble()).isEqualTo(18);
    assertThat(alignEnd.at("/style/indentEnd/unit").asText()).isEqualTo("PT");
    assertThat(alignEnd.get("fields").asText()).isEqualTo("alignment,indentEnd");
    assertThat(alignEnd.at("/textRange/endIndex").asInt()).isEqualTo(TEXT.length());
    // The empty bold range is left out: Slides refuses an empty range.
    assertThat(requests).hasSize(5);
  }

  @Test
  void theVerseGapIsWrittenAsSpaceAboveInPoints() throws Exception {
    readyCopy();
    PlannedSlide slide =
        new PlannedSlide(
            "autoppt:title-text 2",
            OptionalInt.empty(),
            Map.of("{Text}", TEXT),
            List.of(new StyledRange("{Text}", 18, TEXT.length(), new Style.SpaceAbove(6.5))),
            "");

    writer.writeRow(copy, new PlannedRow(ROW, List.of(slide)));

    JsonNode requests = batches().getFirst().get("requests");
    JsonNode space = requests.get(requests.size() - 1).get("updateParagraphStyle");
    assertThat(space.at("/style/spaceAbove/magnitude").asDouble()).isEqualTo(6.5);
    assertThat(space.at("/style/spaceAbove/unit").asText()).isEqualTo("PT");
    assertThat(space.get("fields").asText()).isEqualTo("spaceAbove");
    assertThat(space.at("/textRange/startIndex").asInt()).isEqualTo(18);
    assertThat(space.at("/textRange/endIndex").asInt()).isEqualTo(TEXT.length());
  }

  @Test
  void aLongOrUnusualSourceIdIsShortenedByAStableHash() {
    String longId = "g2a6f0c1e4b_0_" + "x".repeat(60);

    String first = DerivedIds.derive(longId, new RowId("row with spaces/and:odd?chars"), 12);
    String again = DerivedIds.derive(longId, new RowId("row with spaces/and:odd?chars"), 12);
    String odd = DerivedIds.derive("id.with.dots", ROW, 0);

    assertThat(first).isEqualTo(again).hasSizeLessThanOrEqualTo(50).matches(DerivedIds.ALLOWED);
    assertThat(odd).hasSizeLessThanOrEqualTo(50).matches(DerivedIds.ALLOWED);
    assertThat(DerivedIds.derive("body1", ROW, 0)).endsWith("_0_body1");
    assertThat(DerivedIds.derive("body1", ROW, 1)).isNotEqualTo(DerivedIds.derive("body1", ROW, 0));
    assertThat(DerivedIds.derive("body1", new RowId("r2"), 0))
        .isNotEqualTo(DerivedIds.derive("body1", ROW, 0));
  }

  @Test
  void aRetryAfterALostReplyReadsTheCopyFindsTheIdsAndDoesNotWriteAgain() throws Exception {
    readyCopy();
    google.wire.stubFor(post(urlPathEqualTo(BATCH)).willReturn(aResponse().withStatus(503)));
    assertKind(() -> writer.writeRow(copy, passageRow()), Kind.ServerBusy, "SLIDES_WRITE_503");
    String newSlide = DerivedIds.derive("s1", ROW, 0);
    google.wire.stubFor(
        get(urlPathEqualTo(READ))
            .willReturn(okJson(SlidesFixtures.slideIds("s1", newSlide, "s2"))));

    List<SlideRef> refs = writer.writeRow(copy, passageRow());

    assertThat(refs).containsExactly(new SlideRef(newSlide));
    google.wire.verify(1, postRequestedFor(urlPathEqualTo(BATCH)));
    google.wire.verify(
        getRequestedFor(urlPathEqualTo(READ)).withQueryParam("fields", equalTo("slides.objectId")));
  }

  @Test
  void onARetryA400SayingAnIdIsNotUniqueCountsAsWrittenButAnyOther400IsUnexpected()
      throws Exception {
    readyCopy();
    String newSlide = DerivedIds.derive("s1", ROW, 0);
    google.wire.stubFor(post(urlPathEqualTo(BATCH)).willReturn(aResponse().withStatus(500)));
    assertKind(() -> writer.writeRow(copy, passageRow()), Kind.ServerBusy, "SLIDES_WRITE_500");
    google.wire.stubFor(
        post(urlPathEqualTo(BATCH))
            .willReturn(
                aResponse()
                    .withStatus(400)
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        "{\"error\": {\"code\": 400, \"status\": \"INVALID_ARGUMENT\", \"message\":"
                            + " \"Invalid requests[0].duplicateObject: The object ID ("
                            + newSlide
                            + ") should be unique among all pages and page elements.\"}}")));
    // The read before the retry misses the slide; after the 400 the second read finds it.
    google.wire.stubFor(
        get(urlPathEqualTo(READ))
            .inScenario("landed")
            .whenScenarioStateIs("Started")
            .willReturn(okJson(SlidesFixtures.slideIds("s1")))
            .willSetStateTo("written"));
    google.wire.stubFor(
        get(urlPathEqualTo(READ))
            .inScenario("landed")
            .whenScenarioStateIs("written")
            .willReturn(okJson(SlidesFixtures.slideIds("s1", newSlide))));

    assertThat(writer.writeRow(copy, passageRow())).containsExactly(new SlideRef(newSlide));
    google.wire.verify(2, postRequestedFor(urlPathEqualTo(BATCH)));

    // On a first attempt the same 400 is not taken as written.
    PlannedRow first = new PlannedRow(new RowId("r8"), passageRow().slides());
    assertKind(
        () -> writer.writeRow(copy, first), Kind.Unexpected, "SLIDES_WRITE_400_ID_NOT_UNIQUE");

    PlannedRow other = new PlannedRow(new RowId("r9"), passageRow().slides());
    google.wire.stubFor(
        post(urlPathEqualTo(BATCH))
            .willReturn(
                aResponse()
                    .withStatus(400)
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"error\": {\"code\": 400, \"message\": \"Invalid range\"}}")));
    assertKind(() -> writer.writeRow(copy, other), Kind.Unexpected, "SLIDES_WRITE_400");
  }

  @Test
  void finishMovesEachSlideByItselfInRowOrderThenDeletesTheTemplateSlidesAndMarkFinishedSetsSlides()
      throws Exception {
    readyCopy();
    google.wire.stubFor(patch(urlPathEqualTo(UPDATE)).willReturn(okJson("{\"id\": \"copy1\"}")));
    List<SlideRef> ordered = List.of(new SlideRef("b"), new SlideRef("a"), new SlideRef("c"));

    writer.finish(copy, ordered);
    writer.markFinished(copy);

    JsonNode requests = batches().getFirst().get("requests");
    for (int i = 0; i < 3; i++) {
      JsonNode move = requests.get(i).get("updateSlidesPosition");
      assertThat(move.get("slideObjectIds").size()).isEqualTo(1);
      assertThat(move.at("/slideObjectIds/0").asText()).isEqualTo(ordered.get(i).objectId());
      assertThat(move.get("insertionIndex").asInt()).isEqualTo(i);
    }
    List<String> deleted = new ArrayList<>();
    for (int i = 3; i < requests.size(); i++) {
      deleted.add(requests.get(i).at("/deleteObject/objectId").asText());
    }
    assertThat(deleted).containsExactly("s1", "s2", "s3", "s4", "s5", "s6");
    JsonNode mark = google.jsonBodies(patchRequestedFor(urlPathEqualTo(UPDATE))).getFirst();
    assertThat(mark.at("/appProperties/autoppt").asText()).isEqualTo("slides");
  }

  @Test
  void insufficientScopeIsSignInExpiredButDrivesInsufficientFilePermissionsStaysAccessDenied()
      throws Exception {
    readyCopy();
    stubBatch(403, "insufficientPermissions");
    assertKind(
        () -> writer.writeRow(copy, passageRow()), Kind.SignInExpired, "SLIDES_WRITE_403_SCOPE");
    stubBatch(403, "ACCESS_TOKEN_SCOPE_INSUFFICIENT");
    assertKind(() -> writer.finish(copy, List.of()), Kind.SignInExpired, "SLIDES_FINISH_403_SCOPE");
    stubBatch(403, "insufficientFilePermissions");
    assertKind(() -> writer.finish(copy, List.of()), Kind.AccessDenied, "SLIDES_FINISH_403");
    stubBatch(429, "rateLimitExceeded");
    assertKind(() -> writer.finish(copy, List.of()), Kind.RateLimited, "SLIDES_FINISH_429");
  }

  @Test
  void aRejectedGoogleClientAtTheTokenRefreshEndsTheCallBeforeAnythingIsSent() throws Exception {
    readyCopy();
    auth.tokenFailures().failNext(Kind.KeyRejected);

    assertKind(() -> writer.writeRow(copy, passageRow()), Kind.KeyRejected, "KeyRejected");

    google.wire.verify(0, postRequestedFor(urlPathEqualTo(BATCH)));
    SlidesFile notReady = new SlidesFile("other", copy.link(), SlidesFile.State.IN_PROGRESS);
    assertKind(
        () -> writer.writeRow(notReady, passageRow()),
        Kind.Unexpected,
        "SLIDES_WRITE_COPY_NOT_READY");
  }

  private void stubCopy(int status, String reason) {
    google.wire.stubFor(
        post(urlPathEqualTo(COPY))
            .willReturn(
                aResponse()
                    .withStatus(status)
                    .withHeader("Content-Type", "application/json")
                    .withBody(FakeGoogleServer.error(status, reason))));
  }

  private void stubBatch(int status, String reason) {
    google.wire.stubFor(
        post(urlPathEqualTo(BATCH))
            .willReturn(
                aResponse()
                    .withStatus(status)
                    .withHeader("Content-Type", "application/json")
                    .withBody(FakeGoogleServer.error(status, reason))));
  }

  private static List<String> fieldNames(JsonNode node) {
    List<String> names = new ArrayList<>();
    node.fieldNames().forEachRemaining(names::add);
    return names;
  }

  private static String keyOf(JsonNode ids, String value) {
    for (String name : fieldNames(ids)) {
      if (ids.get(name).asText().equals(value)) {
        return name;
      }
    }
    throw new AssertionError("no key for " + value);
  }
}
