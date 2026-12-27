package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.Themes;
import autoppt.app.ui.UiText;
import autoppt.core.settings.UserSettings.Theme;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.util.List;
import javax.swing.JButton;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The toolbar of a text box, with no window. Added 2026-12-26, u4-service-builder code-generation,
 * Step 20 feedback 28.
 */
class TextBoxTest {

  private LookAndFeel before;

  @BeforeEach
  void theLightTheme() {
    before = UIManager.getLookAndFeel();
    Themes.apply(Theme.LIGHT);
  }

  @AfterEach
  void restore() throws Exception {
    UIManager.put("Spinner.editorAlignment", null);
    UIManager.setLookAndFeel(before);
  }

  @Test
  void theBoldButtonReadsBoldAndTheItalicButtonItalicAlsoAfterAThemeSwitch() {
    TextBox box =
        new TextBox(
            "box", new UiText(), new TextWarning(new UiText()), null, true, List.of(), typed -> {});
    int size = new JButton("Plain").getFont().getSize();
    assertStyles(box, size);

    Themes.apply(Theme.DARK);
    SwingUtilities.updateComponentTreeUI(box.component());

    assertStyles(box, size);
  }

  private static void assertStyles(TextBox box, int size) {
    assertFont(box, "box.bold", Font.BOLD, size);
    assertFont(box, "box.italic", Font.ITALIC, size);
    assertFont(box, "box.bullet", Font.PLAIN, size);
    assertFont(box, "box.numbered", Font.PLAIN, size);
    assertFont(box, "box.link", Font.PLAIN, size);
  }

  private static void assertFont(TextBox box, String name, int style, int size) {
    Font font = button(box.component(), name).getFont();
    assertThat(font.getStyle()).as(name).isEqualTo(style);
    assertThat(font.getSize()).as(name).isEqualTo(size);
  }

  private static JButton button(Container container, String name) {
    for (Component child : container.getComponents()) {
      if (child instanceof JButton found && name.equals(found.getName())) {
        return found;
      }
      if (child instanceof Container inner) {
        JButton found = button(inner, name);
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }
}
