package autoppt.core.fakes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.model.Hymn;
import autoppt.core.model.Passage;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.RowId;
import autoppt.core.model.SlidesFile;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.Verse;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

@U2
class PortFakesTest {

  @Test
  void bibleSourceReturnsKnownPassageAndNotFoundOtherwise() throws PortFailure {
    Passage john = new Passage("John 8:12", "John 8:12", List.of(new Verse(12, "I am the light")));
    FakeBibleSource source = new FakeBibleSource().with(john);

    assertThat(source.passage("John 8:12")).isEqualTo(john);
    assertThatThrownBy(() -> source.passage("Hezekiah 1:1"))
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.NotFound));
    assertThat(source.queries()).containsExactly("John 8:12", "Hezekiah 1:1");
  }

  @Test
  void failureScriptFailsInOrderThenAnswers() throws PortFailure {
    FailureScript script =
        new FailureScript()
            .failNext(Kind.ServerBusy)
            .failNext(PortFailure.rateLimited(Duration.ofSeconds(2), "R"));

    assertThatThrownBy(script::throwIfScripted)
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.ServerBusy));
    assertThatThrownBy(script::throwIfScripted)
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.waitHint()).contains(Duration.ofSeconds(2)));
    script.throwIfScripted();
  }

  @Test
  void slidesFakeDerivesObjectIdsFromRowAndPosition() throws PortFailure {
    FakeGoogleSlides slides =
        new FakeGoogleSlides(new TemplateInfo("t", List.of(), List.of(), List.of()));
    SlidesFile copy = slides.copyTemplate("t");
    PlannedSlide slide = new PlannedSlide("tag", OptionalInt.empty(), Map.of(), List.of(), "");

    var refs = slides.writeRow(copy, new PlannedRow(new RowId("r1"), List.of(slide, slide)));

    assertThat(refs).extracting(r -> r.objectId()).containsExactly("r1_0", "r1_1");
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.IN_PROGRESS);
    slides.markFinished(copy);
    assertThat(slides.copyState()).isEqualTo(SlidesFile.State.FINISHED);
  }

  @Test
  void hymnStoreAppliesFirstSaveWins() throws PortFailure {
    FakeHymnStore store = new FakeHymnStore().withHymn("love", "sha0");
    Hymn love =
        new Hymn(
            "love",
            "Love",
            "en",
            List.of(),
            List.of(),
            List.of(),
            Optional.empty(),
            Optional.empty(),
            "sha0");

    String newSha = store.save(love, "sha0", "Grace");

    assertThat(newSha).isNotEqualTo("sha0");
    assertThatThrownBy(() -> store.save(love, "sha0", "Grace"))
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.Conflict));
    assertThatThrownBy(() -> store.create(love, "Grace"))
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.Conflict));
  }

  @Test
  void cleanerReturnsOnlyFinishedFilesAsLastWeeksAndInProgressAsLeftovers() throws PortFailure {
    URI link = URI.create("https://docs.google.com/presentation/d/x/edit");
    SlidesFile old = new SlidesFile("old", link, SlidesFile.State.FINISHED);
    SlidesFile half = new SlidesFile("half", link, SlidesFile.State.IN_PROGRESS);
    SlidesFile now = new SlidesFile("now", link, SlidesFile.State.IN_PROGRESS);
    FakeSlidesCleaner cleaner = new FakeSlidesCleaner().withFile(old).withFile(half).withFile(now);

    assertThat(cleaner.mostRecentEarlier(now)).contains(old);
    assertThat(cleaner.leftoversInProgress(now)).containsExactly(half);
    cleaner.moveToTrash("gone-already");
    assertThat(cleaner.trashed()).containsExactly("gone-already");
  }

  @Test
  void probeAndReleaseCheckerAnswerAsScripted() throws PortFailure {
    FakeConnectivityProbe probe = new FakeConnectivityProbe().thenAnswer(false).connected(true);
    ScriptedReleaseChecker releases =
        new ScriptedReleaseChecker().latest(autoppt.core.model.Version.parse("1.2.0"));

    assertThat(probe.isConnected()).isFalse();
    assertThat(probe.isConnected()).isTrue();
    assertThat(probe.calls()).isEqualTo(2);
    assertThat(releases.newerThan(autoppt.core.model.Version.parse("1.2.0"))).isEmpty();
    assertThat(releases.newerThan(autoppt.core.model.Version.parse("1.1.9"))).isPresent();
  }
}
