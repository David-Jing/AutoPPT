package autoppt.app.main;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import java.awt.BorderLayout;
import java.awt.FontMetrics;
import java.util.List;
import java.util.Optional;
import javax.swing.DefaultListModel;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import org.junit.jupiter.api.Test;

/**
 * The slide list's parts, built with no window: a list that drag and drop is not yet turned on for,
 * since that needs a screen. Added 2026-12-25, u4-service-builder code-generation, Step 20 review
 * fixes; written before the code.
 */
class SlideListTest {

  private static final Optional<String> NONE = Optional.empty();

  private static MainWindowViewModel.RowView row(String name) {
    return new MainWindowViewModel.RowView(new RowId(name), name, "", NONE);
  }

  @Test
  void theListHasNoSidewaysScrollBarAndItsRowsAreAsWideAsItsView() {
    JList<MainWindowViewModel.RowView> list = SlideList.rowList(new DefaultListModel<>());

    JScrollPane scroll = SlideList.rowScroll(list);

    assertThat(scroll.getHorizontalScrollBarPolicy())
        .isEqualTo(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    assertThat(scroll.getViewport().getView()).isSameAs(list);
    assertThat(list.getScrollableTracksViewportWidth()).isTrue();
  }

  @Test
  void thePanelIsAsWideAsItsWidestRowBetweenItsLeastAndItsMost() {
    DefaultListModel<MainWindowViewModel.RowView> rows = new DefaultListModel<>();
    JList<MainWindowViewModel.RowView> list = SlideList.rowList(rows);
    list.setCellRenderer(new RowRenderer(new UiText()));
    JScrollPane scroll = SlideList.rowScroll(list);
    JPanel panel = new JPanel(new BorderLayout());
    panel.add(scroll);

    rows.addElement(row("Offering"));
    SlideList.fitWidth(panel, scroll, list, List.of());
    assertThat(panel.getPreferredSize().width).isEqualTo(320);

    rows.addElement(
        row(
            "A name much longer than any list could ever show at the smallest window size, so the"
                + " list stops at its most"));
    SlideList.fitWidth(panel, scroll, list, List.of());
    assertThat(panel.getPreferredSize().width).isEqualTo(WindowPlace.MIN_WIDTH / 2);

    rows.removeElementAt(1);
    SlideList.fitWidth(panel, scroll, list, List.of());
    assertThat(panel.getPreferredSize().width).isEqualTo(320);
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. */
  @Test
  void theLeastWidthHoldsTheLongestTypeNameWithATwentyCharacterSetting() {
    DefaultListModel<MainWindowViewModel.RowView> rows = new DefaultListModel<>();
    JList<MainWindowViewModel.RowView> list = SlideList.rowList(rows);
    list.setCellRenderer(new RowRenderer(new UiText()));
    JScrollPane scroll = SlideList.rowScroll(list);
    JPanel panel = new JPanel(new BorderLayout());
    panel.add(scroll);
    String longest = "Bible Verse Memorization Practice";
    String setting = "1 Corinthians 13:4-7";
    List<String> types = List.of("Hymn", longest);

    rows.addElement(row("Offering"));
    SlideList.fitWidth(panel, scroll, list, types);
    int least = panel.getPreferredSize().width;
    JLabel label = new JLabel();
    FontMetrics font = label.getFontMetrics(label.getFont());
    assertThat(least)
        .isGreaterThan(320)
        .isGreaterThan(font.stringWidth(longest) + font.stringWidth(setting));

    // The row the least width is made for fits it exactly; a longer one still widens the list.
    rows.addElement(new MainWindowViewModel.RowView(new RowId("a"), longest, setting, NONE));
    SlideList.fitWidth(panel, scroll, list, types);
    assertThat(panel.getPreferredSize().width).isEqualTo(least);
    rows.addElement(row(longest + " and a good many more words to follow it"));
    SlideList.fitWidth(panel, scroll, list, types);
    assertThat(panel.getPreferredSize().width)
        .isGreaterThan(least)
        .isLessThanOrEqualTo(WindowPlace.MIN_WIDTH / 2);
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. */
  @Test
  void aLeastWidthPastTheMostWins() {
    JList<MainWindowViewModel.RowView> list = SlideList.rowList(new DefaultListModel<>());
    list.setCellRenderer(new RowRenderer(new UiText()));
    JScrollPane scroll = SlideList.rowScroll(list);
    JPanel panel = new JPanel(new BorderLayout());
    panel.add(scroll);

    SlideList.fitWidth(panel, scroll, list, List.of("Wide ".repeat(20)));

    assertThat(panel.getPreferredSize().width).isGreaterThan(WindowPlace.MIN_WIDTH / 2);
  }
}
