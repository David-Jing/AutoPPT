package autoppt.google;

import static autoppt.google.TemplateReaderTest.assertKind;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.offset;

import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.RowId;
import autoppt.core.model.SlideRef;
import autoppt.core.model.SlidesFile;
import autoppt.core.model.Style;
import autoppt.core.model.StyledRange;
import autoppt.core.ports.PortFailure.Kind;
import com.fasterxml.jackson.databind.JsonNode;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import com.google.api.client.http.javanet.NetHttpTransport;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SlideWriterTest {

  private static final String COPY = "/drive/v3/files/t1/copy";
  private static final String UPDATE = "/drive/v3/files/copy1";
  private static final String READ = "/v1/presentations/copy1";
  private static final String BATCH = "/v1/presentations/copy1:batchUpdate";
  private static final RowId ROW = new RowId("r1");
  private static final String TEXT = "12 I am the light\n\u2014John 8:12";
  private static final String NAME = "Sunday Worship 2026-12-27";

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
    writer = new SlideWriter(new GoogleClients(new NetHttpTransport(), auth, google.endpoints()));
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
            "",
            OptionalDouble.empty(),
            0);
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

  /** The name too. */
  @Test
  void theCopyIsNamedAndMarkedInProgressAndItsLinkIsBuiltFromTheCheckedId() throws Exception {
    google.wire.stubFor(post(urlPathEqualTo(COPY)).willReturn(okJson("{\"id\": \"copy1\"}")));

    SlidesFile made = writer.copyTemplate("t1", NAME);

    assertThat(made).isEqualTo(copy);
    assertThat(writer.link(made)).isEqualTo(copy.link());
    JsonNode body = google.jsonBodies(postRequestedFor(urlPathEqualTo(COPY))).getFirst();
    assertThat(body.at("/name").asText()).isEqualTo(NAME);
    assertThat(body.at("/appProperties/autoppt").asText()).isEqualTo("in-progress");
    google.wire.verify(
        postRequestedFor(urlPathEqualTo(COPY)).withQueryParam("fields", equalTo("id")));
    SlidesFile bad = new SlidesFile("copy1/../x", copy.link(), SlidesFile.State.IN_PROGRESS);
    assertThatThrownBy(() -> writer.link(bad)).isInstanceOf(IllegalArgumentException.class);

    google.wire.stubFor(post(urlPathEqualTo(COPY)).willReturn(okJson("{\"id\": \"a b\"}")));
    assertKind(() -> writer.copyTemplate("t1", NAME), Kind.Malformed, "DRIVE_COPY_BAD_ID");
  }

  @Test
  void aFailedCopyIsSentOnceAndNeverRetried() {
    google.wire.stubFor(post(urlPathEqualTo(COPY)).willReturn(aResponse().withStatus(503)));

    assertKind(() -> writer.copyTemplate("t1", NAME), Kind.ServerBusy, "DRIVE_COPY_503");

    google.wire.verify(1, postRequestedFor(urlPathEqualTo(COPY)));
  }

  @Test
  void eachCopyErrorReplyHasItsKind() {
    stubCopy(404, "notFound");
    assertKind(() -> writer.copyTemplate("t1", NAME), Kind.NotFound, "DRIVE_COPY_404");
    stubCopy(403, "cannotCopyFile");
    assertKind(() -> writer.copyTemplate("t1", NAME), Kind.AccessDenied, "DRIVE_COPY_403");
    stubCopy(403, "storageQuotaExceeded");
    assertKind(() -> writer.copyTemplate("t1", NAME), Kind.DriveFull, "DRIVE_COPY_403_STORAGE");
    stubCopy(403, "userRateLimitExceeded");
    assertKind(() -> writer.copyTemplate("t1", NAME), Kind.RateLimited, "DRIVE_COPY_403_RATE");
    stubCopy(429, "rateLimitExceeded");
    assertKind(() -> writer.copyTemplate("t1", NAME), Kind.RateLimited, "DRIVE_COPY_429");
    stubCopy(401, "authError");
    assertKind(() -> writer.copyTemplate("t1", NAME), Kind.SignInExpired, "DRIVE_COPY_401");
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
            "",
            OptionalDouble.empty(),
            0);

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
  void aRetriedWriteWhoseIdsAlreadyExistFailsAndReadsNothing() throws Exception {
    // No duplicate-id recovery: the run stops and trashes the copy.
    readyCopy();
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
                            + DerivedIds.derive("s1", ROW, 0)
                            + ") should be unique among all pages and page elements.\"}}")));

    assertKind(
        () -> writer.writeRow(copy, passageRow()),
        Kind.Unexpected,
        "SLIDES_WRITE_400_ID_NOT_UNIQUE");
    google.wire.verify(0, getRequestedFor(urlPathEqualTo(READ)));
  }

  private static PlannedSlide textSlide(String text, List<StyledRange> styles) {
    return new PlannedSlide(
        "autoppt:title-text 2",
        OptionalInt.empty(),
        Map.of("{Text}", text),
        styles,
        "",
        OptionalDouble.empty(),
        0);
  }

  private static PlannedSlide notedSlide(String note) {
    return new PlannedSlide(
        "autoppt:title-text 2",
        OptionalInt.empty(),
        Map.of("{Title}", "CHINESE MONTHLY SCRIPTURE", "{Text}", ""),
        List.of(),
        note,
        OptionalDouble.empty(),
        0);
  }

  private static JsonNode only(JsonNode requests, String kind) {
    List<JsonNode> found = new ArrayList<>();
    requests.forEach(
        request -> {
          if (request.has(kind)) {
            found.add(request.get(kind));
          }
        });
    assertThat(found).hasSize(1);
    return found.getFirst();
  }

  @Test
  void aNestedBulletIsSentAfterItsBoldAndLinkRangesWhichLandOnThePlannedCharacters()
      throws Exception {
    readyCopy();
    String text = "\tGrace and peace";
    PlannedSlide slide =
        textSlide(
            text,
            List.of(
                new StyledRange("{Text}", 0, text.length(), new Style.BulletList(1, 36, 18)),
                new StyledRange("{Text}", 7, 10, new Style.Bold()),
                new StyledRange("{Text}", 11, 16, new Style.Link("https://example.org"))));

    writer.writeRow(copy, new PlannedRow(ROW, List.of(slide)));

    JsonNode requests = batches().getFirst().get("requests");
    assertThat(requests).hasSize(6);
    String body = DerivedIds.derive("body1", ROW, 0);
    JsonNode bold = requests.get(2).get("updateTextStyle");
    assertThat(bold.at("/style/bold").asBoolean()).isTrue();
    assertThat(bold.at("/textRange/startIndex").asInt()).isEqualTo(7);
    assertThat(bold.at("/textRange/endIndex").asInt()).isEqualTo(10);
    JsonNode link = requests.get(3).get("updateTextStyle");
    assertThat(link.at("/style/link/url").asText()).isEqualTo("https://example.org");
    assertThat(link.at("/textRange/startIndex").asInt()).isEqualTo(11);
    assertThat(link.at("/textRange/endIndex").asInt()).isEqualTo(16);
    JsonNode bullet = requests.get(4).get("createParagraphBullets");
    assertThat(bullet.get("objectId").asText()).isEqualTo(body);
    assertThat(bullet.get("bulletPreset").asText()).isEqualTo("BULLET_DISC_CIRCLE_SQUARE");
    assertThat(bullet.at("/textRange/startIndex").asInt()).isZero();
    assertThat(bullet.at("/textRange/endIndex").asInt()).isEqualTo(16);
    JsonNode indent = requests.get(5).get("updateParagraphStyle");
    assertThat(indent.get("objectId").asText()).isEqualTo(body);
    assertThat(indent.get("fields").asText()).isEqualTo("indentStart,indentFirstLine");
    assertThat(indent.at("/style/indentStart/magnitude").asDouble()).isEqualTo(36);
    assertThat(indent.at("/style/indentFirstLine/magnitude").asDouble()).isEqualTo(18);
    // The level-1 tab is gone once the bullet is made, so the indent ends one character earlier.
    assertThat(indent.at("/textRange/startIndex").asInt()).isZero();
    assertThat(indent.at("/textRange/endIndex").asInt()).isEqualTo(15);
  }

  @Test
  void twoBulletParagraphsAreSentLastToFirstEachIndentEndingBeforeItsRemovedTabs()
      throws Exception {
    readyCopy();
    String text = "\tOne\n\t\tTwo";
    PlannedSlide slide =
        textSlide(
            text,
            List.of(
                new StyledRange("{Text}", 0, 4, new Style.BulletList(1, 36, 18)),
                new StyledRange("{Text}", 5, 10, new Style.BulletList(2, 54, 36))));

    writer.writeRow(copy, new PlannedRow(ROW, List.of(slide)));

    JsonNode requests = batches().getFirst().get("requests");
    assertThat(requests).hasSize(6);
    assertThat(requests.get(2).at("/createParagraphBullets/textRange/startIndex").asInt())
        .isEqualTo(5);
    assertThat(requests.get(2).at("/createParagraphBullets/textRange/endIndex").asInt())
        .isEqualTo(10);
    assertThat(requests.get(3).at("/updateParagraphStyle/textRange/startIndex").asInt())
        .isEqualTo(5);
    assertThat(requests.get(3).at("/updateParagraphStyle/textRange/endIndex").asInt()).isEqualTo(8);
    assertThat(requests.get(3).at("/updateParagraphStyle/style/indentStart/magnitude").asDouble())
        .isEqualTo(54);
    assertThat(requests.get(4).at("/createParagraphBullets/textRange/startIndex").asInt()).isZero();
    assertThat(requests.get(4).at("/createParagraphBullets/textRange/endIndex").asInt())
        .isEqualTo(4);
    assertThat(requests.get(5).at("/updateParagraphStyle/textRange/startIndex").asInt()).isZero();
    assertThat(requests.get(5).at("/updateParagraphStyle/textRange/endIndex").asInt()).isEqualTo(3);
    assertThat(requests.get(5).at("/updateParagraphStyle/style/indentStart/magnitude").asDouble())
        .isEqualTo(36);
  }

  @Test
  void aTwoLineTitleGetsItsSmallSizeOnTheWholeNewTitleShape() throws Exception {
    readyCopy();
    PlannedSlide slide =
        new PlannedSlide(
            "autoppt:title-text 2",
            OptionalInt.empty(),
            Map.of("{Title}", "O LOVE THAT WILL NOT LET ME GO", "{Text}", "O Love"),
            List.of(),
            "",
            OptionalDouble.of(32),
            0);

    writer.writeRow(copy, new PlannedRow(ROW, List.of(slide)));

    JsonNode requests = batches().getFirst().get("requests");
    JsonNode size = only(requests, "updateTextStyle");
    assertThat(size.get("objectId").asText()).isEqualTo(DerivedIds.derive("title1", ROW, 0));
    assertThat(size.at("/textRange/type").asText()).isEqualTo("ALL");
    assertThat(size.at("/style/fontSize/magnitude").asDouble()).isEqualTo(32);
    assertThat(size.at("/style/fontSize/unit").asText()).isEqualTo("PT");
    assertThat(size.get("fields").asText()).isEqualTo("fontSize");
  }

  @Test
  void aTitlesSoftLineBreakIsSentToSlidesAsItIs() throws Exception {
    readyCopy();
    // The vertical tab is Slides' soft line break.
    String title = "O LOVE THAT WILL NOT\u000BLET ME GO (1/2)";
    PlannedSlide slide =
        new PlannedSlide(
            "autoppt:title-text 2",
            OptionalInt.empty(),
            Map.of("{Title}", title),
            List.of(),
            "",
            OptionalDouble.of(40),
            0);

    writer.writeRow(copy, new PlannedRow(ROW, List.of(slide)));

    JsonNode replace = only(batches().getFirst().get("requests"), "replaceAllText");
    assertThat(replace.get("replaceText").asText()).isEqualTo(title);
  }

  @Test
  void aTopShiftMovesTheNewTextBoxTopDownAndKeepsItsBottomInEmu() throws Exception {
    readyCopy();
    PlannedSlide slide =
        new PlannedSlide(
            "autoppt:title-text 2",
            OptionalInt.empty(),
            Map.of("{Text}", "O Love"),
            List.of(),
            "",
            OptionalDouble.empty(),
            20);

    writer.writeRow(copy, new PlannedRow(ROW, List.of(slide)));

    JsonNode move = only(batches().getFirst().get("requests"), "updatePageElementTransform");
    assertThat(move.get("objectId").asText()).isEqualTo(DerivedIds.derive("body1", ROW, 0));
    assertThat(move.get("applyMode").asText()).isEqualTo("ABSOLUTE");
    JsonNode transform = move.get("transform");
    // body1 is 4,572,000 EMU high at scale 1; 20 pt is 254,000 EMU.
    assertThat(transform.get("translateY").asDouble()).isEqualTo(254_000);
    assertThat(transform.get("scaleY").asDouble())
        .isCloseTo(4_318_000.0 / 4_572_000, offset(1e-12));
    // The bottom stays where it was.
    assertThat(
            transform.get("translateY").asDouble() + 4_572_000 * transform.get("scaleY").asDouble())
        .isCloseTo(4_572_000, offset(1e-6));
    assertThat(transform.get("scaleX").asDouble()).isEqualTo(1);
    assertThat(transform.get("translateX").asDouble()).isZero();
    assertThat(transform.get("unit").asText()).isEqualTo("EMU");
  }

  // {Date} on the real schedule slide is in a table cell, not in a shape.

  private static PlannedSlide scheduleSlide(
      Map<String, String> replacements, List<StyledRange> styles) {
    return new PlannedSlide(
        "autoppt:schedule",
        OptionalInt.empty(),
        replacements,
        styles,
        "",
        OptionalDouble.empty(),
        0);
  }

  private static void assertCell(JsonNode request, int row, int column) {
    assertThat(request.get("objectId").asText()).isEqualTo(DerivedIds.derive("tbl4", ROW, 0));
    assertThat(request.at("/cellLocation/rowIndex").isInt()).isTrue();
    assertThat(request.at("/cellLocation/rowIndex").asInt()).isEqualTo(row);
    assertThat(request.at("/cellLocation/columnIndex").isInt()).isTrue();
    assertThat(request.at("/cellLocation/columnIndex").asInt()).isEqualTo(column);
  }

  private static void assertRange(JsonNode request, int start, int end) {
    assertThat(request.at("/textRange/type").asText()).isEqualTo("FIXED_RANGE");
    assertThat(request.at("/textRange/startIndex").asInt()).isEqualTo(start);
    assertThat(request.at("/textRange/endIndex").asInt()).isEqualTo(end);
  }

  @Test
  void theDatesRaisedEndingIsStyledInTheTableCellThatHoldsIt() throws Exception {
    readyCopy();
    PlannedSlide slide =
        scheduleSlide(
            Map.of("{Date}", "October 4th, 2026"),
            List.of(new StyledRange("{Date}", 9, 11, new Style.Superscript())));

    writer.writeRow(copy, new PlannedRow(ROW, List.of(slide)));

    JsonNode raised = only(batches().getFirst().get("requests"), "updateTextStyle");
    assertCell(raised, 0, 0);
    // "Next week " is 10 characters, so the ending "th" is at 19 to 21 of the cell's text.
    assertRange(raised, 19, 21);
    assertThat(raised.at("/style/baselineOffset").asText()).isEqualTo("SUPERSCRIPT");
    assertThat(raised.get("fields").asText()).isEqualTo("baselineOffset");
  }

  /**
   * The Slides API leaves a zero index out of a cell's location; the first cell is still row 0,
   * column 0.
   */
  @Test
  void theFirstCellIsRowZeroColumnZeroWhenItsLocationLeavesTheZeroIndexesOut() throws Exception {
    JsonNode location =
        FakeGoogleServer.JSON
            .readTree(SlidesFixtures.template())
            .at("/slides/3/pageElements/0/table/tableRows/0/tableCells/0/location");
    assertThat(location.isObject()).isTrue();
    assertThat(location.has("rowIndex")).isFalse();
    assertThat(location.has("columnIndex")).isFalse();
    readyCopy();
    PlannedSlide slide =
        scheduleSlide(
            Map.of("{Date}", "October 4th, 2026"),
            List.of(new StyledRange("{Date}", 9, 11, new Style.Superscript())));

    writer.writeRow(copy, new PlannedRow(ROW, List.of(slide)));

    assertCell(only(batches().getFirst().get("requests"), "updateTextStyle"), 0, 0);
  }

  @Test
  void aBulletInATableCellNamesTheTableAndTheCellOnEveryRequest() throws Exception {
    readyCopy();
    PlannedSlide slide =
        scheduleSlide(
            Map.of("{Worship Leader}", "\tMary"),
            List.of(new StyledRange("{Worship Leader}", 0, 5, new Style.BulletList(1, 36, 18))));

    writer.writeRow(copy, new PlannedRow(ROW, List.of(slide)));

    JsonNode requests = batches().getFirst().get("requests");
    JsonNode bullet = only(requests, "createParagraphBullets");
    assertCell(bullet, 2, 1);
    assertRange(bullet, 0, 5);
    JsonNode indent = only(requests, "updateParagraphStyle");
    assertCell(indent, 2, 1);
    assertRange(indent, 0, 4);
  }

  @Test
  void aStyledPlaceholderInNeitherAShapeNorACellFailsAndSendsNothing() throws Exception {
    readyCopy();
    PlannedSlide slide =
        scheduleSlide(
            Map.of("{Offering}", "1st"),
            List.of(new StyledRange("{Offering}", 1, 3, new Style.Superscript())));

    assertKind(
        () -> writer.writeRow(copy, new PlannedRow(ROW, List.of(slide))),
        Kind.Unexpected,
        "SLIDES_WRITE_PLACEHOLDER_NOT_FOUND");

    google.wire.verify(0, postRequestedFor(urlPathEqualTo(BATCH)));
  }

  private static final String NOTE = "Add the Chinese verse picture.";

  private static String pagePath(int index) {
    return READ + "/pages/" + DerivedIds.derive("s1", ROW, index);
  }

  /** A new slide as {@code presentations.pages.get} returns it, its notes shape holding text. */
  private static String pageWithNotes(int index, String notes) {
    return """
        {"objectId": "%s", "slideProperties": {"notesPage": {"objectId": "np%d",
          "notesProperties": {"speakerNotesObjectId": "nn%d"},
          "pageElements": [{"objectId": "nn%d", "shape": {"text": {"textElements": [
            {"textRun": {"content": "%s"}}]}}}]}}}"""
        .formatted(DerivedIds.derive("s1", ROW, index), index, index, index, notes);
  }

  private List<JsonNode> insertTexts() {
    List<JsonNode> inserts = new ArrayList<>();
    for (JsonNode batch : batches()) {
      batch
          .get("requests")
          .forEach(
              request -> {
                if (request.has("insertText")) {
                  inserts.add(request.get("insertText"));
                }
              });
    }
    return inserts;
  }

  @Test
  void theNoteIsWrittenIntoTheNewSlidesEmptyNotesAfterClearNotesAndTheRowsBatch() throws Exception {
    google.wire.stubFor(get(urlPathEqualTo(READ)).willReturn(okJson(SlidesFixtures.template())));
    google.wire.stubFor(post(urlPathEqualTo(BATCH)).willReturn(okJson("{}")));
    google.wire.stubFor(
        get(urlPathEqualTo(pagePath(0))).willReturn(okJson(pageWithNotes(0, "\\n"))));

    writer.clearNotes(copy);
    writer.writeRow(copy, new PlannedRow(ROW, List.of(notedSlide(NOTE))));

    List<JsonNode> sent = batches();
    assertThat(sent).hasSize(3);
    assertThat(sent.get(0).at("/requests/0").has("deleteText")).isTrue();
    assertThat(sent.get(1).at("/requests/0").has("duplicateObject")).isTrue();
    JsonNode insert = sent.get(2).at("/requests/0/insertText");
    assertThat(insert.get("objectId").asText()).isEqualTo("nn0");
    assertThat(insert.get("insertionIndex").asInt()).isZero();
    assertThat(insert.get("text").asText()).isEqualTo(NOTE);
    assertThat(sent.get(2).get("requests")).hasSize(1);
  }

  @Test
  void onlyTheSlideWithANoteHasItsNotesReadAndWritten() throws Exception {
    readyCopy();
    google.wire.stubFor(
        get(urlPathEqualTo(pagePath(1))).willReturn(okJson(pageWithNotes(1, "\\n"))));
    PlannedSlide plain = textSlide("12 I am the light", List.of());

    List<SlideRef> refs =
        writer.writeRow(copy, new PlannedRow(ROW, List.of(plain, notedSlide(NOTE), plain)));

    assertThat(refs).hasSize(3);
    google.wire.verify(1, getRequestedFor(urlPathEqualTo(pagePath(1))));
    google.wire.verify(0, getRequestedFor(urlPathEqualTo(pagePath(0))));
    google.wire.verify(0, getRequestedFor(urlPathEqualTo(pagePath(2))));
    assertThat(insertTexts())
        .extracting(insert -> insert.get("objectId").asText())
        .containsExactly("nn1");
  }

  @Test
  void aRetryAfterANoteWhoseReplyWasLostSendsNeitherTheRowNorTheNoteAgain() throws Exception {
    readyCopy();
    google.wire.stubFor(
        get(urlPathEqualTo(pagePath(0))).willReturn(okJson(pageWithNotes(0, "\\n"))));
    google.wire.stubFor(
        post(urlPathEqualTo(BATCH))
            .withRequestBody(containing("insertText"))
            .atPriority(1)
            .willReturn(aResponse().withStatus(503)));
    PlannedRow row = new PlannedRow(ROW, List.of(notedSlide(NOTE)));

    assertKind(() -> writer.writeRow(copy, row), Kind.ServerBusy, "SLIDES_WRITE_NOTE_503");
    // The note landed although its reply was lost.
    google.wire.stubFor(
        get(urlPathEqualTo(pagePath(0))).willReturn(okJson(pageWithNotes(0, NOTE + "\\n"))));
    List<SlideRef> refs = writer.writeRow(copy, row);

    assertThat(refs).containsExactly(new SlideRef(DerivedIds.derive("s1", ROW, 0)));
    assertThat(insertTexts()).hasSize(1);
    assertThat(batches())
        .filteredOn(batch -> batch.at("/requests/0").has("duplicateObject"))
        .hasSize(1);
    google.wire.verify(2, getRequestedFor(urlPathEqualTo(pagePath(0))));
  }

  @Test
  void aRetryAfterAFailedNoteWritesItOnceWithoutSendingTheRowAgain() throws Exception {
    readyCopy();
    google.wire.stubFor(get(urlPathEqualTo(pagePath(0))).willReturn(aResponse().withStatus(503)));
    PlannedRow row = new PlannedRow(ROW, List.of(notedSlide(NOTE)));

    assertKind(() -> writer.writeRow(copy, row), Kind.ServerBusy, "SLIDES_READ_NOTE_503");
    google.wire.stubFor(
        get(urlPathEqualTo(pagePath(0))).willReturn(okJson(pageWithNotes(0, "\\n"))));
    writer.writeRow(copy, row);

    assertThat(insertTexts())
        .extracting(insert -> insert.get("text").asText())
        .containsExactly(NOTE);
    assertThat(batches())
        .filteredOn(batch -> batch.at("/requests/0").has("duplicateObject"))
        .hasSize(1);
  }

  private static final String TRASH = "/drive/v3/files/copy1";

  /**
   * A Drive {@code files.update}: the standard transport has no {@code PATCH}, so the Google
   * library sends it as {@code POST} with {@code X-HTTP-Method-Override: PATCH}.
   */
  private static MappingBuilder patchByPost(String path) {
    return post(urlPathEqualTo(path)).withHeader("X-HTTP-Method-Override", equalTo("PATCH"));
  }

  private static RequestPatternBuilder patchByPostRequested(String path) {
    return postRequestedFor(urlPathEqualTo(path))
        .withHeader("X-HTTP-Method-Override", equalTo("PATCH"));
  }

  @Test
  void trashCopyMovesTheCopyToTheDriveTrashAndDoesNotDeleteIt() throws Exception {
    google.wire.stubFor(patchByPost(TRASH).willReturn(okJson("{\"id\": \"copy1\"}")));

    writer.trashCopy(copy);

    JsonNode body = google.jsonBodies(patchByPostRequested(TRASH)).getFirst();
    assertThat(body.get("trashed").asBoolean()).isTrue();
    google.wire.verify(
        patchByPostRequested(TRASH).withQueryParam("supportsAllDrives", equalTo("true")));
    google.wire.verify(0, deleteRequestedFor(urlPathEqualTo(TRASH)));
  }

  @Test
  void aFailedTrashIsSentOnceAndHasItsKind() {
    google.wire.stubFor(patchByPost(TRASH).willReturn(aResponse().withStatus(503)));

    assertKind(() -> writer.trashCopy(copy), Kind.ServerBusy, "DRIVE_TRASH_503");
    google.wire.verify(1, patchByPostRequested(TRASH));
  }

  @Test
  void finishMovesEachSlideByItselfInRowOrderThenDeletesTheTemplateSlidesAndMarkFinishedSetsSlides()
      throws Exception {
    readyCopy();
    google.wire.stubFor(patchByPost(UPDATE).willReturn(okJson("{\"id\": \"copy1\"}")));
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
    JsonNode mark = google.jsonBodies(patchByPostRequested(UPDATE)).getFirst();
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
