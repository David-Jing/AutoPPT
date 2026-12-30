package autoppt.core.hymns;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.fakes.FakeHymnStore;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.RowId;
import autoppt.core.ports.PortFailure;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Save for everyone, Add and Delete for everyone (U5 plan Steps 7 and 8). */
class ShareHymnTest {

  private static final RowId ROW = new RowId("row-1");

  private final FakeHymnStore store = new FakeHymnStore();
  private final FakeLibrarySync library = new FakeLibrarySync();
  private final AtomicLong reads = new AtomicLong();
  private final List<String> lines = new ArrayList<>();
  private final ShareHymn shareHymn =
      new ShareHymn(
          store,
          library,
          () -> reads.getAndIncrement() * 6_400_000_000L,
          new Random(1),
          (level, line) -> lines.add(level + " " + line));

  // ---------------------------------------------------------------- save

  @Test
  void aSaveSendsTheRequestsVersionAndRecordsWhatWasWritten() {
    store.withHymn("amazing", "v1");
    // This computer's copy holds another version: a save must not take the SHA from it.
    library.withHymn(hymn("amazing", "Amazing Grace", "v9", "Their line"));
    Hymn edited = hymn("amazing", "Amazing Grace", "v1", "My line");

    ShareOutcome outcome = shareHymn.run(save(edited, "v1"));

    assertThat(store.calls())
        .containsExactly(new FakeHymnStore.Call("save", "amazing", Optional.of("v1"), "Peter"));
    assertThat(store.sent()).containsExactly(edited);
    assertThat(outcome).isEqualTo(new ShareOutcome.Saved(store.shaOf("amazing")));
    assertThat(library.written())
        .singleElement()
        .satisfies(
            written -> {
              assertThat(written.path()).isEqualTo("hymns/amazing.md");
              assertThat(written.sha()).isEqualTo(store.shaOf("amazing"));
            });
  }

  @Test
  void aSaveFromAnOlderVersionIsRefusedThoughTheCopyHoldsTheCurrentOne() {
    store.withHymn("amazing", "v2");
    library.withHymn(hymn("amazing", "Amazing Grace", "v2", "Their line"));

    ShareOutcome outcome =
        shareHymn.run(save(hymn("amazing", "Amazing Grace", "v1", "My line"), "v1"));

    assertThat(outcome).isEqualTo(new ShareOutcome.Refused());
    assertThat(store.calls()).hasSize(1);
    assertThat(library.written()).isEmpty();
    assertThat(store.shaOf("amazing")).isEqualTo("v2");
  }

  @Test
  void aSaveBuiltOnTheVersionJustSavedWorks() {
    store.withHymn("amazing", "v1");
    ShareOutcome first = shareHymn.run(save(hymn("amazing", "Amazing Grace", "v1", "First"), "v1"));
    String saved = ((ShareOutcome.Saved) first).sha();

    ShareOutcome second =
        shareHymn.run(save(hymn("amazing", "Amazing Grace", saved, "Second"), saved));

    assertThat(second).isEqualTo(new ShareOutcome.Saved(store.shaOf("amazing")));
    assertThat(store.shaOf("amazing")).isNotEqualTo(saved);
  }

  // ---------------------------------------------------------------- add

  @Test
  void anAddMakesTheIdFromTheCopyAndSendsTheNewHymnWithIt() {
    library.withHymn(hymn("love-incarnate", "Love Incarnate", "v1", "Old words"));
    Hymn typed = hymn("", "Love Incarnate", "", "Love came down");

    ShareOutcome outcome = shareHymn.run(add(typed));

    assertThat(outcome)
        .isEqualTo(new ShareOutcome.Added("love-incarnate-2", store.shaOf("love-incarnate-2")));
    assertThat(store.calls())
        .containsExactly(
            new FakeHymnStore.Call("create", "love-incarnate-2", Optional.empty(), "Peter"));
    assertThat(store.sent())
        .containsExactly(hymn("love-incarnate-2", "Love Incarnate", "", "Love came down"));
    assertThat(library.written())
        .singleElement()
        .satisfies(written -> assertThat(written.path()).isEqualTo("hymns/love-incarnate-2.md"));
  }

