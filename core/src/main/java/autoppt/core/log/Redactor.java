package autoppt.core.log;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes secrets from text before it reaches the log or the support details (functional-spec R3,
 * security-design S3). It holds a thread-safe set of registered secret values plus fixed patterns:
 * authorization header values, bearer tokens, and the {@code key}, {@code token}, {@code code} and
 * {@code client_secret} query, form and JSON values. Each match becomes {@code [removed]}.
 */
public final class Redactor {

  /** What replaces a secret. */
  public static final String REMOVED = "[removed]";

  /** Values shorter than this are not registered: they would remove ordinary words. */
  static final int SHORTEST_SECRET = 4;

  private static final String NAMES =
      "key|token|code|client_secret|access_token|refresh_token|id_token";
  private static final List<Pattern> PATTERNS =
      List.of(
          Pattern.compile(
              "(?i)(authorization\\s*[:=]\\s*)(?:(?:bearer|token|basic)\\s+)?[^\\s,;\"']+"),
          Pattern.compile("(?i)(\\bbearer\\s+)[A-Za-z0-9._~+/=-]+"),
          Pattern.compile("(?i)(\\b(?:" + NAMES + ")=)[^&\\s\"']+"),
          Pattern.compile("(?i)(\"(?:" + NAMES + ")\"\\s*:\\s*\")[^\"]*"));

  private final Set<String> secrets = ConcurrentHashMap.newKeySet();

  /** Adds a secret value; null, blank and very short values are ignored. */
  public void register(String secret) {
    if (secret != null && secret.strip().length() >= SHORTEST_SECRET) {
      secrets.add(secret.strip());
    }
  }

  /** The text with every registered secret and every pattern match replaced. */
  public String redact(String text) {
    if (text == null || text.isEmpty()) {
      return "";
    }
    String result = text;
    List<String> longestFirst =
        secrets.stream().sorted(Comparator.comparingInt(String::length).reversed()).toList();
    for (String secret : longestFirst) {
      result = result.replace(secret, REMOVED);
    }
    for (Pattern pattern : PATTERNS) {
      Matcher matcher = pattern.matcher(result);
      result = matcher.replaceAll(m -> Matcher.quoteReplacement(m.group(1) + REMOVED));
    }
    return result;
  }
}
