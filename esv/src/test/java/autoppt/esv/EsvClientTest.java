package autoppt.esv;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

import autoppt.core.log.RedactorHolder;
import autoppt.core.model.Passage;
import autoppt.core.model.Verse;
import autoppt.core.model.VerseRange;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import autoppt.core.testing.U2;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@U2
class EsvClientTest {

  /** Only for the test about the limit: 10 s becomes 2 s. */
  private static final Duration SHORT = Duration.ofSeconds(2);

  /** How long a stalled reply waits: far past the short limit and the standard 10 s. */
  private static final int STALL_MILLIS = 30_000;

  /** The most a timed-out call may take on a slow runner, far below the stall. */
  private static final long BOUND_MILLIS = 6_000;

  private static final String PATH = "/v3/passage/text/";
  private static final String SAVED_KEY = "esv-saved-key-123";

  private static final String JOHN_8_12 =
      """
      {"query": "John 8:12", "canonical": "John 8:12", "parsed": [[43008012, 43008012]],
       "passage_meta": [{"canonical": "John 8:12", "chapter_start": [43008001, 43008059]}],
       "passages": ["[12] Again Jesus spoke to them, saying, \\u201cI am the light of the world.\\n\
      Whoever follows me will not walk in darkness, but will have the light of life.\\u201d\\n\\n"]}
      """;

