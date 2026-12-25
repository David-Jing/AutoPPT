package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.BorderLayout;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import org.junit.jupiter.api.Test;

/**
 * The status line and label with their icons, built without a frame so they run headless. Added
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2. Written after the code.
 */
class StatusLineTest {

  private static JLabel mark(StatusLine line) {
    return (JLabel) ((BorderLayout) line.getLayout()).getLayoutComponent(BorderLayout.WEST);
  }

  private static JTextArea text(StatusLine line) {
    return (JTextArea) ((BorderLayout) line.getLayout()).getLayoutComponent(BorderLayout.CENTER);
  }

  @Test
  void theSymbolBecomesAnIconTheTextKeepsItsNameAndTheReaderHearsTheMeaning() {
    StatusLine line = new StatusLine("editor.warning");

    line.show("\u26a0 Changes not saved");

    assertThat(line.isVisible()).isTrue();
    assertThat(text(line).getName()).isEqualTo("editor.warning");
    assertThat(text(line).getText()).isEqualTo("Changes not saved");
    assertThat(mark(line).isVisible()).isTrue();
    assertThat(mark(line).getIcon().getIconWidth()).isEqualTo(text(line).getFont().getSize());
    assertThat(line.getAccessibleContext().getAccessibleName())
        .isEqualTo("Warning Changes not saved");
  }

  @Test
  void aLineWithNoSymbolHasNoIconAndAnEmptyOneIsHidden() {
    StatusLine line = new StatusLine("startup.status");

    line.show("Getting ready");
    assertThat(mark(line).getIcon()).isNull();
    assertThat(mark(line).isVisible()).isFalse();
    assertThat(line.getAccessibleContext().getAccessibleName()).isEqualTo("Getting ready");

    line.show("");
    assertThat(line.isVisible()).isFalse();
    line.show("", StatusIcon.PROBLEM);
    assertThat(line.isVisible()).isFalse();
  }

  @Test
  void theIconAskedForTakesTheSymbolsPlace() {
    StatusLine line = new StatusLine("error.summary");

    line.show("\u26a0 Something went wrong.", StatusIcon.PROBLEM);

    assertThat(text(line).getText()).isEqualTo("Something went wrong.");
    // The word is the status.problem message (Changed 2026-12-25, u4-service-builder
    // code-generation, Step 20 feedback 3).
    assertThat(line.getAccessibleContext().getAccessibleName())
        .isEqualTo(new UiText().get("status.problem") + " Something went wrong.");
  }

  @Test
  void aLabelGetsTheIconTheTextAndTheDescriptionAndLosesThemAgain() {
    JLabel label = new JLabel();

    StatusLine.label(label, "\u2714 Done");
    assertThat(label.getText()).isEqualTo("Done");
    assertThat(label.getIcon()).isNotNull();
    assertThat(label.getAccessibleContext().getAccessibleDescription()).isEqualTo("Done");

    StatusLine.label(label, "\u27f3 In progress");
    assertThat(label.getText()).isEqualTo("\u27f3 In progress");
    assertThat(label.getIcon()).isNull();
    assertThat(label.getAccessibleContext().getAccessibleDescription()).isNull();
  }
}