  @Test
  void afterARefusedAddAndARefreshTheNextAddGetsTheNextId() {
    // Someone else added the hymn, and this computer's copy does not hold it yet.
    store.withHymn("love-incarnate", "v1");
    Hymn typed = hymn("", "Love Incarnate", "", "Love came down");

    assertThat(shareHymn.run(add(typed))).isEqualTo(new ShareOutcome.Refused());
    assertThat(library.written()).isEmpty();

    library.withHymn(hymn("love-incarnate", "Love Incarnate", "v1", "Their words"));

    assertThat(shareHymn.run(add(typed)))
        .isEqualTo(new ShareOutcome.Added("love-incarnate-2", store.shaOf("love-incarnate-2")));
  }

  @Test
  void anAddOfATitleWithNoLatinLettersGetsARandomId() {
    ShareOutcome outcome = shareHymn.run(add(hymn("", "奇異恩典", "", "奇異恩典 何等甘甜")));

    assertThat(outcome)
        .isInstanceOfSatisfying(
            ShareOutcome.Added.class,
            added -> assertThat(added.hymnId()).matches("hymn-[a-z0-9]{6}"));
  }

  // ---------------------------------------------------------------- failures

  @ParameterizedTest
  @EnumSource(value = PortFailure.Kind.class, mode = EnumSource.Mode.EXCLUDE, names = "Conflict")
  void anyOtherFailureIsFailedWithItsKindAndNothingIsRetried(PortFailure.Kind kind) {
    store.withHymn("amazing", "v1");
    store.failures().failAlways(kind);

    ShareOutcome saved =
        shareHymn.run(save(hymn("amazing", "Amazing Grace", "v1", "My line"), "v1"));
    ShareOutcome added = shareHymn.run(add(hymn("", "Love Incarnate", "", "Love came down")));

    assertThat(saved).isEqualTo(new ShareOutcome.Failed(kind));
    assertThat(added).isEqualTo(new ShareOutcome.Failed(kind));
    assertThat(store.calls())
        .extracting(FakeHymnStore.Call::kind)
        .containsExactly("save", "create");
    assertThat(library.written()).isEmpty();
  }

  // ---------------------------------------------------------------- messages and the log

  @Test
  void theMessageNamesTheHymnAndTheUser() {
    assertThat(ShareHymn.message(ShareKind.SAVE, "Amazing Grace", "Peter"))
        .isEqualTo("Update hymn: Amazing Grace (by Peter)");
    assertThat(ShareHymn.message(ShareKind.ADD, "Love Incarnate", "Peter"))
        .isEqualTo("Add hymn: Love Incarnate (by Peter)");
    assertThat(ShareHymn.message(ShareKind.DELETE, "Amazing Grace", "Peter"))
        .isEqualTo("Delete hymn: Amazing Grace (by Peter)");
  }

  @Test
  void eachSaveOrAddWritesOneLineWithItsResultAndSeconds() {
    store.withHymn("amazing", "v1");
    Hymn edited = hymn("amazing", "Amazing Grace", "v1", "My line");

    shareHymn.run(save(edited, "v1"));
    shareHymn.run(save(edited, "v1"));
    store.failures().failNext(PortFailure.Kind.ServerBusy);
    shareHymn.run(add(hymn("", "Love Incarnate", "", "Love came down")));
    shareHymn.run(add(hymn("", "Love Incarnate", "", "Love came down")));

    assertThat(lines)
        .containsExactly(
            "INFO action=save hymn=amazing result=saved seconds=6",
            "INFO action=save hymn=amazing result=refused seconds=6",
            "INFO action=add hymn=love-incarnate result=ServerBusy seconds=6",
            "INFO action=add hymn=love-incarnate result=saved seconds=6");
  }

  @Test
  void theLogHoldsNoLyricsTitleOrName() {
    store.withHymn("amazing", "v1");

    shareHymn.run(
        new HymnShareRequest(
            ROW,
            ShareKind.SAVE,
            hymn("amazing", "Amazing Grace", "v1", "secret saved words"),
            Optional.of("v1"),
            "Peter Smith"));
    shareHymn.run(
        new HymnShareRequest(
            ROW,
            ShareKind.ADD,
            hymn("", "Love Incarnate", "", "secret added words"),
            Optional.empty(),
            "Peter Smith"));

    assertThat(lines)
        .hasSize(2)
        .noneMatch(line -> line.contains("secret"))
        .noneMatch(line -> line.contains("Amazing Grace"))
        .noneMatch(line -> line.contains("Love Incarnate"))
        .noneMatch(line -> line.contains("Peter"));
  }

