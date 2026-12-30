package autoppt.app.migration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A proposed hymn's title in title case (functional-spec M5; developer's answer Q4 B): the counter
 * removed, each word starting with a capital and the rest lower case, the small words lower case
 * unless first, and a word with no Latin letters kept as written. Added 2026-12-29,
 * u5-hymns-and-sharing code-generation, Step 20.
 */
final class TitleCase {

  private static final Set<String> SMALL_WORDS =
      Set.of(
          "a", "an", "and", "as", "at", "but", "by", "for", "from", "in", "into", "nor", "of", "on",
          "or", "the", "to", "with");

  private static final Pattern SPACES = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

  /** The punctuation around a word, so "the," and "(the" are the small word "the". */
  private static final Pattern AROUND = Pattern.compile("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$");

  private TitleCase() {}

  /** The title in title case, its words joined by single spaces. */
  static String of(String title) {
    List<String> words = new ArrayList<>();
    boolean first = true;
    for (String word : SPACES.split(HymnSlides.withoutCounter(title))) {
      if (!word.isEmpty()) {
        words.add(word(word, first));
        first &= word.codePoints().noneMatch(Character::isLetterOrDigit);
      }
    }
    return String.join(" ", words);
  }

  /**
   * The hymn's other titles, which a search also finds: the spellings seen that still differ from
   * the proposed title after title case.
   */
  static List<String> otherTitles(String title, List<String> spellings) {
    return spellings.stream()
        .map(TitleCase::of)
        .distinct()
        .filter(other -> !other.equals(title))
        .toList();
  }

  private static String word(String word, boolean first) {
    if (word.codePoints().noneMatch(TitleCase::isLatinLetter)) {
      return word;
    }
    String lower = word.toLowerCase(Locale.ROOT);
    if (!first && SMALL_WORDS.contains(AROUND.matcher(lower).replaceAll(""))) {
      return lower;
    }
    return capitalised(lower);
  }

  /**
   * The first Latin letter as a capital, unless a digit comes before it, so "(reprise)" gives
   * "(Reprise)" and "1st" stays "1st".
   */
  private static String capitalised(String word) {
    for (int at = 0; at < word.length(); at += Character.charCount(word.codePointAt(at))) {
      int character = word.codePointAt(at);
      if (Character.isDigit(character)) {
        return word;
      }
      if (isLatinLetter(character)) {
        return word.substring(0, at)
            + Character.toString(Character.toTitleCase(character))
            + word.substring(at + Character.charCount(character));
      }
    }
    return word;
  }

  private static boolean isLatinLetter(int character) {
    return Character.isLetter(character)
        && Character.UnicodeScript.of(character) == Character.UnicodeScript.LATIN;
  }
}
