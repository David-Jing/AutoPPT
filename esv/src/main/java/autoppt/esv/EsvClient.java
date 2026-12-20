package autoppt.esv;

import autoppt.core.config.SafeParsing;
import autoppt.core.log.LogRef;
import autoppt.core.model.Passage;
import autoppt.core.model.Verse;
import autoppt.core.model.VerseRange;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.inject.Inject;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * The ESV passage text service (contracts C1 and C11, security-design S5). The key goes in the
 * {@code Authorization: Token} header and never in the address; the reference is sent as an encoded
 * query parameter; every call is one request with a 10 s connect timeout and a 10 s whole-call
 * limit ({@code sendAsync(...).get(timeout)}, the request cancelled when the time is up), and no
 * reply cap (Changed 2026-12-06, simplification).
 *
 * <p>Error mapping (C11): an empty {@code passages} list, a reply with no passage text, a 404, or a
 * 400 whose body says the reference was not understood is {@code NotFound}; a reply saying the
 * query is over 500 verses or half a book is {@code TooLarge}, and so is a 200 reply that holds
 * less than was asked (changed 2026-12-05, manual test: ESV returns part of a passage over its
 * limit without saying so): a whole book asked for by name ({@code ESV_PASSAGE_WHOLE_BOOK}), or a
 * returned passage that starts after or ends before the verse range ESV says it parsed, read from
 * {@code parsed} and {@code passage_meta[].prev_verse} and {@code next_verse} ({@code
 * ESV_PASSAGE_PARTIAL}); 401 and 403 are {@code KeyRejected}; 429 is {@code RateLimited} with the
 * wait hint from {@code Retry-After} or the throttle message; 5xx is {@code ServerBusy}; a reply
 * that cannot be parsed is {@code Malformed}; a timeout is {@code TimedOut}; a network failure is
 * {@code ConnectionLost}; any other status is {@code Unexpected}. Codes hold the call name and the
 * status only.
 *
 * <p>In Psalm 119 the acrostic stanza headings, which the text keeps even with {@code
 * include-headings=false}, are removed when they stand on their own line (changed 2026-12-05).
 *
 * <p>Each call logs one line (FR15.4 as changed 2026-12-05): the call name, the query as typed and,
 * for a passage, the canonical reference ESV returned, both through {@link LogRef}, so secrets are
 * removed and each is quoted and cut to one line of at most 100 characters (changed 2026-12-06,
 * S9); then the result kind and code, and the time. Nothing logged holds the key or the passage
 * text. The key check logs its fixed query, {@value #CHECK_QUERY}.
 */
public final class EsvClient implements BibleSource {

  private static final Logger LOG = LoggerFactory.getLogger(EsvClient.class);

  /** The inexpensive passage asked for by the key check. */
  static final String CHECK_QUERY = "John 1:1";

  /**
   * A verse number in the text: {@code [16]}, or {@code [2:1]} on the first verse of a new chapter
   * when a passage crosses chapters (changed 2026-12-05).
   */
  private static final Pattern VERSE_NUMBER = Pattern.compile("\\[(?:(\\d{1,3}):)?(\\d{1,3})\\]");

  /**
   * A reference with no chapter: an optional book number and a book name only, which asks for the
   * whole book (changed 2026-12-05, manual test).
   */
  private static final Pattern WHOLE_BOOK = Pattern.compile("(?:[1-3]\\s*)?\\p{L}[\\p{L}\\s.]*");

  /**
   * A Psalm 119 acrostic heading on its own line, such as {@code Beth}: the Hebrew letter that
   * names each stanza, which the text keeps even with {@code include-headings=false} (manual test
   * 2026-12-05). The names are the ESV's spelling; a Hebrew letter before the name is allowed.
   */
  private static final Pattern ACROSTIC_HEADING =
      Pattern.compile(
          "(?<=\\n)[ \\t]*(?:[\\u05D0-\\u05EA][ \\t]*)?(?:Aleph|Beth|Gimel|Daleth|He|Waw|Zayin|Heth"
              + "|Teth|Yodh|Kaph|Lamedh|Mem|Nun|Samekh|Ayin|Pe|Tsadhe|Qoph|Resh|Sin and Shin|Taw)"
              + "[ \\t]*(?=\\n|$)");

  /** A canonical reference within Psalm 119, the one acrostic psalm with headings. */
  private static final Pattern PSALM_119 = Pattern.compile("Psalm 119(?![0-9])");

  private static final Pattern WAIT_SECONDS = Pattern.compile("(\\d{1,6})\\s*seconds?");
  private static final Pattern WHITESPACE = Pattern.compile("\\s+");

  /** The fixed options of C11; only {@code q} changes. */
  private static final Map<String, String> OPTIONS = options();

  /** Connect timeout of every ESV request (NFR2.4). */
  static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

  /** Request timeout and whole-call limit of a passage and of the key check (NFR2.6). */
  static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

  private final SecretStore secrets;
  private final EsvEndpoints endpoints;
  private final HttpClient client;
  private final BiConsumer<Level, String> log;
  private final Duration timeout;

  /** A client that reads the key from {@code secrets} and calls the {@code endpoints} address. */
  @Inject
  public EsvClient(SecretStore secrets, EsvEndpoints endpoints) {
    this(secrets, endpoints, (level, line) -> LOG.atLevel(level).log("{}", line));
  }

  /** A client whose call lines go to {@code log}; for tests, which have no log provider. */
  EsvClient(SecretStore secrets, EsvEndpoints endpoints, BiConsumer<Level, String> log) {
    this(secrets, endpoints, log, REQUEST_TIMEOUT);
  }

  /** For tests: a shorter request timeout and whole-call limit. */
  EsvClient(
      SecretStore secrets,
      EsvEndpoints endpoints,
      BiConsumer<Level, String> log,
      Duration timeout) {
    this.timeout = Objects.requireNonNull(timeout, "timeout");
    this.log = Objects.requireNonNull(log, "log");
    this.secrets = Objects.requireNonNull(secrets, "secret store");
    this.endpoints = Objects.requireNonNull(endpoints, "endpoints");
    this.client =
        HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();
  }

  private static Map<String, String> options() {
    Map<String, String> options = new TreeMap<>();
    options.put("include-passage-references", "false");
    options.put("include-verse-numbers", "true");
    options.put("include-first-verse-numbers", "true");
    options.put("include-footnotes", "false");
    options.put("include-headings", "false");
    options.put("include-short-copyright", "false");
    options.put("include-selahs", "false");
    options.put("indent-poetry", "false");
    options.put("line-length", "0");
    return Collections.unmodifiableMap(options);
  }

  @Override
  public Passage passage(String reference) throws PortFailure {
    Objects.requireNonNull(reference, "reference");
    if (reference.isBlank()) {
      throw new PortFailure(Kind.NotFound, "ESV_EMPTY_REFERENCE");
    }
    String key = savedKey();
    // The reply is read inside the logged call, so a reply with no text is logged as NotFound and
    // a passage as its canonical reference.
    return logged(
        "ESV_PASSAGE",
        reference,
        () -> toPassage(reference, call("ESV_PASSAGE", key, reference)),
        passage -> Optional.of(passage.canonicalReference()));
  }

  @Override
  public void checkKey(String candidateEsvKey) throws PortFailure {
    if (candidateEsvKey == null || candidateEsvKey.isBlank()) {
      throw new PortFailure(Kind.KeyRejected, "ESV_KEY_EMPTY");
    }
    logged(
        "ESV_KEY_CHECK",
        CHECK_QUERY,
        () -> call("ESV_KEY_CHECK", candidateEsvKey, CHECK_QUERY),
        reply -> Optional.empty());
  }

  /** One step of a call that may fail with a {@link PortFailure}. */
  @FunctionalInterface
  private interface Step<T> {
    T run() throws PortFailure;
  }

  /** Runs the step and logs one call line: its result or its failure, and the time it took. */
  private <T> T logged(
      String code, String query, Step<T> step, Function<T, Optional<String>> canonical)
      throws PortFailure {
    long start = System.nanoTime();
    try {
      T result = step.run();
      log.accept(Level.INFO, callLog(code, query, canonical.apply(result), millisSince(start)));
      return result;
    } catch (PortFailure failure) {
      log.accept(Level.INFO, failedCallLog(code, query, failure, millisSince(start)));
      throw failure;
    }
  }

  private String savedKey() throws PortFailure {
    return secrets
        .load()
        .map(Secrets::keys)
        .map(SetupKeys::esvKey)
        .orElseThrow(() -> new PortFailure(Kind.KeyRejected, "ESV_KEY_MISSING"));
  }

  private JsonNode call(String code, String key, String query) throws PortFailure {
    HttpRequest request =
        HttpRequest.newBuilder(address(query))
            .timeout(timeout)
            .header("Authorization", "Token " + key)
            .header("Accept", "application/json")
            .GET()
            .build();
    CompletableFuture<HttpResponse<byte[]>> future =
        client.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
    HttpResponse<byte[]> response;
    try {
      // The whole-call limit: the request timeout covers only the headers (overrides item 16).
      response = future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException e) {
      future.cancel(true);
      throw new PortFailure(Kind.TimedOut, code + "_TIMED_OUT", e);
    } catch (InterruptedException e) {
      future.cancel(true);
      Thread.currentThread().interrupt();
      throw new PortFailure(Kind.TimedOut, code + "_CANCELLED");
    } catch (ExecutionException e) {
      throw networkFailure(code, e.getCause());
    }
    return answer(code, response);
  }

  private URI address(String query) {
    StringBuilder text = new StringBuilder(endpoints.passageText().toString());
    text.append("?q=").append(encode(query));
    OPTIONS.forEach((name, value) -> text.append('&').append(name).append('=').append(value));
    return URI.create(text.toString());
  }

  /** UTF-8 form encoding, with a space as {@code %20} rather than {@code +}. */
  static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
  }

  /**
   * A timeout (connect or request) is {@code TimedOut}; any other I/O failure is a network one;
   * anything else is {@code Unexpected}.
   */
  private static PortFailure networkFailure(String code, Throwable cause) {
    if (cause instanceof HttpTimeoutException) {
      return new PortFailure(Kind.TimedOut, code + "_TIMED_OUT", cause);
    }
    if (cause instanceof IOException) {
      return new PortFailure(Kind.ConnectionLost, code + "_NETWORK", cause);
    }
    return new PortFailure(Kind.Unexpected, code + "_UNEXPECTED", cause);
  }

  private static JsonNode answer(String code, HttpResponse<byte[]> response) throws PortFailure {
    int status = response.statusCode();
    String body = new String(response.body(), StandardCharsets.UTF_8);
    String prefix = code + "_" + status;
    if (status == 200) {
      JsonNode reply = parse(code, body);
      if (saysTooLarge(reply.path("detail").asText(""))) {
        throw new PortFailure(Kind.TooLarge, code + "_TOO_MANY_VERSES");
      }
      return reply;
    }
    if (status == 400) {
      String detail = detailOf(body);
      if (saysTooLarge(detail)) {
        throw new PortFailure(Kind.TooLarge, code + "_TOO_MANY_VERSES");
      }
      throw new PortFailure(Kind.NotFound, prefix);
    }
    if (status == 401 || status == 403) {
      throw new PortFailure(Kind.KeyRejected, prefix);
    }
    if (status == 404) {
      throw new PortFailure(Kind.NotFound, prefix);
    }
    if (status == 429) {
      Optional<Duration> hint = waitHint(response, body);
      throw hint.map(h -> PortFailure.rateLimited(h, prefix))
          .orElseGet(() -> new PortFailure(Kind.RateLimited, prefix));
    }
    if (status >= 500) {
      throw new PortFailure(Kind.ServerBusy, prefix);
    }
    throw new PortFailure(Kind.Unexpected, prefix);
  }

  private static JsonNode parse(String code, String body) throws PortFailure {
    try {
      JsonNode reply = SafeParsing.json().readTree(body);
      if (reply == null || !reply.isObject()) {
        throw new PortFailure(Kind.Malformed, code + "_MALFORMED");
      }
      return reply;
    } catch (JacksonException e) {
      throw new PortFailure(Kind.Malformed, code + "_MALFORMED", e);
    }
  }

  private static String detailOf(String body) {
    try {
      JsonNode reply = SafeParsing.json().readTree(body);
      return reply == null ? "" : reply.path("detail").asText("");
    } catch (JacksonException e) {
      return body;
    }
  }

  /** The service's message for a query over 500 verses or half a book (FR5.11). */
  static boolean saysTooLarge(String detail) {
    String text = detail.toLowerCase(Locale.ROOT);
    return text.contains("500 verses") || (text.contains("half") && text.contains("book"));
  }

  private static Optional<Duration> waitHint(HttpResponse<byte[]> response, String body) {
    Optional<String> header = response.headers().firstValue("Retry-After");
    if (header.isPresent()) {
      try {
        long seconds = Long.parseLong(header.get().trim());
        if (seconds >= 0) {
          return Optional.of(Duration.ofSeconds(seconds));
        }
      } catch (NumberFormatException notSeconds) {
        // Fall back to the throttle message.
      }
    }
    Matcher matcher = WAIT_SECONDS.matcher(detailOf(body));
    return matcher.find()
        ? Optional.of(Duration.ofSeconds(Long.parseLong(matcher.group(1))))
        : Optional.empty();
  }

  private static Passage toPassage(String reference, JsonNode reply) throws PortFailure {
    String canonical = canonical(reply);
    boolean acrostic = PSALM_119.matcher(canonical).lookingAt();
    List<JsonNode> passages = items(reply.path("passages"));
    List<JsonNode> meta = items(reply.path("passage_meta"));
    List<Verse> verses = new ArrayList<>();
    for (int i = 0; i < passages.size(); i++) {
      String text = passages.get(i).asText("");
      if (VERSE_NUMBER.matcher(text).find()) {
        verses.addAll(verses(text, acrostic, firstChapter(meta, i)));
      }
    }
    if (verses.isEmpty()) {
      throw new PortFailure(Kind.NotFound, "ESV_PASSAGE_NO_TEXT");
    }
    if (WHOLE_BOOK.matcher(reference.strip()).matches()) {
      // No book can be fetched whole: it is always over half a book (FR5.11).
      throw new PortFailure(Kind.TooLarge, "ESV_PASSAGE_WHOLE_BOOK");
    }
    if (lessThanParsed(reply)) {
      throw new PortFailure(Kind.TooLarge, "ESV_PASSAGE_PARTIAL");
    }
    if (canonical.isEmpty()) {
      throw new PortFailure(Kind.Malformed, "ESV_PASSAGE_NO_REFERENCE");
    }
    return new Passage(reference, canonical, parsedRanges(reply), verses);
  }

  /**
   * The chapter of a passage's first verse, from the verse id {@code BBCCCVVV} of the first verse
   * of its chapter ({@code passage_meta[i].chapter_start}; Q28). The text gives no id per verse, so
   * a later chapter in the passage is read from its {@code [c:n]} number ({@link #verses}).
   */
  private static int firstChapter(List<JsonNode> meta, int index) throws PortFailure {
    long id = index < meta.size() ? meta.get(index).path("chapter_start").path(0).asLong(0) : 0;
    int chapter = (int) (id / 1000 % 1000);
    if (chapter < 1) {
      throw new PortFailure(Kind.Malformed, "ESV_PASSAGE_NO_VERSE_ID");
    }
    return chapter;
  }

  /**
   * The verse ranges ESV parsed the query as, from {@code parsed} (Q28). A reply with none is
   * malformed: without them the layout would read every verse as left out (BR2.8).
   */
  private static List<VerseRange> parsedRanges(JsonNode reply) throws PortFailure {
    if (reply.path("parsed").isEmpty()) {
      throw new PortFailure(Kind.Malformed, "ESV_PASSAGE_NO_PARSED");
    }
    List<VerseRange> ranges = new ArrayList<>();
    for (JsonNode range : reply.path("parsed")) {
      int first = range.path(0).asInt(0);
      int last = range.path(1).asInt(0);
      if (first < 1 || last < first) {
        throw new PortFailure(Kind.Malformed, "ESV_PASSAGE_BAD_PARSED");
      }
      ranges.add(new VerseRange(first, last));
    }
    return ranges;
  }

  /** The reference line: each {@code passage_meta} canonical, else the reply's; may be empty. */
  private static String canonical(JsonNode reply) {
    String canonical =
        items(reply.path("passage_meta")).stream()
            .map(meta -> meta.path("canonical").asText("").trim())
            .filter(c -> !c.isEmpty())
            .collect(Collectors.joining("; "));
    return canonical.isEmpty() ? reply.path("canonical").asText("").trim() : canonical;
  }

  /**
   * True when the returned passage starts after the start, or ends before the end, of the verse
   * ranges ESV parsed the query as. Verse ids are {@code BBCCCVVV} numbers, so they order verses
   * across chapters and books. A reply without these fields is not checked.
   */
  static boolean lessThanParsed(JsonNode reply) {
    long askedStart = Long.MAX_VALUE;
    long askedEnd = 0;
    for (JsonNode range : reply.path("parsed")) {
      long start = range.path(0).asLong(0);
      long end = range.path(1).asLong(0);
      if (start > 0 && end > 0) {
        askedStart = Math.min(askedStart, start);
        askedEnd = Math.max(askedEnd, end);
      }
    }
    List<JsonNode> meta = items(reply.path("passage_meta"));
    if (askedEnd == 0 || meta.isEmpty()) {
      return false;
    }
    long before = meta.getFirst().path("prev_verse").asLong(0);
    long after = meta.getLast().path("next_verse").asLong(0);
    return (before > 0 && before >= askedStart) || (after > 0 && after <= askedEnd);
  }

  /**
   * Splits one passage's text at each {@code [n]} or {@code [c:n]} verse number; line breaks become
   * spaces. The first verse is in {@code firstChapter}, the chapter of its verse id. A later verse
   * with a {@code [c:n]} number is in chapter c; one whose number is not above the one before it
   * starts the next chapter; any other is in the chapter of the verse before it. With {@code
   * acrostic}, Psalm 119's stanza headings on their own lines are removed first, so a heading never
   * ends the verse before it.
   */
  static List<Verse> verses(String text, boolean acrostic, int firstChapter) {
    if (acrostic) {
      text = ACROSTIC_HEADING.matcher(text).replaceAll("");
    }
    List<Verse> verses = new ArrayList<>();
    Matcher matcher = VERSE_NUMBER.matcher(text);
    int number = -1;
    int markedChapter = 0;
    int textStart = 0;
    while (matcher.find()) {
      addVerse(
          verses, firstChapter, markedChapter, number, text.substring(textStart, matcher.start()));
      markedChapter = matcher.group(1) == null ? 0 : Integer.parseInt(matcher.group(1));
      number = Integer.parseInt(matcher.group(2));
      textStart = matcher.end();
    }
    addVerse(verses, firstChapter, markedChapter, number, text.substring(textStart));
    return verses;
  }

  /** Adds the verse when it has a number and text; {@code markedChapter} is 0 when unmarked. */
  private static void addVerse(
      List<Verse> verses, int firstChapter, int markedChapter, int number, String raw) {
    String verseText = WHITESPACE.matcher(raw).replaceAll(" ").trim();
    if (number < 0 || verseText.isEmpty()) {
      return;
    }
    int chapter;
    if (verses.isEmpty()) {
      chapter = firstChapter;
    } else if (markedChapter > 0) {
      chapter = markedChapter;
    } else if (number <= verses.getLast().number()) {
      chapter = verses.getLast().chapter() + 1;
    } else {
      chapter = verses.getLast().chapter();
    }
    verses.add(new Verse(chapter, number, verseText));
  }

  private static List<JsonNode> items(JsonNode array) {
    List<JsonNode> items = new ArrayList<>();
    array.forEach(items::add);
    return items;
  }

  /**
   * The INFO line of a call that worked: {@code esv call=<code> ref="<query>"}, then for a passage
   * {@code canonical="<reference ESV returned>"} ({@link LogRef#canonical}), then {@code
   * ms=<time>}. A call with no canonical reference, the key check, has no {@code canonical} field.
   * Never the passage text or the key.
   */
  static String callLog(String code, String query, Optional<String> canonical, long millis) {
    String line = "esv call=" + code + " " + LogRef.of(query);
    if (canonical.isPresent()) {
      line += " " + LogRef.canonical(canonical.get());
    }
    return line + " ms=" + millis;
  }

  /** The INFO line of a failed call: {@code esv call=<code> ref="..." kind= code= ms=}. */
  static String failedCallLog(String code, String query, PortFailure failure, long millis) {
    return "esv call="
        + code
        + " "
        + LogRef.of(query)
        + " kind="
        + failure.kind()
        + " code="
        + failure.code()
        + " ms="
        + millis;
  }

  private static long millisSince(long start) {
    return (System.nanoTime() - start) / 1_000_000;
  }
}
