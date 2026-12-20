package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The fixed text the layouts write on the slides (plan Step 14; S6, NFR18.1): what each one is, and
 * that none holds a word the operators should not see. {@code messages.properties} is covered by
 * the app's {@code WordingTest}.
 */
class SlideTextTest {

  /** The same rule as the app's WordingTest: whole words, any case. */
  private static final Pattern FORBIDDEN =
      Pattern.compile("(?i)\\b(github|repo|commit|api|token|deck)\\b");

  @Test
  void eachFixedSlideStringIsTheTextTheRulesGive() {
    assertThat(SlideText.REFERENCE_DASH).isEqualTo("\u2014");
    assertThat(SlideText.SOURCE_DASH).isEqualTo("\u2014 ");
    assertThat(SlideText.ELLIPSIS).isEqualTo("\u2026");
    assertThat(SlideText.hymnCounter(2, 5)).isEqualTo(" (2/5)");
    assertThat(SlideText.MEASURED_HYMN_COUNTER).isEqualTo(" (9/9)");
    assertThat(List.of(SlideText.ST, SlideText.ND, SlideText.RD, SlideText.TH))
        .containsExactly("st", "nd", "rd", "th");
  }

  @Test
  void noFixedSlideStringHoldsAWordTheOperatorsShouldNotSee() throws IllegalAccessException {
    List<String> texts = new ArrayList<>();
    for (Field field : SlideText.class.getDeclaredFields()) {
      if (Modifier.isPublic(field.getModifiers()) && field.getType() == String.class) {
        texts.add((String) field.get(null));
      }
    }
    texts.add(SlideText.hymnCounter(2, 5));
    texts.add(SimpleSlideLayout.CHINESE_REMINDER);

    assertThat(texts).hasSize(10);
    assertThat(texts).noneMatch(text -> FORBIDDEN.matcher(text).find());
    assertThat(FORBIDDEN.matcher("the deck").find()).isTrue();
  }
}
