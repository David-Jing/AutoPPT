package autoppt.app.main;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.dates.ServiceDate;
import autoppt.core.model.RowId;
import autoppt.core.service.RowSnapshot;
import autoppt.core.service.ServiceSnapshot;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The undo and redo steps of the service. Added 2026-12-25, u4-service-builder code-generation,
 * Step 20 feedback. Written before the code.
 */
class UndoHistoryTest {

  private static final Optional<String> NO_KEY = Optional.empty();
  private static final Optional<String> TITLE = Optional.of("r1/title");

  private final UndoHistory history = new UndoHistory();

  private static ServiceSnapshot service(String title) {
    LocalDate date = LocalDate.of(2026, 9, 27);
    return new ServiceSnapshot(
        new ServiceDate(date, date.plusWeeks(1), "September 27th, 2026"),
        List.of(RowSnapshot.empty(new RowId("r1"), "bible-passage", title)),
        Map.of());
  }

  /**
   * What can be undone or redone is seen by asking (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes: canUndo and canRedo are removed).
   */
  @Test
  void undoGoesBackStepByStepAndRedoReturnsToTheSameService() {
    assertThat(history.undo(service("none"))).isEmpty();
    assertThat(history.redo(service("none"))).isEmpty();
    history.record(service("one"), NO_KEY);
    history.record(service("two"), NO_KEY);

    assertThat(history.undo(service("three"))).contains(service("two"));
    assertThat(history.undo(service("two"))).contains(service("one"));
    assertThat(history.undo(service("one"))).isEmpty();
    assertThat(history.redo(service("one"))).contains(service("two"));
    assertThat(history.redo(service("two"))).contains(service("three"));
    assertThat(history.redo(service("three"))).isEmpty();
    assertThat(history.undo(service("three"))).contains(service("two"));
  }

  @Test
  void onlyTheLast50StepsAreKept() {
    for (int i = 0; i <= 50; i++) {
      history.record(service("s" + i), NO_KEY);
    }

    ServiceSnapshot current = service("s51");
    for (int i = 50; i >= 1; i--) {
      Optional<ServiceSnapshot> back = history.undo(current);
      assertThat(back).contains(service("s" + i));
      current = back.orElseThrow();
    }
    assertThat(history.undo(current)).isEmpty();
  }

  @Test
  void aNewChangeClearsRedo() {
    history.record(service("one"), NO_KEY);
    assertThat(history.undo(service("two"))).contains(service("one"));

    history.record(service("one"), NO_KEY);

    assertThat(history.redo(service("other"))).isEmpty();
  }

  @Test
  void aRunOfChangesWithOneEditKeyIsOneStepThatKeepsTheFirstService() {
    history.record(service(""), TITLE);
    history.record(service("a"), TITLE);
    history.record(service("ab"), TITLE);

    assertThat(history.undo(service("abc"))).contains(service(""));
    assertThat(history.undo(service(""))).isEmpty();
  }

  /**
   * As the view model does when the selected row changes or another field gets the focus. Added
   * 2026-12-25, u4-service-builder code-generation, Step 20 review fixes; written before the code.
   */
  @Test
  void anEndedRunStartsANewStepForTheSameKey() {
    history.record(service(""), TITLE);
    history.endRun();
    history.record(service("a"), TITLE);

    assertThat(history.undo(service("ab"))).contains(service("a"));
    assertThat(history.undo(service("a"))).contains(service(""));
  }

  @Test
  void anotherKeyNoKeyOrAnUndoInBetweenStartsANewStep() {
    history.record(service("one"), TITLE);
    history.record(service("two"), Optional.of("r2/title"));
    history.record(service("three"), NO_KEY);
    history.record(service("four"), NO_KEY);
    history.record(service("five"), TITLE);

    assertThat(history.undo(service("six"))).contains(service("five"));
    // Typing again in the same field after an undo is a step of its own.
    history.record(service("five"), TITLE);
    assertThat(history.undo(service("seven"))).contains(service("five"));
    assertThat(history.undo(service("five"))).contains(service("four"));
    assertThat(history.undo(service("four"))).contains(service("three"));
    assertThat(history.undo(service("three"))).contains(service("two"));
    assertThat(history.undo(service("two"))).contains(service("one"));
    assertThat(history.undo(service("one"))).isEmpty();
  }

  @Test
  void theSameServiceIsNotKeptTwiceAndAStepThatWouldChangeNothingIsPassedOver() {
    history.record(service("one"), NO_KEY);
    history.record(service("two"), TITLE);
    // Typed and deleted again: the service is as it was before the run.
    history.record(service("two"), NO_KEY);

    assertThat(history.undo(service("two"))).contains(service("one"));
    assertThat(history.undo(service("one"))).isEmpty();
  }

  @Test
  void clearForgetsBothWays() {
    history.record(service("one"), NO_KEY);
    history.record(service("two"), NO_KEY);
    history.undo(service("three"));

    history.clear();

    assertThat(history.undo(service("two"))).isEmpty();
    assertThat(history.redo(service("two"))).isEmpty();
  }
}
