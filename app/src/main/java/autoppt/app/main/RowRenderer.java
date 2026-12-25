package autoppt.app.main;

import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Component;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import javax.swing.UIManager;

/**
 * One line of the slide list (frontend-components RowRenderer, M2): {@code ▶} for the selected row,
 * the {@code ≡} handle, or {@code ⚠} when the row has a warning (R9), the row's name, and its short
 * summary at the right. The selected row also takes the list's own selection colours from FlatLaf.
 * Added 2026-12-25, u4-service-builder code-generation, Step 16.
 */
final class RowRenderer implements ListCellRenderer<MainWindowViewModel.RowView> {

  private final UiText text;
  private final JPanel panel = new JPanel(new BorderLayout(8, 0));
  private final JLabel name = new JLabel();
  private final JLabel summary = new JLabel();

  RowRenderer(UiText text) {
    this.text = text;
    panel.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 8));
    panel.add(name, BorderLayout.CENTER);
    panel.add(summary, BorderLayout.EAST);
  }

  @Override
  public Component getListCellRendererComponent(
      JList<? extends MainWindowViewModel.RowView> list,
      MainWindowViewModel.RowView row,
      int index,
      boolean selected,
      boolean focused) {
    String mark = selected ? text.get("main.selectedMark") : " ";
    String symbol =
        row.warning().isPresent() ? text.get("main.warningMark") : text.get("main.handle");
    name.setText(mark + symbol + " " + row.name());
    summary.setText(row.summary());
    panel.setBackground(selected ? list.getSelectionBackground() : list.getBackground());
    name.setForeground(selected ? list.getSelectionForeground() : list.getForeground());
    summary.setForeground(selected ? list.getSelectionForeground() : list.getForeground());
    panel.setBorder(
        focused
            ? BorderFactory.createCompoundBorder(
                UIManager.getBorder("List.focusCellHighlightBorder"),
                BorderFactory.createEmptyBorder(2, 5, 2, 7))
            : BorderFactory.createEmptyBorder(3, 6, 3, 8));
    // A screen reader hears the name, the summary and the warning.
    panel
        .getAccessibleContext()
        .setAccessibleName(
            String.join(" ", row.name(), row.summary(), row.warning().orElse("")).strip());
    return panel;
  }
}
