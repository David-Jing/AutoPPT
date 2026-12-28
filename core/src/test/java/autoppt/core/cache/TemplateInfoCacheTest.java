package autoppt.core.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.model.TemplateInfo;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import java.util.List;
import org.junit.jupiter.api.Test;

/** {@code viewersMayCopy} through the cache (U6 plan Step 2). */
class TemplateInfoCacheTest {

  private final FakeGoogleSlides slides =
      new FakeGoogleSlides(new TemplateInfo("t1", List.of(), List.of(), List.of()));
  private final TemplateInfoCache templates = new TemplateInfoCache(slides, () -> 0L);

  @Test
  void viewersMayCopyAsksTheReaderOnEveryCall() throws PortFailure {
    assertThat(templates.viewersMayCopy("t1")).isTrue();
    slides.setViewersMayCopy(false);

    assertThat(templates.viewersMayCopy("t1")).isFalse();
    assertThat(slides.calls()).containsExactly("viewersMayCopy", "viewersMayCopy");
  }

  @Test
  void aReaderFailurePassesThroughUnchanged() {
    PortFailure failure = PortFailure.of(Kind.NotFound);
    slides.viewersMayCopyFailures().failNext(failure);

    assertThatThrownBy(() -> templates.viewersMayCopy("t1")).isSameAs(failure);
  }
}
