package autoppt.app.main;

import autoppt.app.ui.Contrast;
import autoppt.app.ui.StatusIcon;
import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Color;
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
 * One line of the slide list (frontend-components RowRenderer, M2): {@code ▶} for the selected row,
 * the Done icon when the row has no warning and the Warning icon when it has one (R9), the row's
 * name, and its main setting right aligned at the right. The selected row also takes the list's own
 * selection colours from FlatLaf. Added 2026-12-25, u4-service-builder code-generation, Step 16.
 * Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2. Changed 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 3: the Done icon takes the place of the
 * handle mark. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: in a
 * row too narrow for both, only the setting is cut, never the name; and the setting is a muted grey
 * from the theme except on the selected row. Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 9: the setting is cut at 20 characters.
 */
final class RowRenderer implements ListCellRenderer<MainWindowViewModel.RowView> {

  /**
   * The least contrast of the setting on the list's background (WCAG 1.4.3). Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 6-8.
   */
  private static final double LEAST_CONTRAST = 4.5;

  /**
   * The most characters of a setting the slide list shows, in code points; a longer one is cut
   * there with "…". The accessible name, the progress dialog and the support text keep it whole.
   * Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9.
   */
  private static final int MOST_SETTING = 20;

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
    summary.setText(shortened(row.summary()));
    panel.setBackground(selected ? list.getSelectionBackground() : list.getBackground());
    for (JLabel label : new JLabel[] {selectedMark, symbol, name}) {
      label.setForeground(selected ? list.getSelectionForeground() : list.getForeground());
    }
    summary.setForeground(selected ? list.getSelectionForeground() : muted(list));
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
   * The setting as the slide list draws it: whole up to {@link #MOST_SETTING} code points, else
   * those and "…". The row's width may cut it shorter still. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 9.
   */
  static String shortened(String setting) {
    if (setting.codePointCount(0, setting.length()) <= MOST_SETTING) {
      return setting;
    }
    return setting.substring(0, setting.offsetByCodePoints(0, MOST_SETTING)) + "\u2026";
  }

  /**
   * The theme's disabled-text grey, darkened or lightened toward the list's text until it reads on
   * the list. Read each time, so it follows a change of theme. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 6-8.
   */
  private static Color muted(JList<?> list) {
    return Contrast.muted(
        UIManager.getColor("Label.disabledForeground"),
        list.getForeground(),
        list.getBackground(),
        LEAST_CONTRAST);
  }

  /**
   * The name's side takes its whole width and the setting what is left, so only the setting is cut.
   * A name wider than the row itself ends at the row's edge, with "…". Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 6-8.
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
