package autoppt.app.dialogs;

import autoppt.app.settings.SettingsViewModel;
import autoppt.app.ui.FieldUndo;
import autoppt.app.ui.Themes;
import autoppt.app.ui.UiText;
import autoppt.core.errors.ErrorModel;
import autoppt.core.settings.UserSettings.Theme;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.nio.file.Path;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JSeparator;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * The Settings dialog (M6, frontend-components SettingsDialog, W9), a thin view over {@link
 * SettingsViewModel}: the delete-last-week option, Your name, the Light or Dark theme, Replace
 * setup file and Sign out of Google, and at the bottom "AutoPPT [version]" and Close, the default
 * button. Escape and the close button close it, which saves a changed name. There is no Reload all
 * hymns button in U4. Added 2026-12-25, u4-service-builder code-generation, Step 17.
 *
 * <p>The name field has its own undo and redo ({@link FieldUndo}). Changed 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback.
 */
public final class SettingsDialog implements SettingsViewModel.Listener {

  /** What Settings asks of the main window and the screen flow. */
  public interface Outside {
    /** The name was saved at close: the greeting changes now (AC14.1.2). */
    void nameChanged(String name);

    /** After Sign out of Google: the sign-in-again step (M8b). */
    void openSignInAgain();
  }

  private final SettingsViewModel model;
  private final UiText text;
  private final Path logsFolder;
  private final Outside outside;
  private final JDialog dialog;
  private final JCheckBox deleteLastWeeks;
  private final JTextField name = new JTextField(24);
  private final JRadioButton light;
  private final JRadioButton dark;
  private final JButton replaceSetup;
  private final JButton signOut;
  private final JLabel version = new JLabel();
  private boolean rendering;

  public SettingsDialog(
      Window owner, SettingsViewModel model, UiText text, Path logsFolder, Outside outside) {
    this.model = model;
    this.text = text;
    this.logsFolder = logsFolder;
    this.outside = outside;
    dialog = Dialogs.modal(owner, "settings", text.get("settings.title"), model::close);
    deleteLastWeeks = new JCheckBox(text.get("settings.deleteLastWeeks"));
    deleteLastWeeks.setName("settings.deleteLastWeeks");
    deleteLastWeeks.addActionListener(
        event -> {
          if (!rendering) {
            model.setDeleteLastWeeks(deleteLastWeeks.isSelected());
          }
        });
    name.setName("settings.name");
    name.getDocument().addDocumentListener(new Typed());
    FieldUndo.install(name);
    light = new JRadioButton(text.get("settings.light"));
    light.setName("settings.themeLight");
    dark = new JRadioButton(text.get("settings.dark"));
    dark.setName("settings.themeDark");
    ButtonGroup themes = new ButtonGroup();
    themes.add(light);
    themes.add(dark);
    light.addActionListener(event -> themeChosen(Theme.LIGHT));
    dark.addActionListener(event -> themeChosen(Theme.DARK));
    replaceSetup =
        Dialogs.button(
            "settings.replaceSetup", text.get("settings.replaceSetup"), this::chooseFile);
    signOut = Dialogs.button("settings.signOut", text.get("settings.signOut"), model::signOut);
    version.setName("settings.version");
    JButton close = Dialogs.button("settings.close", text.get("button.close"), model::close);

    JPanel content = new JPanel();
    content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
    add(content, deleteLastWeeks);
    JLabel nameLabel = new JLabel(text.get("settings.name"));
    nameLabel.setLabelFor(name);
    add(content, line(nameLabel, name));
    JLabel themeLabel = new JLabel(text.get("settings.theme"));
    add(content, line(themeLabel, light, dark));
    add(content, line(replaceSetup, signOut));
    JPanel bottom = new JPanel(new BorderLayout());
    bottom.add(new JSeparator(), BorderLayout.NORTH);
    bottom.add(version, BorderLayout.WEST);
    bottom.add(Dialogs.buttons(close), BorderLayout.EAST);
    Dialogs.finish(
        dialog, content, bottom, close, model::close, deleteLastWeeks, new Dimension(480, 360));
  }

  private static JPanel line(JComponent... parts) {
    JPanel line = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
    for (JComponent part : parts) {
      line.add(part);
    }
    line.setMaximumSize(new Dimension(Integer.MAX_VALUE, line.getPreferredSize().height));
    return line;
  }

  private static void add(JPanel column, JComponent part) {
    part.setAlignmentX(Component.LEFT_ALIGNMENT);
    column.add(part);
    column.add(Box.createVerticalStrut(12));
  }

  /** Opens Settings and waits until it closes. Swing thread only. */
  public void open() {
    model.open(this);
    dialog.setVisible(true);
  }

  private void themeChosen(Theme theme) {
    if (!rendering) {
      model.setTheme(theme);
    }
  }

  /** Replace setup file: a file chooser, then the checks (W9 step 5). */
  private void chooseFile() {
    JFileChooser chooser = new JFileChooser();
    chooser.setName("settings.setupChooser");
    chooser.setDialogTitle(text.get("wizard.chooseFile"));
    if (chooser.showOpenDialog(dialog) == JFileChooser.APPROVE_OPTION) {
      model.replaceSetupFile(chooser.getSelectedFile().toPath());
    }
  }

  @Override
  public void changed(SettingsViewModel.State state) {
    rendering = true;
    try {
      deleteLastWeeks.setSelected(state.deleteLastWeeks());
      if (!name.getText().equals(state.name())) {
        name.setText(state.name());
        // The name as read is not typing: undo must not blank it.
        FieldUndo.forget(name);
      }
      light.setSelected(state.theme() == Theme.LIGHT);
      dark.setSelected(state.theme() == Theme.DARK);
      version.setText(state.versionLine());
      deleteLastWeeks.setEnabled(state.loaded());
      name.setEnabled(state.loaded());
      light.setEnabled(state.loaded());
      dark.setEnabled(state.loaded());
      replaceSetup.setEnabled(state.loaded() && !state.busy());
      signOut.setEnabled(state.loaded() && !state.busy());
    } finally {
      rendering = false;
    }
  }

  @Override
  public void applyTheme(Theme theme) {
    Themes.apply(theme);
  }

  @Override
  public void nameChanged(String newName) {
    outside.nameChanged(newName);
  }

  @Override
  public void showReplaceResult(String line) {
    ReplaceSetupResultDialog.show(dialog, line, text);
  }

  @Override
  public void close() {
    dialog.dispose();
  }

  @Override
  public void openSignInAgain() {
    outside.openSignInAgain();
  }

  @Override
  public void showError(ErrorModel.Problem problem, String supportText) {
    ErrorDialog.show(dialog, problem, supportText, text, logsFolder);
  }

  /** The name field as typed goes to the view model; it is saved when Settings closes. */
  private final class Typed implements DocumentListener {
    @Override
    public void insertUpdate(DocumentEvent event) {
      typed();
    }

    @Override
    public void removeUpdate(DocumentEvent event) {
      typed();
    }

    @Override
    public void changedUpdate(DocumentEvent event) {
      typed();
    }

    private void typed() {
      if (!rendering) {
        model.nameTyped(name.getText());
      }
    }
  }
}
