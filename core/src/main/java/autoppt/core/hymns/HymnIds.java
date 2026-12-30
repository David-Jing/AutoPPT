package autoppt.core.hymns;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A hymn's id, which names its file {@code hymns/<id>.md} (functional-spec R7; security-design S3).
 * Added 2026-12-29, u5-hymns-and-sharing code-generation, Step 1.
 */
public final class HymnIds {

  private static final Pattern VALID = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");
  private static final Pattern MARKS = Pattern.compile("\\p{M}+");
  private static final Pattern OTHERS = Pattern.compile("[^a-z0-9]+");
  private static final Pattern END_HYPHENS = Pattern.compile("^-|-$");
  private static final String RANDOM_CHARACTERS = "abcdefghijklmnopqrstuvwxyz0123456789";
  private static final int RANDOM_LENGTH = 6;

  private HymnIds() {}

  /**
   * A new hymn's id: the title without accents, in lower case, with every run of characters other
   * than ASCII letters and digits turned into one hyphen and none left at either end. While an id
   * in {@code takenIds} matches it ignoring case, {@code -2}, {@code -3} and so on is added. A
   * title that leaves nothing gets {@code hymn-} and six random lower-case letters and digits.
   */
  public static String make(String title, Set<String> takenIds, RandomGenerator random) {
    Set<String> taken =
        takenIds.stream().map(id -> id.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
    String base = slug(title);
    if (base.isEmpty()) {
      return freeRandomId(taken::contains, random);
    }
    String id = base;
    for (int number = 2; taken.contains(id); number++) {
      id = base + "-" + number;
    }
    return id;
  }

  /** Whether the id is lower-case ASCII letters and digits joined by single hyphens. */
  public static boolean isValid(String id) {
    return VALID.matcher(id).matches();
  }

  private static String slug(String title) {
    String unaccented =
        MARKS.matcher(Normalizer.normalize(title, Normalizer.Form.NFD)).replaceAll("");
    String hyphened = OTHERS.matcher(unaccented.toLowerCase(Locale.ROOT)).replaceAll("-");
    return END_HYPHENS.matcher(hyphened).replaceAll("");
  }

  private static String freeRandomId(Predicate<String> taken, RandomGenerator random) {
    String id;
    do {
      StringBuilder made = new StringBuilder("hymn-");
      for (int i = 0; i < RANDOM_LENGTH; i++) {
        made.append(RANDOM_CHARACTERS.charAt(random.nextInt(RANDOM_CHARACTERS.length())));
      }
      id = made.toString();
    } while (taken.test(id));
    return id;
  }
}
