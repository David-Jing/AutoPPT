package autoppt.app.cover;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.Themes;
import autoppt.app.ui.UiText;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.settings.UserSettings.Theme;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The connection cover's choices and content, with no window. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 review fixes; written before the code.
 */
class ConnectionCoverTest {

  private final LookAndFeel before = UIManager.getLookAndFeel();

  @AfterEach
  void restore() throws Exception {
    UIManager.put("Spinner.editorAlignment", null);
    UIManager.setLookAndFeel(before);
  }

  private static String topmost(Map<String, List<String>> owned, Set<String> showing) {
    return ConnectionCover.topmost(
        "main", window -> owned.getOrDefault(window, List.of()), showing::contains);
  }

  @Test
  void itBelongsToTheModalDialogOnTopOfTheWindowSoItCanBeUsedWhileThatIsOpen() {
    Map<String, List<String>> owned =
        Map.of("main", List.of("closed", "settings", "popup"), "settings", List.of("chooser"));

    assertThat(topmost(owned, Set.of())).isEqualTo("main");
    assertThat(topmost(owned, Set.of("settings"))).isEqualTo("settings");
    assertThat(topmost(owned, Set.of("settings", "chooser"))).isEqualTo("chooser");
    // Of two showing side by side, the one made last.
    assertThat(topmost(Map.of("main", List.of("one", "two")), Set.of("one", "two")))
        .isEqualTo("two");
    assertThat(ConnectionCover.MODALITY).isEqualTo(Dialog.ModalityType.APPLICATION_MODAL);
  }

  @Test
  void itsButtonsTakeTheThemeInUseWhenItShows() {
    Themes.apply(Theme.LIGHT);
    ConnectionMonitor monitor =
        new ConnectionMonitor(
            new FakeConnectivityProbe(),
            new CallingThreadBackgroundWork(),
            duration -> {},
            System::nanoTime);
    ConnectionCover cover =
        new ConnectionCover(new CoverViewModel(monitor, new UiText()), new UiText());

    Themes.apply(Theme.DARK);
    JPanel content = cover.content();

    List<JButton> buttons = new ArrayList<>();
    collect(content, buttons);
    assertThat(buttons)
        .extracting(Component::getName)
        .containsExactly("cover.tryAgain", "cover.quit");
    for (JButton button : buttons) {
      assertThat(button.getBackground().getRGB())
          .as(button.getName())
          .isEqualTo(UIManager.getColor("Button.background").getRGB());
    }
  }

  private static void collect(Container container, List<JButton> buttons) {
    for (Component child : container.getComponents()) {
      if (child instanceof JButton button) {
        buttons.add(button);
      } else if (child instanceof Container inner) {
        collect(inner, buttons);
      }
    }
  }
}
