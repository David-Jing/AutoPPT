package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.RecordingAuth;
import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.main.MainWindowViewModel;
import autoppt.app.run.ProgressViewModel;
import autoppt.app.run.RunFactory;
import autoppt.app.ui.UiText;
import autoppt.app.ui.UndoKeys;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.core.config.Configuration;
import autoppt.core.errors.ErrorModel;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.fakes.FakeHymnStore;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.fakes.FakeServiceStore;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.hymns.ShareHymn;
import autoppt.core.log.Redactor;
import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.RowId;
import autoppt.core.settings.UserSettings;
import autoppt.core.settings.UserSettings.Theme;
import autoppt.core.settings.UserSettings.WindowBounds;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.time.MonotonicClock;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.ActionEvent;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.swing.Action;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The hymn picker against the fakes, with no window. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 review fixes; written before the code.
 */
class HymnPickerTest {

  private static final String HYMN_TYPES =
      ConfigFiles.TYPES
          + "  - key: hymn\n    name: \"Hymn\"\n    tag: \"autoppt:hymn-background\"\n"
          + "    layoutKind: hymn\n    editor: hymn\n    titleMaxLength: 50\n"
          + "    titleSmallScale: 0.8\n";

  @TempDir Path dir;

  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final FakeLibrarySync library = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private MainWindowViewModel model;
  private RowId row;

  private static Hymn hymn(String id, String title) {
    return new Hymn(
        id,
        title,
        "en",
        List.of(),
        List.of(new HymnBlock(List.of(title))),
        Optional.empty(),
        Optional.empty(),
        "sha");
  }

  /** The main window's view model with a selected hymn row. */
  private void open() throws Exception {
    library.withFile(new LibraryFile(Configuration.SLIDE_TYPES, "b-hymn", 1, HYMN_TYPES));
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    ConnectionMonitor monitor =
        new ConnectionMonitor(new FakeConnectivityProbe(), work, duration -> {}, System::nanoTime);
    RunFactory runs =
        snapshot -> {
          throw new AssertionError("no run is made in these tests");
        };
    model =
        new MainWindowViewModel(
            work,
            new FakeServiceStore(),
            new UserSettings(location, files),
            library,
            new Configuration(library),
            new FakeBibleSource(),
            monitor,
            runs,
            new RecordingAuth(new FakeGoogleAuth()),
            new ShareHymn(new FakeHymnStore(), library, MonotonicClock.system()),
            new ErrorModel("1.0.0", new Redactor()),
            new UiText());
    model.open(
        new MainWindowViewModel.Listener() {
          @Override
          public void changed(MainWindowViewModel.State state) {}

          @Override
          public void showError(ErrorModel.Problem problem, String supportText) {}

          @Override
          public void openProgress(ProgressViewModel progress) {}

          @Override
          public void openLink(URI link) {}

          @Override
          public void openSignInAgain() {}

          @Override
          public void place(Theme theme, Optional<WindowBounds> bounds) {}

          @Override
          public void showServiceRecovered(String line) {}

          @Override
          public void showHymnProblem(MainWindowViewModel.HymnProblem problem) {}
        },
        new Configuration(library).load(),
        Optional.empty());
    model.add("hymn");
    row = model.state().selected().orElseThrow();
  }

  private HymnPicker picker() {
    return new HymnPicker(model, new UiText(), model.editor(row).orElseThrow());
  }

  private static Component find(Container container, String name) {
    for (Component child : container.getComponents()) {
      if (name.equals(child.getName())) {
        return child;
      }
      if (child instanceof Container inner) {
        Component deeper = find(inner, name);
        if (deeper != null) {
          return deeper;
        }
      }
    }
    return null;
  }

  private static JComboBox<?> combo(HymnPicker picker) {
    return (JComboBox<?>) find(picker.component(), "hymn.choose");
  }

  private static JTextField search(JComboBox<?> combo) {
    return (JTextField) combo.getEditor().getEditorComponent();
  }

  private static List<String> titles(JComboBox<?> combo) {
    List<String> titles = new ArrayList<>();
    for (int i = 0; i < combo.getItemCount(); i++) {
      titles.add(combo.getItemAt(i).toString());
    }
    return titles;
  }

  /** Whether the note and everything holding it, up to the picker's panel, is visible. */
  private static boolean noHymnsShown(HymnPicker picker) {
    Component note = find(picker.component(), "hymn.none");
    for (Component at = note; at != null && at != picker.component(); at = at.getParent()) {
      if (!at.isVisible()) {
        return false;
      }
    }
    return note != null;
  }

  @Test
  void theNewSearchFieldOfAThemeSwitchKeepsTheTitleTheSearchAndItsUndo() throws Exception {
    library.withHymn(hymn("a", "Amazing Grace")).withHymn(hymn("b", "Blessed Assurance"));
    open();
    model.chooseHymn(row, hymn("a", "Amazing Grace"));
    HymnPicker picker = picker();
    JComboBox<?> combo = combo(picker);
    JTextField before = search(combo);

    // As a theme switch does.
    combo.updateUI();

    JTextField typed = search(combo);
    assertThat(typed).isNotSameAs(before);
    assertThat(typed.getName()).isEqualTo("hymn.search");
    assertThat(typed.getText()).isEqualTo("Amazing Grace");

    SwingUtilities.invokeAndWait(() -> typed.setText("Bless"));
    SwingUtilities.invokeAndWait(() -> {});
    assertThat(titles(combo)).containsExactly("Blessed Assurance");

    Object name = typed.getInputMap(JComponent.WHEN_FOCUSED).get(UndoKeys.platform().undo());
    assertThat(name).isEqualTo("autoppt.undo");
    Action undo = typed.getActionMap().get(name);
    assertThat(undo.isEnabled()).isTrue();
    SwingUtilities.invokeAndWait(() -> undo.actionPerformed(new ActionEvent(typed, 0, "")));
    // The search the undo starts runs on the Swing thread, so the text is read there once it is
    // done; read from the test's thread while it runs, the field can return no text (Changed
    // 2026-12-26, u4-service-builder code-generation, Step 20 feedback 21).
    SwingUtilities.invokeAndWait(() -> {});
    String[] text = new String[1];
    SwingUtilities.invokeAndWait(() -> text[0] = typed.getText());
    assertThat(text[0]).isEqualTo("Amazing Grace");
  }

  @Test
  void hymnsThatArriveFillTheListAndTakeAwayTheNoHymnsNote() throws Exception {
    open();
    HymnPicker picker = picker();
    JComboBox<?> combo = combo(picker);
    assertThat(titles(combo)).isEmpty();
    assertThat(noHymnsShown(picker)).isTrue();

    library.withHymn(hymn("a", "Amazing Grace"));
    model.checkForUpdates();
    picker.update(model.editor(row).orElseThrow());

    assertThat(titles(combo)).containsExactly("Amazing Grace");
    assertThat(noHymnsShown(picker)).isFalse();
  }
}
