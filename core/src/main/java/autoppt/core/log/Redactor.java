package autoppt.core.log;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Removes secrets from text before it reaches the log or the support details (functional-spec R3,
 * security-design S3). It holds a thread-safe set of the secret values the app registers, each
 * replaced by {@code [removed]} wherever it appears. A string that only looks like a secret and was
 * never registered is not changed (Changed 2026-12-06, S9).
 */
public final class Redactor {

  /** What replaces a secret. */
  public static final String REMOVED = "[removed]";

  /** Values shorter than this are not registered: they would remove ordinary words. */
  static final int SHORTEST_SECRET = 4;

  private final Set<String> secrets = ConcurrentHashMap.newKeySet();

  /** Adds a secret value; null, blank and very short values are ignored. */
  public void register(String secret) {
    if (secret != null && secret.strip().length() >= SHORTEST_SECRET) {
      secrets.add(secret.strip());
    }
  }

  /** The text with every registered secret replaced. */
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
    return result;
  }
}