  // Bound to 127.0.0.1 and dialled there, as FakeGoogleServer is, so no other listener on the same
  // port can answer a test (a 501 reached EsvClientTest once on 2026-12-06).
  private final WireMockServer esv =
      new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort().gzipDisabled(true));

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

  private final EsvClient client = clientWith(EsvClient.REQUEST_TIMEOUT);

  private EsvClient clientWith(Duration timeout) {
    return new EsvClient(
        secrets,
        new EsvEndpoints(URI.create(("http://127.0.0.1:" + esv.port()) + PATH)),
        (level, line) -> {},
        timeout);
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
                8,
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

  // A reply that holds less than was asked (manual test 2026-12-05: "Psalms 1-100" made a PPT).

  /** A 200 reply: what ESV parsed the query as, and the passage it returned, by verse id. */
  private static String reply(String parsed, String canonical, int prevVerse, int nextVerse) {
    return """
        {"query": "q", "canonical": "%s", "parsed": %s,
         "passage_meta": [{"canonical": "%s", "chapter_start": [19001001, 19001006],
           "prev_verse": %d, "next_verse": %d}],
         "passages": ["[1] Blessed is the man [2] but his delight"]}
        """
        .formatted(canonical, parsed, canonical, prevVerse, nextVerse);
  }

  @Test
  void aReplyThatStopsBeforeTheEndOfTheParsedQueryIsTooLarge() {
    // Asked Psalms 1 to 100; the reply ends after 35:10, so the next verse is 35:11.
    answer(200, reply("[[19001001, 19100005]]", "Psalm 1\u201335:10", 0, 19035011));

    PortFailure partial = passageFailure("Psalms 1-100");

    assertThat(partial.kind()).isEqualTo(Kind.TooLarge);
    assertThat(partial.code()).isEqualTo("ESV_PASSAGE_PARTIAL");
  }

  @Test
  void aReplyThatStartsAfterTheStartOfTheParsedQueryIsTooLarge() {
    answer(200, reply("[[19001001, 19001006]]", "Psalm 1:3\u20136", 19001002, 19002001));

    assertThat(passageFailure("Psalm 1").code()).isEqualTo("ESV_PASSAGE_PARTIAL");
  }

  @Test
  void aWholeBookIsTooLargeEvenWhenTheReplyLooksComplete() {
    // ESV answers a bare book name with its first chapter and says nothing.
    answer(200, reply("[[19001001, 19001006]]", "Psalm 1", 0, 19002001));
    PortFailure psalms = passageFailure("Psalms");
    answer(200, reply("[[62001001, 62001010]]", "1 John 1", 0, 62002001));
    PortFailure firstJohn = passageFailure(" 1 John ");

    assertThat(psalms.kind()).isEqualTo(Kind.TooLarge);
    assertThat(psalms.code()).isEqualTo("ESV_PASSAGE_WHOLE_BOOK");
    assertThat(firstJohn.code()).isEqualTo("ESV_PASSAGE_WHOLE_BOOK");
  }

  @Test
  void aReplyThatCoversEveryParsedRangeIsAPassage() throws Exception {
    answer(
        200,
        reply("[[19001001, 19001002], [19001004, 19001004]]", "Psalm 1:1\u20132, 4", 0, 19001005));

    assertThat(client.passage("Psalm 1:1-2, 4").canonicalReference())
        .isEqualTo("Psalm 1:1\u20132, 4");
    // A verse past the end of a chapter is parsed as asked; the reply still covers it.
    answer(200, reply("[[19023001, 19023010]]", "Psalm 23", 19022031, 19024001));
    assertThat(client.passage("Psalm 23:1-10").canonicalReference()).isEqualTo("Psalm 23");
  }

  // Chapters in the passage text (David's rule 2026-12-05: a new chapter starts a new slide).

  @Test
  void aChapterAndVerseNumberMarksTheFirstVerseOfANewChapter() {
    assertThat(EsvClient.verses("[30] a\n[31] b [2:1] c [2] d", false, 1))
        .containsExactly(
            new Verse(1, 30, "a"),
            new Verse(1, 31, "b"),
            new Verse(2, 1, "c"),
            new Verse(2, 2, "d"));
  }

  @Test
  void aVerseNumberThatDropsMarksANewChapterToo() {
    assertThat(EsvClient.verses("[5] a [6] b [1] c [2] d", false, 4))
        .containsExactly(
            new Verse(4, 5, "a"), new Verse(4, 6, "b"), new Verse(5, 1, "c"), new Verse(5, 2, "d"));
  }

  // Chapters from the ESV verse ids and the parsed ranges (Q28).

  private PortFailure malformed(String reply) {
    answer(200, reply);
    return passageFailure("John 3:16");
  }

  @Test
  void aOneChapterPassageTakesItsChapterFromTheVerseIdAndKeepsTheParsedRange() throws Exception {
    answer(
        200,
        """
        {"query": "John 3:16-18", "canonical": "John 3:16\\u201318",
         "parsed": [[43003016, 43003018]],
         "passage_meta": [{"canonical": "John 3:16\\u201318",
           "chapter_start": [43003001, 43003036], "prev_verse": 43003015, "next_verse": 43003019}],
         "passages": ["[16] For God so loved [17] For God did not send [18] Whoever believes"]}
        """);

    Passage passage = client.passage("John 3:16-18");

    assertThat(passage.verses())
        .extracting(Verse::chapter, Verse::number)
        .containsExactly(tuple(3, 16), tuple(3, 17), tuple(3, 18));
    assertThat(passage.parsedRanges()).containsExactly(new VerseRange(43003016, 43003018));
  }

  @Test
  void aPassageAcrossChaptersGivesEachVerseItsOwnChapter() throws Exception {
    answer(
        200,
        """
        {"query": "Genesis 1:30-2:3", "canonical": "Genesis 1:30\\u20132:3",
         "parsed": [[1001030, 1002003]],
         "passage_meta": [{"canonical": "Genesis 1:30\\u20132:3",
           "chapter_start": [1001001, 1001031], "prev_verse": 1001029, "next_verse": 1002004}],
         "passages": ["[30] And to every beast [31] And God saw\\n\\n[2:1] Thus the heavens \
        [2] And on the seventh day [3] So God blessed"]}
        """);

    Passage passage = client.passage("Genesis 1:30-2:3");

    assertThat(passage.verses())
        .extracting(Verse::chapter, Verse::number)
        .containsExactly(tuple(1, 30), tuple(1, 31), tuple(2, 1), tuple(2, 2), tuple(2, 3));
    assertThat(passage.parsedRanges()).containsExactly(new VerseRange(1001030, 1002003));
  }

  @Test
  void aPassageThatIsNotContinuousKeepsEachParsedRangeAndEachPartsChapter() throws Exception {
    // Counting chapters from the verse numbers would put 24:3 in chapter 23, after 23:1.
    answer(
        200,
        """
        {"query": "Psalm 23:1, 24:3", "canonical": "Psalm 23:1; Psalm 24:3",
         "parsed": [[19023001, 19023001], [19024003, 19024003]],
         "passage_meta": [
           {"canonical": "Psalm 23:1", "chapter_start": [19023001, 19023006]},
           {"canonical": "Psalm 24:3", "chapter_start": [19024001, 19024010]}],
         "passages": ["[1] The LORD is my shepherd", "[3] Who shall ascend the hill"]}
        """);

    Passage passage = client.passage("Psalm 23:1, 24:3");

    assertThat(passage.verses())
        .extracting(Verse::chapter, Verse::number)
        .containsExactly(tuple(23, 1), tuple(24, 3));
    assertThat(passage.parsedRanges())
        .containsExactly(new VerseRange(19023001, 19023001), new VerseRange(19024003, 19024003));
  }

  @Test
  void anOmittedVerseReturnsItsNeighboursWithTheRangeThatWasAskedFor() throws Exception {
    // The developer's test: ESV leaves out Matthew 18:11 and returns 18:10 and 18:12.
    answer(
        200,
        """
        {"query": "Matthew 18:11", "canonical": "Matthew 18:10\\u201312",
         "parsed": [[40018011, 40018011]],
         "passage_meta": [{"canonical": "Matthew 18:10\\u201312",
           "chapter_start": [40018001, 40018035], "prev_verse": 40018009, "next_verse": 40018013}],
         "passages": ["[10] See that you do not despise [12] What do you think?"]}
        """);

    Passage passage = client.passage("Matthew 18:11");

    assertThat(passage.verses())
        .extracting(Verse::chapter, Verse::number)
        .containsExactly(tuple(18, 10), tuple(18, 12));
    assertThat(passage.parsedRanges()).containsExactly(new VerseRange(40018011, 40018011));
  }

  @Test
  void aReplyWithNoVerseIdOrAnUnreadableParsedRangeIsMalformed() {
    PortFailure noId =
        malformed(
            """
            {"query": "q", "canonical": "John 3:16", "parsed": [[43003016, 43003016]],
             "passage_meta": [{"canonical": "John 3:16"}],
             "passages": ["[16] For God so loved"]}
            """);
    PortFailure badRange =
        malformed(
            """
            {"query": "q", "canonical": "John 3:16", "parsed": [[43003016, 0]],
             "passage_meta": [{"canonical": "John 3:16", "chapter_start": [43003001, 43003036]}],
             "passages": ["[16] For God so loved"]}
            """);

    assertThat(noId.kind()).isEqualTo(Kind.Malformed);
    assertThat(noId.code()).isEqualTo("ESV_PASSAGE_NO_VERSE_ID");
    assertThat(badRange.kind()).isEqualTo(Kind.Malformed);
    assertThat(badRange.code()).isEqualTo("ESV_PASSAGE_BAD_PARSED");
  }

  @Test
  void aReplyWithNoParsedRangeIsMalformedNotAVerseTheEsvLeavesOut() {
    // Without the ranges ESV parsed, the layout would read every verse as left out (BR2.8).
    PortFailure noParsed =
        malformed(
            """
            {"query": "q", "canonical": "John 3:16",
             "passage_meta": [{"canonical": "John 3:16", "chapter_start": [43003001, 43003036]}],
             "passages": ["[16] For God so loved"]}
            """);
    PortFailure emptyParsed =
        malformed(
            """
            {"query": "q", "canonical": "John 3:16", "parsed": [],
             "passage_meta": [{"canonical": "John 3:16", "chapter_start": [43003001, 43003036]}],
             "passages": ["[16] For God so loved"]}
            """);

    assertThat(noParsed.kind()).isEqualTo(Kind.Malformed);
    assertThat(noParsed.code()).isEqualTo("ESV_PASSAGE_NO_PARSED");
    assertThat(emptyParsed.code()).isEqualTo("ESV_PASSAGE_NO_PARSED");
  }

  // Psalm 119's acrostic headings (manual test 2026-12-05: "Beth" ended verse 8). ESV keeps them
  // in the text with include-headings=false, each on its own line between two stanzas.

  private static String psalm119(String canonical, String text) {
    return """
        {"query": "q", "canonical": "%s", "parsed": [[19119001, 19119176]],
         "passage_meta": [{"canonical": "%s", "chapter_start": [19119001, 19119176]}],
         "passages": ["%s"]}
        """
        .formatted(canonical, canonical, text);
  }

  @Test
  void psalm119sAcrosticHeadingsAreNotPartOfTheVerseBefore() throws Exception {
    answer(
        200,
        psalm119(
            "Psalm 119:7\u201310",
            "[7] I will praise you.\\n[8] do not utterly forsake me!\\n\\n"
                + "Beth\\n\\n[9] How can a young man keep his way pure?\\n"
                + "[10] With my whole heart I seek you;"));

    List<Verse> verses = client.passage("Psalm 119:7-10").verses();

    assertThat(verses)
        .containsExactly(
            new Verse(119, 7, "I will praise you."),
            new Verse(119, 8, "do not utterly forsake me!"),
            new Verse(119, 9, "How can a young man keep his way pure?"),
            new Verse(119, 10, "With my whole heart I seek you;"));
  }

  @Test
  void everyAcrosticHeadingIsRemovedIncludingTheTwoWordOneAndIndentedOnes() {
    String text =
        "[160] a\n\n  Sin and Shin  \n\n[161] b\n\nTaw\n\n[169] c\n\n\u05D0 Aleph\n\n[170] d";

    assertThat(EsvClient.verses(text, true, 119))
        .extracting(Verse::text)
        .containsExactly("a", "b", "c", "d");
  }

  @Test
  void aLineThatOnlyLooksLikeAHeadingIsKeptOutsidePsalm119() throws Exception {
    answer(200, psalm119("Job 1:1\u20132", "[1] a\\n\\nHe\\n\\n[2] b"));
    assertThat(client.passage("Job 1:1-2").verses().getFirst().text()).isEqualTo("a He");

    // Inside Psalm 119 a heading name inside a line of text is kept.
    assertThat(EsvClient.verses("[1] the house of Beth\n[2] b", true, 119).getFirst().text())
        .isEqualTo("the house of Beth");
  }

  @Test
  void theFirstVerseOfAPassageIsInTheChapterOfItsVerseIdNeverOneMore() {
    assertThat(EsvClient.verses("[24:1] a [2] b", false, 24))
        .containsExactly(new Verse(24, 1, "a"), new Verse(24, 2, "b"));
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
    long limit = SHORT.toMillis();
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

  // The call line (FR15.4 as changed 2026-12-05): the typed reference and the canonical
  // reference may be logged; the passage text never; the key never.

  private final List<String> lines = new ArrayList<>();

  private EsvClient loggedClient() {
    return new EsvClient(
        secrets,
        new EsvEndpoints(URI.create(("http://127.0.0.1:" + esv.port()) + PATH)),
        (level, line) -> lines.add(level + " " + line));
  }

  @AfterEach
  void clearRedactor() {
    RedactorHolder.clearForTests();
  }

  @Test
  void theCallLineFormatsTheQueryTheCanonicalReferenceTheFailureAndTheTime() {
    assertThat(EsvClient.callLog("ESV_PASSAGE", "John 8:12", Optional.of("John 8:12"), 42))
        .isEqualTo("esv call=ESV_PASSAGE ref=\"John 8:12\" canonical=\"John 8:12\" ms=42");
    assertThat(EsvClient.callLog("ESV_KEY_CHECK", EsvClient.CHECK_QUERY, Optional.empty(), 7))
        .isEqualTo("esv call=ESV_KEY_CHECK ref=\"John 1:1\" ms=7");
    assertThat(
            EsvClient.failedCallLog(
                "ESV_PASSAGE",
                "Jhon 3:16",
                new PortFailure(Kind.NotFound, "ESV_PASSAGE_NO_TEXT"),
                210))
        .isEqualTo(
            "esv call=ESV_PASSAGE ref=\"Jhon 3:16\" kind=NotFound code=ESV_PASSAGE_NO_TEXT"
                + " ms=210");
    assertThat(EsvClient.callLog("ESV_PASSAGE", "a\nb\"", Optional.of("x\u2028y"), 1))
        .isEqualTo("esv call=ESV_PASSAGE ref=\"ab\\\"\" canonical=\"xy\" ms=1");
    assertThat(EsvClient.callLog("ESV_PASSAGE", "Jn 3:16", Optional.of("John 3:16\u201317"), 5))
        .isEqualTo("esv call=ESV_PASSAGE ref=\"Jn 3:16\" canonical=\"John 3:16\u201317\" ms=5");
  }

  @Test
  void aPassageCallLogsTheTypedAndCanonicalReferenceButNeverThePassageText() throws Exception {
    answer(200, JOHN_8_12);

    loggedClient().passage("Jn 8:12");

    assertThat(lines).hasSize(1);
    assertThat(lines.getFirst())
        .matches("INFO esv call=ESV_PASSAGE ref=\"Jn 8:12\" canonical=\"John 8:12\" ms=\\d+");
    assertThat(lines.getFirst()).doesNotContain("light", "Jesus", "darkness", SAVED_KEY);
  }

  @Test
  void anUnreadableReplyIsMalformed() {
    // The reply-size cap is removed (Changed 2026-12-06, simplification).
    answer(200, "{not json");

    assertThat(passageFailure("John 1:1").kind()).isEqualTo(Kind.Malformed);
  }
}
