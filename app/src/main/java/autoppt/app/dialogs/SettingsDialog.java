package autoppt.app.dialogs;

import autoppt.app.editor.HymnAsker.Question;
import autoppt.app.settings.SettingsViewModel;
import autoppt.app.settings.UpdateChecks;
import autoppt.app.ui.FieldUndo;
import autoppt.app.ui.StatusLine;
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
import javax.swing.BorderFactory;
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
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * The Settings dialog (M6, frontend-components SettingsDialog, W9), a thin view over {@link
 * SettingsViewModel}: the delete-last-week option, Your name, the Light or Dark theme, Replace
 * setup file and Sign out of Google, and at the bottom "AutoPPT [version]" and Close, the default
 * button. Escape and the close button close it, which saves a changed name. Added 2026-12-25,
 * u4-service-builder code-generation, Step 17.
 *
 * <p>Reload all hymns, with its line, its hint, the question, the progress dialog and the failure
 * message (U5 functional-spec W8). Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 17.
 * On screen it is now Reset all local hymn edits, its hint is the button's tooltip, and its line
 * and the Check for updates line keep their places. Changed 2026-12-30, u5-hymns-and-sharing
 * code-generation, Step 22 feedback 3.
 *
 * <p>The name field has its own undo and redo ({@link FieldUndo}). Changed 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback.
 *
 * <p>Check for updates and its line, from {@link UpdateChecks}: the button is off while a check
 * runs. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4.
 */
public final class SettingsDialog implements SettingsViewModel.Listener {

  /**
   * What Settings asks of the screen flow. Changed 2026-12-25, u4-service-builder code-generation,
   * Step 20 feedback 4.
   */
  public interface Outside {
    /** After Sign out of Google: the sign-in-again step (M8b). */
    void openSignInAgain();
  }

  private final SettingsViewModel model;
  private final UpdateChecks updates;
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
  private final JButton checkForUpdates;
  private final StatusLine updateLine = new StatusLine("settings.updateLine");
  private final JLabel version = new JLabel();
  private final JButton reloadHymns;
  private final StatusLine reloadResult = new StatusLine("settings.reloadResult");
  private final ReloadProgressDialog reloadProgress;
  private boolean checkingUpdates;
  private boolean reloading;
  private boolean rendering;

  public SettingsDialog(
      Window owner,
      SettingsViewModel model,
      UpdateChecks updates,
      UiText text,
      Path logsFolder,
      Outside outside) {
    this.model = model;
    this.updates = updates;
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
    checkForUpdates =
        Dialogs.button(
            "settings.checkForUpdates",
            text.get("settings.checkForUpdates"),
            updates::checkForUpdates);
    reloadHymns =
        Dialogs.button("settings.reloadHymns", text.get("hymn.reloadAll"), model::reloadAllHymns);
    reloadProgress = new ReloadProgressDialog(dialog, text);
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
    addHymnRows(
        content,
        checkForUpdates,
        updateLine,
        reloadHymns,
        reloadResult,
        text.get("settings.reloadHint"));
    JPanel bottom = new JPanel(new BorderLayout());
    bottom.add(new JSeparator(), BorderLayout.NORTH);
    bottom.add(version, BorderLayout.WEST);
    bottom.add(Dialogs.buttons(close), BorderLayout.EAST);
    Dialogs.finish(
        dialog, content, bottom, close, model::close, deleteLastWeeks, new Dimension(480, 440));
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

  /**
   * Check for updates and its line, then Reset all local hymn edits with its line next to it. Each
   * line has a place that keeps its height, so nothing below moves when the line appears, wraps or
   * empties. Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 3.
   */
  static void addHymnRows(
      JPanel column,
      JButton check,
      StatusLine checkLine,
      JButton reset,
      StatusLine resetLine,
      String resetTooltip) {
    add(column, line(check));
    add(column, steady(checkLine));
    add(column, resetRow(reset, resetLine, resetTooltip));
  }

  /** A place two text lines tall, enough for the longest line, whether the line shows or not. */
  private static JPanel steady(StatusLine line) {
    JPanel place =
        new JPanel(new BorderLayout()) {
          private static final long serialVersionUID = 1L;

          @Override
          public Dimension getPreferredSize() {
            int textLine = getFontMetrics(UIManager.getFont("Label.font")).getHeight();
            return new Dimension(0, 2 * textLine);
          }

          @Override
          public Dimension getMinimumSize() {
            return getPreferredSize();
          }

          @Override
          public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
          }
        };
    place.add(line, BorderLayout.CENTER);
    return place;
  }

  /**
   * Reset all local hymn edits (U5 frontend-components SettingsDialog): the button, which says what
   * it does in its tooltip, with its result line next to it.
   */
  private static JPanel resetRow(JButton button, StatusLine result, String tooltip) {
    button.setToolTipText(tooltip);
    button.getAccessibleContext().setAccessibleDescription(tooltip);
    // At the top of its own panel, so the row does not stretch the button.
    JPanel left = new JPanel(new BorderLayout());
    left.add(button, BorderLayout.NORTH);
    JPanel row =
        new JPanel(new BorderLayout(12, 0)) {
          private static final long serialVersionUID = 1L;

          /** As tall as its parts, so the column does not stretch it. */
          @Override
          public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
          }
        };
    // In line with the other buttons, which a flow layout sets 12 in from the left.
    row.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 0));
    row.add(left, BorderLayout.WEST);
    row.add(steady(result), BorderLayout.CENTER);
    return row;
  }

  /**
   * The dialog's window: the full download shows over it while Settings is open. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 4.
   */
  public Window window() {
    return dialog;
  }

  /** Opens Settings and waits until it closes. Swing thread only. */
  public void open() {
    updates.watchUpdates(this::showUpdate);
    try {
      model.open(this);
      dialog.setVisible(true);
    } finally {
      updates.stopWatchingUpdates();
    }
  }

  private void showUpdate(UpdateChecks.Status status) {
    checkingUpdates = status.running();
    checkForUpdates.setEnabled(!checkingUpdates && !reloading);
    updateLine.show(status.line());
  }

  /**
   * The reload's button, line and progress dialog. When the reload ends, the focus goes back to the
   * button (R18); Check for updates is off while it runs.
   */
  private void showReload(SettingsViewModel.State state) {
    boolean ended = reloading && !state.reloading();
    reloading = state.reloading();
    reloadHymns.setEnabled(state.reloadEnabled());
    reloadResult.show(state.reloadLine());
    checkForUpdates.setEnabled(!checkingUpdates && !reloading);
    reloadProgress.update(state.reloading(), state.reloadProgress());
    if (ended) {
      reloadHymns.requestFocusInWindow();
    }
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
      showReload(state);
    } finally {
      rendering = false;
    }
  }

  @Override
  public boolean confirmReload() {
    return HymnConfirmDialog.ask(reloadHymns, text, Question.RELOAD_ALL, "");
  }

  @Override
  public void showReloadFailed() {
    ReloadFailedDialog.show(dialog, text);
    reloadHymns.requestFocusInWindow();
  }

  @Override
  public void applyTheme(Theme theme) {
    Themes.apply(theme);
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
