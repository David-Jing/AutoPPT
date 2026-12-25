package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The item boxes of a text-blocks row (frontend-components TextEditor). Added 2026-12-25,
 * u4-service-builder code-generation, Step 16. Written after the code.
 */
class ItemsTest {

  private static final List<String> ITEMS = List.of("Tea", "Prayer", "Choir");

  @Test
  void addItemPutsAnEmptyItemAfterTheLast() {
    assertThat(Items.add(ITEMS)).containsExactly("Tea", "Prayer", "Choir", "");
    assertThat(Items.add(List.of())).containsExactly("");
  }

  @Test
  void upAndDownSwapAnItemWithItsNeighbour() {
    assertThat(Items.moveUp(ITEMS, 2)).containsExactly("Tea", "Choir", "Prayer");
    assertThat(Items.moveDown(ITEMS, 0)).containsExactly("Prayer", "Tea", "Choir");
  }

  @Test
  void upOnTheFirstAndDownOnTheLastChangeNothing() {
    assertThat(Items.moveUp(ITEMS, 0)).isEqualTo(ITEMS);
    assertThat(Items.moveDown(ITEMS, 2)).isEqualTo(ITEMS);
  }

  @Test
  void removeAndSetChangeOnlyThatItem() {
    assertThat(Items.remove(ITEMS, 1)).containsExactly("Tea", "Choir");
    assertThat(Items.set(ITEMS, 1, "Prayer meeting"))
        .containsExactly("Tea", "Prayer meeting", "Choir");
    assertThat(ITEMS).containsExactly("Tea", "Prayer", "Choir");
  }
}
