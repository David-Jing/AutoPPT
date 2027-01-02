package autoppt.app.main;

import autoppt.app.ui.SettingText;
import autoppt.app.ui.StatusIcon;
import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Insets;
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
 * One line of the slide list: {@code ▶} for the selected row, the Done icon when the row has no
 * warning and the Warning icon when it has one, the row's name, and its main setting right aligned
 * at the right. The selected row also takes the list's own selection colours from FlatLaf. In a row
 * too narrow for both, only the setting is cut, never the name; and the setting is a muted grey
 * from the theme except on the selected row. The setting is cut at 20 characters. The cut and the
 * grey are in {@link SettingText}, which the progress dialog uses too.
 *
 * <p>The {@code ▶} marks the selected row as well as the selection colours, so the selection does
 * not depend on colour alone.
 */
final class RowRenderer implements ListCellRenderer<MainWindowViewModel.RowView> {

  private final UiText text;
  private final JPanel panel = new JPanel(new NameFirst());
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
    panel.add(title, BorderLayout.WEST);
    summary.setHorizontalAlignment(SwingConstants.RIGHT);
    panel.add(summary, BorderLayout.CENTER);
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
    summary.setText(SettingText.shortened(row.summary()));
    panel.setBackground(selected ? list.getSelectionBackground() : list.getBackground());
    for (JLabel label : new JLabel[] {selectedMark, symbol, name}) {
      label.setForeground(selected ? list.getSelectionForeground() : list.getForeground());
    }
    summary.setForeground(
        selected
            ? list.getSelectionForeground()
            : SettingText.muted(list.getForeground(), list.getBackground()));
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

  /**
   * The name's side takes its whole width and the setting what is left, so only the setting is cut.
   * A name wider than the row itself ends at the row's edge, with "…".
   */
  private static final class NameFirst extends BorderLayout {
    private static final long serialVersionUID = 1L;

    NameFirst() {
      super(8, 0);
    }

    @Override
    public void layoutContainer(Container row) {
      super.layoutContainer(row);
      Component title = getLayoutComponent(BorderLayout.WEST);
      Insets insets = row.getInsets();
      int room = row.getWidth() - insets.left - insets.right;
      if (title.getWidth() > room) {
        title.setSize(room, title.getHeight());
      }
    }
  }
}
