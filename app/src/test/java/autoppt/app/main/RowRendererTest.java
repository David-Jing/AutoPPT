package autoppt.app.main;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.StatusIcon;
import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.SwingConstants;
import org.junit.jupiter.api.Test;

/**
 * One line of the slide list, drawn without a frame so it runs headless. Added 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 2. Written after the code. Changed
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: the Done icon takes the place
 * of the handle mark.
 */
class RowRendererTest {

  private final RowRenderer renderer = new RowRenderer(new UiText());

  private JComponent drawn(String summary, Optional<String> warning) {
    MainWindowViewModel.RowView row =
        new MainWindowViewModel.RowView(new RowId("r1"), "Bible Passage", summary, warning);
    return (JComponent) renderer.getListCellRendererComponent(new JList<>(), row, 0, true, false);
  }

  private static List<JLabel> labels(Container container) {
    List<JLabel> found = new ArrayList<>();
    for (Component child : container.getComponents()) {
      if (child instanceof JLabel label) {
        found.add(label);
      } else if (child instanceof Container inner) {
        found.addAll(labels(inner));
      }
    }
    return found;
  }

  private static List<Icon> icons(Container container) {
    return labels(container).stream().map(JLabel::getIcon).filter(Objects::nonNull).toList();
  }

  @Test
  void aRowWithAWarningHasTheWarningIconAndIsReadAsAWarning() {
    JComponent line = drawn("John 8:12", Optional.of("Choose a passage"));

    JLabel any = labels(line).getFirst();
    assertThat(icons(line)).containsExactly(StatusIcon.WARNING.sized(any.getFont()));
    assertThat(labels(line)).extracting(JLabel::getText).doesNotContain("\u2261", "\u26a0");
    assertThat(line.getAccessibleContext().getAccessibleName())
        .isEqualTo("Warning Bible Passage John 8:12 Choose a passage");
  }

  @Test
  void aRowWithoutOneHasTheDoneIconTheNameAndItsSettingAtTheRight() {
    drawn("John 8:12", Optional.of("Choose a passage"));
    JComponent line = drawn("John 8:12", Optional.empty());

    JLabel any = labels(line).getFirst();
    assertThat(icons(line)).containsExactly(StatusIcon.DONE.sized(any.getFont()));
    assertThat(labels(line))
        .extracting(JLabel::getText)
        .filteredOn(text -> text != null && !text.isEmpty())
        .containsExactlyInAnyOrder("\u25b6", " Bible Passage", "John 8:12");
    assertThat(labels(line))
        .filteredOn(label -> "John 8:12".equals(label.getText()))
        .extracting(JLabel::getHorizontalAlignment)
        .containsExactly(SwingConstants.RIGHT);
    assertThat(line.getAccessibleContext().getAccessibleName())
        .isEqualTo("Done Bible Passage John 8:12");
  }

  @Test
  void aRowWithNoSettingIsReadWithoutAGap() {
    JComponent line = drawn("", Optional.empty());

    assertThat(line.getAccessibleContext().getAccessibleName()).isEqualTo("Done Bible Passage");
  }
}
