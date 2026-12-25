package autoppt.app.editor;

import autoppt.app.main.MainWindowViewModel;
import autoppt.app.ui.Lines;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import autoppt.core.model.ScheduleRole;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;

/**
 * The Next Week's Schedule editor (M3j, frontend-components ScheduleEditor): the date line, one
 * editable drop-down per role in the template, labelled with the template's own text, in template
 * order and two to a line, each suggesting the names used before (R27), and the note. The roles
 * come from {@link ScheduleRolesViewModel}, read once per session off the Swing thread; meanwhile
 * the waiting line shows, and a failure offers Try again. Added 2026-12-25, u4-service-builder
 * code-generation, Step 16. Changed 2026-12-25, u4-service-builder code-generation, Step 20
 * feedback 2.
 */
final class ScheduleEditor implements Editor {

  private final MainWindowViewModel model;
  private final RowId id;
  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final StatusLine warning = new StatusLine("editor.warning");
  private final JTextArea dateLine = Lines.line("schedule.date");
  private final JPanel fields = new JPanel(new GridBagLayout());
  private final JTextArea rolesLine = Lines.line("schedule.line");
  private final JButton tryAgain;
  private final List<JComboBox<String>> combos = new ArrayList<>();
  private List<ScheduleRole> shownRoles = List.of();
  private List<String> shownSuggestions = List.of();
  private Map<String, String> names;

  /**
   * Set while {@link #showNames} writes the drop-downs, so those writes are not changes. Changed
   * 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
   */
  private boolean showing;

  ScheduleEditor(
      MainWindowViewModel model, UiText text, ScheduleRolesViewModel roles, EditorView view) {
    this.model = model;
    this.id = view.row().id();
    this.names = view.row().names();
    tryAgain =
        EditorParts.button("schedule.tryAgain", text.get("button.tryAgain"), roles::tryAgain);
    EditorParts.add(panel, heading);
    EditorParts.add(panel, warning);
    EditorParts.add(panel, dateLine);
    EditorParts.add(panel, rolesLine);
    EditorParts.add(panel, tryAgain);
    EditorParts.add(panel, fields);
    EditorParts.add(panel, EditorParts.note("schedule.note", text.get("schedule.note")));
    update(view);
    // The roles are read the first time a schedule row is shown, and the suggestions every time.
    roles.show(this::rolesChanged, view.templateId().orElse(""));
  }

  private void rolesChanged(ScheduleRolesViewModel.State state) {
    Lines.show(rolesLine, state.line());
    tryAgain.setVisible(state.tryAgain());
    if (!state.roles().equals(shownRoles) || !state.suggestions().equals(shownSuggestions)) {
      shownRoles = state.roles();
      shownSuggestions = state.suggestions();
      buildFields();
    }
  }

  private void buildFields() {
    fields.removeAll();
    combos.clear();
    for (int i = 0; i < shownRoles.size(); i++) {
      ScheduleRole role = shownRoles.get(i);
      JComboBox<String> combo = new JComboBox<>(shownSuggestions.toArray(new String[0]));
      combo.setName("schedule.role." + role.placeholderKey());
      combo.setEditable(true);
      JTextField typed = (JTextField) combo.getEditor().getEditorComponent();
      typed.setName("schedule.roleText." + role.placeholderKey());
      combo.setSelectedItem(names.getOrDefault(role.placeholderKey(), ""));
      EditorParts.onChange(typed, name -> model.setRoleName(id, role.placeholderKey(), name));
      combo.addActionListener(
          event -> {
            if (!showing && combo.getSelectedItem() instanceof String picked) {
              model.setRoleName(id, role.placeholderKey(), picked);
            }
          });
      JLabel label = EditorParts.label(role.label(), combo);
      int column = (i % 2) * 2;
      int line = i / 2;
      GridBagConstraints at = new GridBagConstraints();
      at.gridx = column;
      at.gridy = line;
      at.anchor = GridBagConstraints.LINE_START;
      at.insets = new Insets(2, 0, 2, 8);
      fields.add(label, at);
      GridBagConstraints field = new GridBagConstraints();
      field.gridx = column + 1;
      field.gridy = line;
      field.weightx = 1;
      field.fill = GridBagConstraints.HORIZONTAL;
      field.insets = new Insets(2, 0, 2, 16);
      fields.add(combo, field);
      combos.add(combo);
    }
    fields.revalidate();
    fields.repaint();
  }

  @Override
  public JComponent component() {
    return panel;
  }

  @Override
  public void update(EditorView view) {
    heading.setText(view.heading());
    warning.show(view.warningLine());
    Lines.show(dateLine, view.scheduleDateLine());
    names = view.row().names();
    showNames();
  }

  /**
   * Writes a name that is not what its drop-down shows, as after an undo of the service. Changed
   * 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
   */
  private void showNames() {
    for (int i = 0; i < combos.size(); i++) {
      JComboBox<String> combo = combos.get(i);
      JTextField typed = (JTextField) combo.getEditor().getEditorComponent();
      String name = names.getOrDefault(shownRoles.get(i).placeholderKey(), "");
      if (!typed.getText().equals(name)) {
        showing = true;
        try {
          EditorParts.setQuietly(typed, name);
          combo.setSelectedItem(name);
        } finally {
          showing = false;
        }
      }
    }
  }

  @Override
  public JComponent firstField() {
    return combos.isEmpty() ? panel : combos.getFirst();
  }
}
