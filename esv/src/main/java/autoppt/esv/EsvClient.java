package autoppt.esv;

import autoppt.core.config.SafeParsing;
import autoppt.core.http.LimitedBodyHandler;
import autoppt.core.http.ReplyTooLargeException;
import autoppt.core.model.Passage;
import autoppt.core.model.Verse;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import autoppt.core.time.CallDeadline;
import autoppt.core.time.TimeLimits;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The ESV passage text service (contracts C1 and C11, security-design S5). The key goes in the
 * {@code Authorization: Token} header and never in the address; the reference is sent as an encoded
 * query parameter; every call has the 10 s whole-call limit and a 10 MB reply limit.
 *
 * <p>Error mapping (C11): an empty {@code passages} list, a reply with no passage text, a 404, or a
 * 400 whose body says the reference was not understood is {@code NotFound}; a reply saying the
 * query is over 500 verses or half a book is {@code TooLarge}; 401 and 403 are {@code KeyRejected};
 * 429 is {@code RateLimited} with the wait hint from {@code Retry-After} or the throttle message;
 * 5xx is {@code ServerBusy}; a reply over 10 MB or one that cannot be parsed is {@code Malformed};
 * the limit is {@code TimedOut}; a network failure is {@code ConnectionLost}; any other status is
 * {@code Unexpected}. Codes hold the call name and the status only. Nothing logged holds the key,
 * the reference or the passage text.
 */
public final class EsvClient implements BibleSource {

  private static final Logger LOG = LoggerFactory.getLogger(EsvClient.class);

  /** The inexpensive passage asked for by the key check. */
  static final String CHECK_QUERY = "John 1:1";

  private static final Pattern VERSE_NUMBER = Pattern.compile("\\[(\\d{1,3})\\]");
  private static final Pattern WAIT_SECONDS = Pattern.compile("(\\d{1,6})\\s*seconds?");
  private static final Pattern WHITESPACE = Pattern.compile("\\s+");

  /** The fixed options of C11; only {@code q} changes. */
  private static final Map<String, String> OPTIONS = options();

  private final SecretStore secrets;
  private final EsvEndpoints endpoints;
  private final TimeLimits limits;
  private final HttpClient client;

  /** A client that reads the key from {@code secrets} and calls the {@code endpoints} address. */
  @Inject
  public EsvClient(SecretStore secrets, EsvEndpoints endpoints, TimeLimits limits) {
    this.secrets = Objects.requireNonNull(secrets, "secret store");
    this.endpoints = Objects.requireNonNull(endpoints, "endpoints");
    this.limits = Objects.requireNonNull(limits, "limits");
    this.client =
        HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(limits.serviceCall())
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
    JsonNode reply = call("ESV_PASSAGE", savedKey(), reference);
    return toPassage(reference, reply);
  }

  @Override
  public void checkKey(String candidateEsvKey) throws PortFailure {
    if (candidateEsvKey == null || candidateEsvKey.isBlank()) {
      throw new PortFailure(Kind.KeyRejected, "ESV_KEY_EMPTY");
    }
    call("ESV_KEY_CHECK", candidateEsvKey, CHECK_QUERY);
  }

  private String savedKey() throws PortFailure {
    return secrets
        .load()
        .map(Secrets::keys)
        .map(SetupKeys::esvKey)
        .orElseThrow(() -> new PortFailure(Kind.KeyRejected, "ESV_KEY_MISSING"));
  }

  private JsonNode call(String code, String key, String query) throws PortFailure {
    long start = System.nanoTime();
    try {
      JsonNode reply = CallDeadline.run(limits.serviceCall(), code, () -> send(code, key, query));
      LOG.info("esv call={} ms={}", code, millisSince(start));
      return reply;
    } catch (PortFailure failure) {
      LOG.info(
          "esv call={} kind={} code={} ms={}",
          code,
          failure.kind(),
          failure.code(),
          millisSince(start));
      throw failure;
    }
  }

  private JsonNode send(String code, String key, String query) throws PortFailure {
    HttpRequest request =
        HttpRequest.newBuilder(address(query))
            .timeout(limits.serviceCall())
            .header("Authorization", "Token " + key)
            .header("Accept", "application/json")
            .GET()
            .build();
    CompletableFuture<HttpResponse<byte[]>> future =
        client.sendAsync(request, new LimitedBodyHandler(LimitedBodyHandler.REPLY_LIMIT_BYTES));
    HttpResponse<byte[]> response;
    try {
      response = future.get();
    } catch (InterruptedException e) {
      // The deadline cancelled the call: cancelling the future aborts the exchange.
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

  private static PortFailure networkFailure(String code, Throwable cause) {
    for (Throwable t = cause; t != null; t = t.getCause()) {
      if (t instanceof ReplyTooLargeException) {
        return new PortFailure(Kind.Malformed, code + "_TOO_LARGE", t);
      }
      if (t instanceof HttpTimeoutException) {
        return new PortFailure(Kind.TimedOut, code + "_TIMED_OUT", t);
      }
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
    String text =
        items(reply.path("passages")).stream()
            .map(n -> n.asText(""))
            .collect(Collectors.joining("\n"));
    List<Verse> verses = verses(text);
    if (verses.isEmpty()) {
      throw new PortFailure(Kind.NotFound, "ESV_PASSAGE_NO_TEXT");
    }
    String canonical =
        items(reply.path("passage_meta")).stream()
            .map(meta -> meta.path("canonical").asText("").trim())
            .filter(c -> !c.isEmpty())
            .collect(Collectors.joining("; "));
    if (canonical.isEmpty()) {
      canonical = reply.path("canonical").asText("").trim();
    }
    if (canonical.isEmpty()) {
      throw new PortFailure(Kind.Malformed, "ESV_PASSAGE_NO_REFERENCE");
    }
    return new Passage(reference, canonical, verses);
  }

  /** Splits the passage text at each {@code [n]} verse number; line breaks become spaces. */
  static List<Verse> verses(String text) {
    List<Verse> verses = new ArrayList<>();
    Matcher matcher = VERSE_NUMBER.matcher(text);
    int number = -1;
    int textStart = 0;
    while (matcher.find()) {
      addVerse(verses, number, text.substring(textStart, matcher.start()));
      number = Integer.parseInt(matcher.group(1));
      textStart = matcher.end();
    }
    addVerse(verses, number, text.substring(textStart));
    return verses;
  }

  private static void addVerse(List<Verse> verses, int number, String raw) {
    String verseText = WHITESPACE.matcher(raw).replaceAll(" ").trim();
    if (number >= 0 && !verseText.isEmpty()) {
      verses.add(new Verse(number, verseText));
    }
  }

  private static List<JsonNode> items(JsonNode array) {
    List<JsonNode> items = new ArrayList<>();
    array.forEach(items::add);
    return items;
  }

  private static long millisSince(long start) {
    return (System.nanoTime() - start) / 1_000_000;
  }
}
