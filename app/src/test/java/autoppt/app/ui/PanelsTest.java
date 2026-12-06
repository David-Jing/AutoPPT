package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.testing.U2;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/** The layout helpers, laid out without a frame so they run headless. */
@U2
class PanelsTest {

  private static void layOut(Container container) {
    container.doLayout();
    for (Component child : container.getComponents()) {
      if (child instanceof Container inner) {
        layOut(inner);
      }
    }
  }

  @Test
  void aButtonBesideAFieldInATallColumnKeepsItsPreferredHeight() throws Exception {
    JButton help = new JButton("?");
    JPanel[] holder = new JPanel[1];
    SwingUtilities.invokeAndWait(
        () -> {
          JPanel row = new JPanel(new BorderLayout(8, 0));
          row.add(new JTextField(20), BorderLayout.CENTER);
          row.add(Panels.natural(help), BorderLayout.EAST);
          JPanel column = new JPanel();
          column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
          column.add(row);
          column.add(new JButton("Make slides"));
          holder[0] = Panels.top(column);
          holder[0].setSize(600, 400);
          layOut(holder[0]);
        });

    assertThat(help.getHeight()).isEqualTo(help.getPreferredSize().height);
    assertThat(help.getWidth()).isEqualTo(help.getPreferredSize().width);
    assertThat(holder[0].getComponent(0).getHeight())
        .isEqualTo(holder[0].getComponent(0).getPreferredSize().height);
  }
}
