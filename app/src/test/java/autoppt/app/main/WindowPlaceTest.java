package autoppt.app.main;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.settings.UserSettings.WindowBounds;
import java.awt.Rectangle;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Where the main window opens (W1 step 4). No window or screen is used. Added 2026-12-25,
 * u4-service-builder code-generation, Step 18. Written after the code.
 */
class WindowPlaceTest {

  private static final Rectangle MAIN = new Rectangle(0, 25, 1440, 875);
  private static final Rectangle SECOND = new Rectangle(1440, 0, 1920, 1080);

  @Test
  void theFirstTimeItIs1100By700CentredOnTheMainScreen() {
    assertThat(WindowPlace.of(Optional.empty(), List.of(MAIN), MAIN))
        .isEqualTo(new Rectangle(170, 112, 1100, 700));
  }

  @Test
  void aSavedPlaceOnAnyScreenIsKept() {
    Optional<WindowBounds> saved = Optional.of(new WindowBounds(1600, 100, 1200, 800));

    assertThat(WindowPlace.of(saved, List.of(MAIN, SECOND), MAIN))
        .isEqualTo(new Rectangle(1600, 100, 1200, 800));
  }

  @Test
  void aSavedPlaceOffEveryScreenIsMovedOntoTheMainScreen() {
    Optional<WindowBounds> saved = Optional.of(new WindowBounds(1600, 100, 1000, 650));

    assertThat(WindowPlace.of(saved, List.of(MAIN), MAIN))
        .isEqualTo(new Rectangle(220, 137, 1000, 650));
  }

  @Test
  void aSavedSizeBelowTheMinimumIsRaisedTo900By600() {
    Optional<WindowBounds> saved = Optional.of(new WindowBounds(10, 40, 500, 300));

    assertThat(WindowPlace.of(saved, List.of(MAIN), MAIN))
        .isEqualTo(new Rectangle(10, 40, 900, 600));
    assertThat(WindowPlace.saved(new Rectangle(1, 2, 950, 640)))
        .isEqualTo(new WindowBounds(1, 2, 950, 640));
  }
}
