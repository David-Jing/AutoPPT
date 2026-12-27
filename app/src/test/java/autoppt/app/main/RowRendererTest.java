package autoppt.app.main;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.Contrast;
import autoppt.app.ui.SettingText;
import autoppt.app.ui.StatusIcon;
import autoppt.app.ui.Themes;
import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import autoppt.core.settings.UserSettings.Theme;
import java.awt.Color;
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
import javax.swing.LookAndFeel;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * One line of the slide list, drawn without a frame so it runs headless. Added 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 2. Written after the code. Changed
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: the Done icon takes the place
 * of the handle mark. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8:
 * the name is never cut and the setting is muted.
 */
class RowRendererTest {

  private static final String LONG_SETTING = "A sermon title long enough to need cutting short";

  private final RowRenderer renderer = new RowRenderer(new UiText());
  private final LookAndFeel before = UIManager.getLookAndFeel();

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8. */
  @AfterEach
  void restore() throws Exception {
    UIManager.put("Spinner.editorAlignment", null);
    UIManager.setLookAndFeel(before);
  }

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

  // Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9.

  @Test
  void aSettingOfUpTo20CharactersIsShownWholeAndALongerOneIsCutAt20() {
    String twenty = "abcdefghij".repeat(2);

    // The cut is shared with the progress dialog (Changed 2026-12-26, u4-service-builder
    // code-generation, Step 20 feedback 25).
    assertThat(SettingText.shortened("")).isEmpty();
    assertThat(SettingText.shortened(twenty)).isEqualTo(twenty);
    assertThat(SettingText.shortened(twenty + "k")).isEqualTo(twenty + "\u2026");
  }

  @Test
  void anEmojiOrAChineseCharacterCountsAsOne() {
    // 20 code points, though the emoji is two Java chars.
    String twenty = "\uD83D\uDE00" + "\u672C".repeat(19);

    assertThat(SettingText.shortened(twenty)).isEqualTo(twenty);
    assertThat(SettingText.shortened(twenty + "\u6708")).isEqualTo(twenty + "\u2026");
    String emojiLast = "a".repeat(19) + "\uD83D\uDE00";
    assertThat(SettingText.shortened(emojiLast + "b")).isEqualTo(emojiLast + "\u2026");
  }

  @Test
  void aLongSettingIsDrawnCutAndReadInFull() {
    JComponent line = drawn(LONG_SETTING, Optional.empty());

    assertThat(labels(line)).extracting(JLabel::getText).contains("A sermon title long \u2026");
    assertThat(line.getAccessibleContext().getAccessibleName())
        .isEqualTo("Done Bible Passage " + LONG_SETTING);
  }

  // Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8.

  private static JLabel labelled(Container line, String text) {
    return labels(line).stream()
        .filter(label -> text.equals(label.getText()))
        .findFirst()
        .orElseThrow();
  }

  /** Lays out the component and everything in it, as showing it would. */
  private static void layOut(Container container) {
    container.doLayout();
    for (Component child : container.getComponents()) {
      if (child instanceof Container inner) {
        layOut(inner);
      }
    }
  }

  @Test
  void aRowTooNarrowForBothCutsTheSettingAndNeverTheName() {
    JComponent line = drawn(LONG_SETTING, Optional.empty());

    line.setSize(line.getPreferredSize().width - 80, line.getPreferredSize().height);
    layOut(line);

    JLabel name = labelled(line, " Bible Passage");
    // The setting is drawn already cut at 20 characters (Changed 2026-12-25, u4-service-builder
    // code-generation, Step 20 feedback 9).
    JLabel setting = labelled(line, "A sermon title long \u2026");
    assertThat(name.getWidth()).isEqualTo(name.getPreferredSize().width);
    assertThat(setting.getWidth()).isPositive().isLessThan(setting.getPreferredSize().width);
  }

  @Test
  void aNameWiderThanTheRowItselfEndsAtTheRowsEdge() {
    JComponent line = drawn(LONG_SETTING, Optional.empty());

    line.setSize(80, line.getPreferredSize().height);
    layOut(line);

    JLabel name = labelled(line, " Bible Passage");
    Container title = name.getParent();
    assertThat(name.getWidth()).isLessThan(name.getPreferredSize().width);
    assertThat(title.getX() + name.getX() + name.getWidth())
        .isLessThanOrEqualTo(line.getWidth() - line.getInsets().right);
  }

  private static JComponent drawnUnder(
      JList<MainWindowViewModel.RowView> list, boolean selected, boolean focused) {
    MainWindowViewModel.RowView row =
        new MainWindowViewModel.RowView(
            new RowId("r1"), "Bible Passage", "John 8:12", Optional.empty());
    return (JComponent)
        new RowRenderer(new UiText()).getListCellRendererComponent(list, row, 0, selected, focused);
  }

  @Test
  void theSettingIsAMutedGreyThatStillReadsOnTheListInBothThemes() {
    for (Theme theme : Theme.values()) {
      Themes.apply(theme);
      JList<MainWindowViewModel.RowView> list = new JList<>();

      JComponent line = drawnUnder(list, false, false);

      Color name = labelled(line, " Bible Passage").getForeground();
      Color setting = labelled(line, "John 8:12").getForeground();
      assertThat(name).as("%s name", theme).isEqualTo(list.getForeground());
      assertThat(setting).as("%s setting", theme).isNotEqualTo(name);
      assertThat(Contrast.ratio(setting, list.getBackground()))
          .as("%s setting contrast", theme)
          .isGreaterThanOrEqualTo(4.5)
          .isLessThan(Contrast.ratio(name, list.getBackground()));
    }
  }

  @Test
  void onASelectedRowBothTextsUseTheSelectionsTextColourInBothThemes() {
    for (Theme theme : Theme.values()) {
      Themes.apply(theme);
      JList<MainWindowViewModel.RowView> list = new JList<>();

      JComponent line = drawnUnder(list, true, true);

      assertThat(labelled(line, " Bible Passage").getForeground())
          .as("%s name", theme)
          .isEqualTo(list.getSelectionForeground());
      assertThat(labelled(line, "John 8:12").getForeground())
          .as("%s setting", theme)
          .isEqualTo(list.getSelectionForeground());
    }
  }
}
