package autoppt.core.fakes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.model.Hymn;
import autoppt.core.model.Passage;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.RowId;
import autoppt.core.model.SlidesFile;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.Verse;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.SignInResult;
import autoppt.core.testing.U2;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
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
  void cancelWhileNoSignInWaitsDoesNothingAndMissingAccessSavesNothing() throws PortFailure {
    FakeGoogleAuth auth = new FakeGoogleAuth();

    // Contract C1: with no sign-in waiting, cancelSignIn() does nothing (R5a-02).
    auth.cancelSignIn();
    assertThat(auth.cancelCalls()).isEqualTo(1);
    assertThat(auth.signIn()).isEqualTo(SignInResult.SIGNED_IN);
    auth.signOut();

    auth.nextResult(SignInResult.MISSING_ACCESS);
    assertThat(auth.signIn()).isEqualTo(SignInResult.MISSING_ACCESS);
    assertThat(auth.signedIn()).isFalse();
    assertThatThrownBy(auth::accessToken)
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.SignInExpired));

    auth.nextResult(SignInResult.SIGNED_IN);
    assertThat(auth.signIn()).isEqualTo(SignInResult.SIGNED_IN);
    assertThat(auth.signedIn()).isTrue();
  }

  @Test
  void cancelEndsOnlyASignInThatIsWaiting() throws Exception {
    FakeGoogleAuth auth = new FakeGoogleAuth().waitUntilCancelled();
    CompletableFuture<SignInResult> result = new CompletableFuture<>();
    Thread waiting =
        Thread.ofVirtual()
            .start(
                () -> {
                  try {
                    result.complete(auth.signIn());
                  } catch (Throwable t) {
                    result.completeExceptionally(t);
                  }
                });

    assertThat(auth.awaitWaiting(Duration.ofSeconds(5))).isTrue();
    assertThat(result).isNotDone();
    auth.cancelSignIn();

    assertThat(result.get(5, TimeUnit.SECONDS)).isEqualTo(SignInResult.CANCELLED);
    waiting.join(Duration.ofSeconds(5));
    assertThat(auth.signedIn()).isFalse();

    // After the wait ended, a later cancel again does nothing to the next sign-in.
    auth.cancelSignIn();
    auth.stopWaiting();
    assertThat(auth.signIn()).isEqualTo(SignInResult.SIGNED_IN);
    assertThat(auth.cancelCalls()).isEqualTo(2);
  }

  @Test
  void clearNotesIsRecordedAfterTheCopyAndFailsAsScripted() throws PortFailure {
    FakeGoogleSlides slides =
        new FakeGoogleSlides(new TemplateInfo("t", List.of(), List.of(), List.of()));
    SlidesFile copy = slides.copyTemplate("t");
    slides.notesFailures().failNext(Kind.ServerBusy);

    assertThatThrownBy(() -> slides.clearNotes(copy))
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.ServerBusy));
    assertThat(slides.notesCleared()).isNull();

    slides.clearNotes(copy);
    assertThat(slides.notesCleared()).isEqualTo("copy1");
    assertThat(slides.calls()).containsExactly("copyTemplate", "clearNotes", "clearNotes");
  }

  @Test
  void refreshResultSaysWhenAFullDownloadIsNeeded() throws PortFailure {
    RefreshResult carried = new RefreshResult(List.of("hymns/a.md"), List.of(), List.of());
    FakeLibrarySync library =
        new FakeLibrarySync().refreshResult(RefreshResult.needsFullDownload());

    assertThat(carried.fullDownloadNeeded()).isFalse();
    assertThat(library.refresh().fullDownloadNeeded()).isTrue();
    assertThat(library.refresh().changedPaths()).isEmpty();
  }

  @Test
  void hymnKeepsUnknownFrontMatterInOrderAndItCannotBeChanged() {
    Map<String, Object> extra = new LinkedHashMap<>();
    extra.put("key", "G");
    extra.put("tempo", null);
    extra.put("credits", List.of("Words: anon"));
    Hymn hymn =
        new Hymn(
            "love",
            "Love",
            "en",
            List.of(),
            List.of(),
            List.of(),
            Optional.empty(),
            Optional.empty(),
            "sha0",
            extra);
    extra.put("added-later", "x");

    assertThat(hymn.extraFrontMatter()).containsOnlyKeys("key", "tempo", "credits");
    assertThat(hymn.extraFrontMatter().keySet()).containsExactly("key", "tempo", "credits");
    assertThatThrownBy(() -> hymn.extraFrontMatter().put("y", "z"))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThat(
            new Hymn(
                    "a",
                    "A",
                    "en",
                    List.of(),
                    List.of(),
                    List.of(),
                    Optional.empty(),
                    Optional.empty(),
                    "s")
                .extraFrontMatter())
        .isEmpty();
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