  // ---------------------------------------------------------------- delete

  @Test
  void aDeleteSendsTheRequestsVersionAndDropsTheHymnFromTheCopy() {
    store.withHymn("amazing", "v1");
    Hymn inCopy = hymn("amazing", "Amazing Grace", "v9", "Their line");
    library.withHymn(inCopy);

    ShareOutcome outcome = shareHymn.run(delete(inCopy, "v1"));

    assertThat(outcome).isEqualTo(new ShareOutcome.Deleted());
    assertThat(store.calls())
        .containsExactly(new FakeHymnStore.Call("delete", "amazing", Optional.of("v1"), "Peter"));
    assertThat(library.calls()).containsExactly("recordDeleted hymns/amazing.md");
    assertThat(library.cachedHymns()).isEmpty();
  }

  @Test
  void aDeleteFromAnOlderVersionIsRefusedAndRecordsNothing() {
    store.withHymn("amazing", "v2");
    Hymn inCopy = hymn("amazing", "Amazing Grace", "v2", "Their line");
    library.withHymn(inCopy);

    ShareOutcome outcome = shareHymn.run(delete(inCopy, "v1"));

    assertThat(outcome).isEqualTo(new ShareOutcome.Refused());
    assertThat(store.calls()).hasSize(1);
    assertThat(library.calls()).isEmpty();
    assertThat(library.cachedHymns()).containsExactly(inCopy);
  }

  @ParameterizedTest
  @EnumSource(value = PortFailure.Kind.class, mode = EnumSource.Mode.EXCLUDE, names = "Conflict")
  void anyOtherDeleteFailureIsFailedWithItsKindAndRecordsNothing(PortFailure.Kind kind) {
    store.withHymn("amazing", "v1");
    store.failures().failAlways(kind);

    ShareOutcome outcome =
        shareHymn.run(delete(hymn("amazing", "Amazing Grace", "v1", "Their line"), "v1"));

    assertThat(outcome).isEqualTo(new ShareOutcome.Failed(kind));
    assertThat(store.calls()).hasSize(1);
    assertThat(library.calls()).isEmpty();
  }

  @Test
  void eachDeleteWritesOneLineWithItsResultAndSeconds() {
    store.withHymn("amazing", "v1");
    Hymn shown = hymn("amazing", "Amazing Grace", "v1", "Their line");

    store.failures().failNext(PortFailure.Kind.ServerBusy);
    shareHymn.run(delete(shown, "v1"));
    shareHymn.run(delete(shown, "v1"));
    shareHymn.run(delete(shown, "v1"));

    assertThat(lines)
        .containsExactly(
            "INFO action=delete hymn=amazing result=ServerBusy seconds=6",
            "INFO action=delete hymn=amazing result=deleted seconds=6",
            "INFO action=delete hymn=amazing result=refused seconds=6");
  }

  @Test
  void theDeleteLineHoldsNoLyricsTitleOrName() {
    store.withHymn("amazing", "v1");

    shareHymn.run(
        new HymnShareRequest(
            ROW,
            ShareKind.DELETE,
            hymn("amazing", "Amazing Grace", "v1", "secret words"),
            Optional.of("v1"),
            "Peter Smith"));

    assertThat(lines)
        .hasSize(1)
        .noneMatch(line -> line.contains("secret"))
        .noneMatch(line -> line.contains("Amazing Grace"))
        .noneMatch(line -> line.contains("Peter"));
  }

  // ---------------------------------------------------------------- helpers

  private static Hymn hymn(String id, String title, String sha, String line) {
    return new Hymn(
        id,
        title,
        "en",
        List.of(),
        List.of(new HymnBlock(List.of(line))),
        Optional.empty(),
        Optional.empty(),
        sha);
  }

  private static HymnShareRequest save(Hymn edited, String versionSha) {
    return new HymnShareRequest(ROW, ShareKind.SAVE, edited, Optional.of(versionSha), "Peter");
  }

  private static HymnShareRequest add(Hymn typed) {
    return new HymnShareRequest(ROW, ShareKind.ADD, typed, Optional.empty(), "Peter");
  }

  private static HymnShareRequest delete(Hymn shown, String versionSha) {
    return new HymnShareRequest(ROW, ShareKind.DELETE, shown, Optional.of(versionSha), "Peter");
  }
}
