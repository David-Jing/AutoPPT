package autoppt.core.fakes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.Written;
import autoppt.core.ports.PortFailure;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The hymn store fake the hymn actions are tested against (U5 plan Step 6). */
class FakeHymnStoreTest {

  private static final Hymn AMAZING =
      new Hymn(
          "amazing",
          "Amazing Grace",
          "en",
          List.of(),
          List.of(new HymnBlock(List.of("Amazing grace"))),
          Optional.empty(),
          Optional.empty(),
          "v1");

  private final FakeHymnStore store = new FakeHymnStore().withHymn("amazing", "v1");

  @Test
  void aSaveReturnsWhatWasWrittenWithTheNewSha() throws PortFailure {
    Written written = store.save(AMAZING, "v1", "Peter");

    assertThat(written.path()).isEqualTo("hymns/amazing.md");
    assertThat(new String(written.content(), StandardCharsets.UTF_8))
        .isEqualTo("amazing\n\nAmazing grace");
    assertThat(written.sha()).isNotEqualTo("v1").isEqualTo(store.shaOf("amazing"));
    assertThat(store.calls())
        .containsExactly(new FakeHymnStore.Call("save", "amazing", Optional.of("v1"), "Peter"));
  }

  @Test
  void aStaleSaveOrDeleteIsAConflictAndChangesNothing() {
    assertThatThrownBy(() -> store.save(AMAZING, "v0", "Peter"))
        .isInstanceOfSatisfying(
            PortFailure.class,
            failure -> assertThat(failure.kind()).isEqualTo(PortFailure.Kind.Conflict));
    assertThatThrownBy(() -> store.delete("amazing", "v0", "Peter"))
        .isInstanceOfSatisfying(
            PortFailure.class,
            failure -> assertThat(failure.kind()).isEqualTo(PortFailure.Kind.Conflict));

    assertThat(store.shaOf("amazing")).isEqualTo("v1");
    assertThat(store.calls()).hasSize(2);
  }

  @Test
  void aCreateOfATakenIdIsAConflictAndOfAFreeIdSucceeds() throws PortFailure {
    assertThatThrownBy(() -> store.create(AMAZING, "Peter"))
        .isInstanceOfSatisfying(
            PortFailure.class,
            failure -> assertThat(failure.kind()).isEqualTo(PortFailure.Kind.Conflict));

    store.delete("amazing", "v1", "Peter");
    Written written = store.create(AMAZING, "Peter");

    assertThat(written.sha()).isEqualTo(store.shaOf("amazing"));
    assertThat(store.calls())
        .last()
        .isEqualTo(new FakeHymnStore.Call("create", "amazing", Optional.empty(), "Peter"));
  }

  @Test
  void theWrittenBytesAreACopyAndAreComparedByContent() {
    byte[] bytes = "Amazing grace".getBytes(StandardCharsets.UTF_8);
    Written written = new Written("hymns/amazing.md", bytes, "v2");
    Written same = new Written("hymns/amazing.md", bytes.clone(), "v2");

    bytes[0] = 'x';
    written.content()[1] = 'x';

    assertThat(written.content()).asString(StandardCharsets.UTF_8).isEqualTo("Amazing grace");
    assertThat(written).isEqualTo(same).hasSameHashCodeAs(same);
    assertThat(written).isNotEqualTo(new Written("hymns/amazing.md", bytes, "v2"));
    assertThat(written.toString())
        .isEqualTo("Written[path=hymns/amazing.md, content=13 bytes, sha=v2]");
  }
}
