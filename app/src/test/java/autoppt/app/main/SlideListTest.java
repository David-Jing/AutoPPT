package autoppt.app.main;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import java.awt.BorderLayout;
import java.util.Optional;
import javax.swing.DefaultListModel;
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

  private static MainWindowViewModel.RowView row(String name) {
    return new MainWindowViewModel.RowView(new RowId(name), name, "", Optional.empty());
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
    SlideList.fitWidth(panel, scroll, list);
    assertThat(panel.getPreferredSize().width).isEqualTo(320);

    rows.addElement(
        row(
            "A name much longer than any list could ever show at the smallest window size, so the"
                + " list stops at its most"));
    SlideList.fitWidth(panel, scroll, list);
    assertThat(panel.getPreferredSize().width).isEqualTo(WindowPlace.MIN_WIDTH / 2);

    rows.removeElementAt(1);
    SlideList.fitWidth(panel, scroll, list);
    assertThat(panel.getPreferredSize().width).isEqualTo(320);
  }
}
