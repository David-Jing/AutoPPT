package autoppt.core.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.model.Passage;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.Verse;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.TemplateReaderPort;
import autoppt.core.testing.U2;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

@U2
class CachesTest {

  private static Passage passage(String reference, int verses) {
    List<Verse> list = new ArrayList<>();
    for (int i = 1; i <= verses; i++) {
      list.add(new Verse(1, i, "v"));
    }
    return new Passage(reference, reference, List.of(), list);
  }

  private long now;
  private final FakeGoogleSlides slides =
      new FakeGoogleSlides(new TemplateInfo("t1", List.of(), List.of(), List.of()));
  private final TemplateInfoCache templates = new TemplateInfoCache(slides, () -> now);

  @Test
  void passageIsFetchedOnceInASession() throws PortFailure {
    FakeBibleSource source = new FakeBibleSource().with(passage("John 3:16", 1));
    PassageCache cache = new PassageCache(source);

    cache.passage("John 3:16");
    cache.passage("John 3:16");

    assertThat(source.queries()).containsExactly("John 3:16");
  }

  @Test
  void oldestPassagesAreDroppedAboveFiveHundredVerses() throws PortFailure {
    FakeBibleSource source =
        new FakeBibleSource()
            .with(passage("A", 300))
            .with(passage("B", 150))
            .with(passage("C", 100));
    PassageCache cache = new PassageCache(source);

    cache.passage("A");
    cache.passage("B");
    cache.passage("C");
    cache.passage("A");

    assertThat(cache.verseCount()).isLessThanOrEqualTo(PassageCache.MAX_VERSES);
    assertThat(source.queries()).containsExactly("A", "B", "C", "A");
  }

  @Test
  void failuresAreNotCached() {
    FakeBibleSource source = new FakeBibleSource();
    PassageCache cache = new PassageCache(source);

    assertThatThrownBy(() -> cache.passage("X")).isInstanceOf(PortFailure.class);
    assertThatThrownBy(() -> cache.passage("X")).isInstanceOf(PortFailure.class);
    assertThat(source.queries()).hasSize(2);
  }

  @Test
  void templateIsReadOnceWithinTenMinutes() throws PortFailure {
    templates.read("t1");
    now += TimeUnit.MINUTES.toNanos(9);
    templates.read("t1");

    assertThat(slides.calls()).containsExactly("read");
  }

  @Test
  void templateIsReadAgainAfterTenMinutesOrAfterClear() throws PortFailure {
    templates.read("t1");
    now += TimeUnit.MINUTES.toNanos(10);
    templates.read("t1");
    templates.clear();
    templates.read("t1");

    assertThat(slides.calls()).containsExactly("read", "read", "read");
  }

  @Test
  void aReadThatSpansASignOutIsNotKept() throws PortFailure {
    List<String> reads = new ArrayList<>();
    TemplateInfoCache[] cache = new TemplateInfoCache[1];
    TemplateReaderPort signsOutDuringRead =
        new TemplateReaderPort() {
          @Override
          public void checkAccess(String templateId) {}

          @Override
          public TemplateInfo read(String templateId) {
            reads.add(templateId);
            if (reads.size() == 1) {
              cache[0].clear(); // the previous account signs out while this read is in flight
            }
            return new TemplateInfo(templateId, List.of(), List.of(), List.of());
          }

          @Override
          public boolean viewersMayCopy(String templateId) {
            return true;
          }
        };
    cache[0] = new TemplateInfoCache(signsOutDuringRead, () -> now);

    cache[0].read("t1");
    cache[0].read("t1");
    cache[0].read("t1");

    assertThat(reads).containsExactly("t1", "t1");
  }

  @Test
  void accessCheckIsNeverCached() throws PortFailure {
    templates.checkAccess("t1");
    slides.accessFailures().failNext(Kind.AccessDenied);

    assertThatThrownBy(() -> templates.checkAccess("t1")).isInstanceOf(PortFailure.class);
    assertThat(slides.calls()).containsExactly("checkAccess", "checkAccess");
  }
}
