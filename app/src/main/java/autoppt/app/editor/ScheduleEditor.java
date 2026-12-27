package autoppt.app.editor;

import autoppt.app.main.MainWindowViewModel;
import autoppt.app.ui.Lines;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.core.model.RowId;
import autoppt.core.model.ScheduleRole;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * The Next Week's Schedule editor (M3j, frontend-components ScheduleEditor): the date line, one
 * plain text field per role in the template, labelled with the template's own text, in template
 * order and two to a line, and the note saying what an empty role shows (Changed 2026-12-26,
 * u4-service-builder code-generation, Step 20 feedback 13-14). The roles come from {@link
 * ScheduleRolesViewModel}, read once per session off the Swing thread; meanwhile the waiting line
 * shows, and a failure offers Try again. Added 2026-12-25, u4-service-builder code-generation, Step
 * 16. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2. Changed
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: plain text fields in place
 * of the drop-downs, with no name suggestions.
 */
final class ScheduleEditor implements Editor {

  /**
   * The columns a name field asks for, few enough for two roles to a line beside the widest slide
   * list; the fields then grow into the space there is. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 6-8.
   */
  private static final int NAME_COLUMNS = 8;

  private final MainWindowViewModel model;
  private final RowId id;
  private final JPanel panel = EditorParts.column();
  private final JLabel heading = EditorParts.heading("editor.heading");
  private final StatusLine warning = new StatusLine("editor.warning");
  private final JTextArea dateLine = Lines.line("schedule.date");
  private final JPanel fields = new JPanel(new GridBagLayout());
  private final JTextArea rolesLine = Lines.line("schedule.line");

  /**
   * What an empty role shows on the slide; hidden when layout.yaml does not say. Added 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 13-14.
   */
  private final JTextArea emptyNote;

  private final UiText text;
  private final JButton tryAgain;
  private final List<JTextField> nameFields = new ArrayList<>();
  private List<ScheduleRole> shownRoles = List.of();
  private Map<String, String> names;

  ScheduleEditor(
      MainWindowViewModel model, UiText text, ScheduleRolesViewModel roles, EditorView view) {
    this.model = model;
    this.text = text;
    this.id = view.row().id();
    this.names = view.row().names();
    tryAgain =
        EditorParts.button("schedule.tryAgain", text.get("button.tryAgain"), roles::tryAgain);
    // Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 13-14: in place of the
    // note that wrote N/A itself.
    emptyNote = EditorParts.emptyNote(text, "schedule.emptyNote", "");
    // With no roles yet the grid adds no space (Added 2026-12-26, u4-service-builder
    // code-generation, Step 20 feedback 29).
    fields.setVisible(false);
    EditorParts.line(panel, heading);
    EditorParts.line(panel, warning);
    EditorParts.line(panel, dateLine);
    EditorParts.line(panel, rolesLine);
    EditorParts.line(panel, tryAgain);
    EditorParts.group(panel, fields, emptyNote);
    update(view);
    // The roles are usually kept or on their way from the preload; else this reads them. Changed
    // 2026-12-26, u4-service-builder code-generation, Step 20 feedback 22.
    roles.show(this::rolesChanged, view.templateId().orElse(""));
  }

  private void rolesChanged(ScheduleRolesViewModel.State state) {
    Lines.show(rolesLine, state.line());
    tryAgain.setVisible(state.tryAgain());
    if (!state.roles().equals(shownRoles)) {
      shownRoles = state.roles();
      buildFields();
    }
    // The roles are read: the view model takes them, so the warning counts only the template's
    // roles. In a later event, because with roles read already this runs while the panel is still
    // building this editor (Added 2026-12-25, u4-service-builder code-generation, Step 20 review
    // fixes).
    if (state.line().isEmpty() && !state.tryAgain()) {
      List<ScheduleRole> read = state.roles();
      SwingUtilities.invokeLater(() -> model.templateRolesRead(read));
    }
  }

  private void buildFields() {
    fields.removeAll();
    nameFields.clear();
    for (int i = 0; i < shownRoles.size(); i++) {
      ScheduleRole role = shownRoles.get(i);
      JTextField field =
          EditorParts.field(
              "schedule.role." + role.placeholderKey(),
              name -> model.setRoleName(id, role.placeholderKey(), name));
      field.setColumns(NAME_COLUMNS);
      JLabel label = EditorParts.label(role.label(), field);
      int column = (i % 2) * 2;
      int line = i / 2;
      GridBagConstraints at = new GridBagConstraints();
      at.gridx = column;
      at.gridy = line;
      at.anchor = GridBagConstraints.LINE_START;
      at.insets = EditorParts.gridInsets(line, 8);
      fields.add(label, at);
      GridBagConstraints beside = new GridBagConstraints();
      beside.gridx = column + 1;
      beside.gridy = line;
      beside.weightx = 1;
      beside.fill = GridBagConstraints.HORIZONTAL;
      beside.insets = EditorParts.gridInsets(line, 16);
      fields.add(field, beside);
      nameFields.add(field);
    }
    fields.setVisible(!nameFields.isEmpty());
    showNames();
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
    // Read on each update, so it follows Check for updates.
    Lines.show(
        emptyNote,
        model.emptyRoleText().map(shown -> text.get("schedule.emptyNote", shown)).orElse(""));
    names = view.row().names();
    showNames();
  }

  /**
   * Writes a name that is not what its field shows, as after an undo of the service. Changed
   * 2026-12-25, u4-service-builder code-generation, Step 20 feedback. A blank name has no key in
   * the row, so spaces typed into a field with none are left as they are (Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 review fixes).
   */
  private void showNames() {
    for (int i = 0; i < nameFields.size(); i++) {
      String name = names.get(shownRoles.get(i).placeholderKey());
      JTextField field = nameFields.get(i);
      if (name != null || !field.getText().isBlank()) {
        EditorParts.setQuietly(field, name == null ? "" : name);
      }
    }
  }

  @Override
  public JComponent firstField() {
    return nameFields.isEmpty() ? panel : nameFields.getFirst();
  }
}
