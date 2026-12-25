package autoppt.app.main;

import autoppt.app.ui.StatusIcon;
import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Component;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

/**
 * One line of the slide list (frontend-components RowRenderer, M2): {@code ▶} for the selected row,
 * the Done icon when the row has no warning and the Warning icon when it has one (R9), the row's
 * name, and its main setting right aligned at the right. The selected row also takes the list's own
 * selection colours from FlatLaf. Added 2026-12-25, u4-service-builder code-generation, Step 16.
 * Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2. Changed 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 3: the Done icon takes the place of the
 * handle mark.
 */
final class RowRenderer implements ListCellRenderer<MainWindowViewModel.RowView> {

  private final UiText text;
  private final JPanel panel = new JPanel(new BorderLayout(8, 0));
  private final JLabel selectedMark = new JLabel();
  private final JLabel symbol = new JLabel();
  private final JLabel name = new JLabel();
  private final JLabel summary = new JLabel();

  RowRenderer(UiText text) {
    this.text = text;
    panel.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 8));
    JPanel marks = new JPanel(new BorderLayout());
    marks.setOpaque(false);
    marks.add(selectedMark, BorderLayout.WEST);
    marks.add(symbol, BorderLayout.CENTER);
    JPanel title = new JPanel(new BorderLayout());
    title.setOpaque(false);
    title.add(marks, BorderLayout.WEST);
    title.add(name, BorderLayout.CENTER);
    panel.add(title, BorderLayout.CENTER);
    summary.setHorizontalAlignment(SwingConstants.RIGHT);
    panel.add(summary, BorderLayout.EAST);
  }

  @Override
  public Component getListCellRendererComponent(
      JList<? extends MainWindowViewModel.RowView> list,
      MainWindowViewModel.RowView row,
      int index,
      boolean selected,
      boolean focused) {
    StatusIcon icon = row.warning().isPresent() ? StatusIcon.WARNING : StatusIcon.DONE;
    selectedMark.setText(selected ? text.get("main.selectedMark") : " ");
    symbol.setIcon(icon.sized(symbol.getFont()));
    name.setText(" " + row.name());
    summary.setText(row.summary());
    panel.setBackground(selected ? list.getSelectionBackground() : list.getBackground());
    for (JLabel label : new JLabel[] {selectedMark, symbol, name, summary}) {
      label.setForeground(selected ? list.getSelectionForeground() : list.getForeground());
    }
    panel.setBorder(
        focused
            ? BorderFactory.createCompoundBorder(
                UIManager.getBorder("List.focusCellHighlightBorder"),
                BorderFactory.createEmptyBorder(2, 5, 2, 7))
            : BorderFactory.createEmptyBorder(3, 6, 3, 8));
    // A screen reader hears the icon's word, the name, the summary and the warning.
    panel
        .getAccessibleContext()
        .setAccessibleName(
            Stream.of(text.get(icon.key()), row.name(), row.summary(), row.warning().orElse(""))
                .filter(part -> !part.isEmpty())
                .collect(Collectors.joining(" ")));
    return panel;
  }
}
