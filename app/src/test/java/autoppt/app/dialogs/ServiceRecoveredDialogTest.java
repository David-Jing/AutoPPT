package autoppt.app.dialogs;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UiText;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JRootPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import org.junit.jupiter.api.Test;

/**
 * The parts of the recovered-service dialog, built on a root pane with no window. Added 2026-12-26,
 * u4-service-builder code-generation, review-02 answers; written before the code.
 */
class ServiceRecoveredDialogTest {

  private static final String LINE =
      "Your saved service couldn't be opened, so a new one was started.";

  /** Every part inside the container, at any depth. */
  private static List<Component> parts(Container container) {
    List<Component> found = new ArrayList<>();
    for (Component part : container.getComponents()) {
      found.add(part);
      if (part instanceof Container inner) {
        found.addAll(parts(inner));
      }
    }
    return found;
  }

  @Test
  void itHoldsTheLineAndOneOkButtonThatIsTheDefault() {
    JRootPane root = new JRootPane();

    JButton ok = ServiceRecoveredDialog.build(root, LINE, new UiText(), () -> {});

    List<Component> parts = parts(root.getContentPane());
    assertThat(parts)
        .filteredOn(part -> part instanceof JTextArea)
        .singleElement()
        .satisfies(
            part -> {
              assertThat(part.getName()).isEqualTo("serviceRecovered.line");
              assertThat(((JTextArea) part).getText()).isEqualTo(LINE);
            });
    assertThat(parts).filteredOn(part -> part instanceof JButton).containsExactly(ok);
    assertThat(ok.getName()).isEqualTo("serviceRecovered.ok");
    assertThat(ok.getText()).isEqualTo("OK");
    assertThat(root.getDefaultButton()).isSameAs(ok);
  }

  @Test
  void okAndEscapeCloseIt() {
    AtomicInteger closed = new AtomicInteger();
    JRootPane root = new JRootPane();
    JButton ok =
        ServiceRecoveredDialog.build(root, LINE, new UiText(), () -> closed.incrementAndGet());

    ok.doClick();
    assertThat(closed).hasValue(1);

    Object escape =
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke("ESCAPE"));
    assertThat(escape).isNotNull();
    root.getActionMap().get(escape).actionPerformed(new ActionEvent(root, 0, ""));
    assertThat(closed).hasValue(2);
  }
}
