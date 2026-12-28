package autoppt.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The table-cell placeholders and the anchoring U6 adds to the reader's model (plan Step 2). */
class TemplateSlideTest {

  @Test
  void theOlderSlideConstructorHasNoCellPlaceholders() {
    TemplateSlide slide = new TemplateSlide("s1", List.of(), List.of(), Set.of("Century Gothic"));

    assertThat(slide.cellPlaceholders()).isEmpty();
    assertThat(slide.fontsInUse()).containsExactly("Century Gothic");
  }

  @Test
  void theOlderPlaceholderConstructorsHaveNoAnchor() {
    Optional<BoxSize> box = Optional.empty();
    Optional<String> font = Optional.empty();

    assertThat(new Placeholder("{Text}", box, font).anchor()).isEmpty();
    assertThat(new Placeholder("{Text}", box, font, true).anchor()).isEmpty();
    assertThat(new Placeholder("{Text}", box, font, true, 90).anchor()).isEmpty();
  }

  @Test
  void theCellPlaceholdersAreAnUnchangeableCopy() {
    Set<String> found = new HashSet<>(Set.of("{Date}"));

    TemplateSlide slide = new TemplateSlide("s1", List.of(), List.of(), Set.of(), found);
    found.add("{Leader}");

    assertThat(slide.cellPlaceholders()).containsExactly("{Date}");
    assertThatThrownBy(() -> slide.cellPlaceholders().add("{Leader}"))
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
