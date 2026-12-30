package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.RecordingAuth;
import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.main.MainWindowViewModel;
import autoppt.app.run.ProgressViewModel;
import autoppt.app.run.RunFactory;
import autoppt.app.ui.UiText;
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
import autoppt.core.service.HymnRowState;
import autoppt.core.settings.UserSettings;
import autoppt.core.settings.UserSettings.Theme;
import autoppt.core.settings.UserSettings.WindowBounds;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.time.MonotonicClock;
import java.awt.Component;
import java.awt.Container;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The editors are as wide as the window leaves them and scroll only up and down, with no window.
 * Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 21.
 */
class EditorPanelWidthTest {

  private static final String TYPES =
      ConfigFiles.TYPES
          + "  - key: announcements\n    name: \"Announcements\"\n"
          + "    tag: \"autoppt:title-text 2\"\n    layoutKind: text-blocks\n"
          + "    editor: text-blocks\n    titleMaxLength: 50\n    titleSmallScale: 0.8\n"
          + "    numberedItems: false\n"
          + "  - key: catechism\n    name: \"Catechism\"\n"
          + "    tag: \"autoppt:title-text 4\"\n    layoutKind: text-blocks\n"
          + "    editor: catechism\n    titleMaxLength: 40\n    titleSmallScale: 0.8\n"
          + "  - key: spiritual-wisdom\n    name: \"Spiritual Wisdom\"\n"
          + "    tag: \"autoppt:title-text 2\"\n    layoutKind: quote\n"
          + "    editor: quote\n    titleMaxLength: 40\n    titleSmallScale: 1.0\n"
          + "  - key: hymn\n    name: \"Hymn\"\n    tag: \"autoppt:hymn-background\"\n"
          + "    layoutKind: hymn\n    editor: hymn\n    titleMaxLength: 50\n"
          + "    titleSmallScale: 0.8\n";

  /** Each type with a text box, and that box's name. */
  private static final Map<String, String> BOXES =
      Map.of(
          "announcements", "text.item1",
          "catechism", "catechism.body",
          "spiritual-wisdom", "quote.quote",
          "hymn", "hymn.lyrics");

  private static final String LONG = "word ".repeat(120).strip();

  @TempDir Path dir;

  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final FakeLibrarySync library = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private MainWindowViewModel model;

  /** The main window's view model, with the types above. */
  @BeforeEach
  void open() throws Exception {
    library.withFile(new LibraryFile(Configuration.SLIDE_TYPES, "b-width", 1, TYPES));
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
  }

  @Test
  void theEditorFollowsItsScrollPanesWidthAsItWidensAndThenNarrows() {
    BOXES.forEach(
        (type, name) -> {
          JScrollPane editor = shown(type);
          JTextArea box = (JTextArea) find(editor, name);
          Component content = editor.getViewport().getView();

          layOutAt(editor, 1000);
          assertThat(content.getWidth()).as(type).isEqualTo(editor.getViewport().getWidth());
          int wide = box.getWidth();

          layOutAt(editor, 450);
          assertThat(content.getWidth()).as(type).isEqualTo(editor.getViewport().getWidth());
          assertThat(box.getWidth()).as(type).isPositive().isLessThan(wide);
          assertThat(SwingUtilities.convertPoint(box, box.getWidth(), 0, content).x)
              .as(type)
              .isLessThanOrEqualTo(content.getWidth());
        });
  }

  @Test
  void noScrollPaneOfTheEditorsEverShowsAHorizontalScrollBar() {
    for (String type : BOXES.keySet()) {
      JScrollPane editor = shown(type);

      // The editor's own and at least one text box's.
      assertThat(scrollPanes(editor))
          .as(type)
          .hasSizeGreaterThanOrEqualTo(2)
          .allSatisfy(
              pane ->
                  assertThat(pane.getHorizontalScrollBarPolicy())
                      .isEqualTo(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER));
      assertThat(editor.getVerticalScrollBar().getUnitIncrement(1)).isEqualTo(16);
    }
  }

  // Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 22.
  @Test
  void theHymnMessagesWrapUnderTheButtonsWhenTheEditorIsNarrow() {
    model.add("hymn");
    RowId row = model.state().selected().orElseThrow();
    EditorView from = model.editor(row).orElseThrow();
    Hymn newer =
        new Hymn(
            "a",
            "Grace",
            "en",
            List.of(),
            List.of(new HymnBlock(List.of(LONG))),
            Optional.empty(),
            Optional.empty(),
            "sha2");
    EditorView all =
        new EditorView(
            from.row(),
            from.heading(),
            from.kind(),
            false,
            from.titleField(),
            from.titleMaxLength(),
            from.openingPassage(),
            from.numberedItems(),
            true,
            "",
            from.scheduleDateLine(),
            from.templateId(),
            Optional.of(
                new HymnRowState(true, false, true, Optional.of(newer), false, true, false)),
            true,
            LONG);
    EditorPanel panel = new EditorPanel(model, new UiText(), null, null, null, null);
    panel.show(Optional.of(all), "");
    JScrollPane editor = panel.component();
    Component content = editor.getViewport().getView();
    Component delete = find(editor, "hymn.delete");
    Component hint = find(editor, "hymn.deleteHint");
    layOutAt(editor, 1000);
    int oneLine = hint.getHeight();

    layOutAt(editor, 300);

    assertThat(hint.getHeight()).isGreaterThan(oneLine);
    int under = SwingUtilities.convertPoint(delete, 0, delete.getHeight(), content).y;
    for (String name :
        List.of("hymn.actionLine", "hymn.edited", "hymn.newer", "hymn.gone", "hymn.deleteHint")) {
      Component part = find(editor, name);
      assertThat(SwingUtilities.convertPoint(part, 0, 0, content).y)
          .as(name)
          .isGreaterThanOrEqualTo(under);
      assertThat(SwingUtilities.convertPoint(part, part.getWidth(), 0, content).x)
          .as(name)
          .isLessThanOrEqualTo(content.getWidth());
      under = SwingUtilities.convertPoint(part, 0, part.getHeight(), content).y;
    }
  }

  // Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 16.
  @Test
  void theHymnEditorsButtonsGoOnToMoreLinesWhenTheEditorIsNarrow() {
    JScrollPane editor = shown("hymn");

    layOutAt(editor, 1000);
    Component discard = find(editor, "hymn.discard");
    Component delete = find(editor, "hymn.delete");
    assertThat(delete.getY()).isEqualTo(discard.getY());

    layOutAt(editor, 300);
    Component content = editor.getViewport().getView();
    assertThat(delete.getY()).isGreaterThan(discard.getY() + discard.getHeight());
    for (String name :
        List.of("hymn.edited", "hymn.discard", "hymn.save", "hymn.delete", "hymn.lyrics")) {
      Component part = find(editor, name);
      assertThat(SwingUtilities.convertPoint(part, part.getWidth(), 0, content).x)
          .as(name)
          .isLessThanOrEqualTo(content.getWidth());
    }
    Component row = discard.getParent();
    assertThat(delete.getY() + delete.getHeight()).isLessThanOrEqualTo(row.getHeight());
  }

  // Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 1.
  @Test
  void theHymnDropDownNarrowsAndNewHymnStaysBesideIt() {
    library.withHymn(
        new Hymn(
            "long",
            LONG,
            "en",
            List.of(),
            List.of(new HymnBlock(List.of("La"))),
            Optional.empty(),
            Optional.empty(),
            "sha"));
    model.checkForUpdates();
    JScrollPane editor = shown("hymn");
    Component content = editor.getViewport().getView();
    Component drop = find(editor, "hymn.choose");
    Component add = find(editor, "hymn.new");
    int wide = 0;
    int button = 0;

    for (int width : List.of(1000, 450, 300)) {
      layOutAt(editor, width);

      assertThat(content.getWidth()).isEqualTo(editor.getViewport().getWidth());
      assertThat(add.getY()).isEqualTo(drop.getY());
      assertThat(add.getX()).isEqualTo(drop.getX() + drop.getWidth() + 8);
      assertThat(SwingUtilities.convertPoint(add, add.getWidth(), 0, content).x)
          .isLessThanOrEqualTo(content.getWidth());
      if (width == 1000) {
        wide = drop.getWidth();
        button = add.getWidth();
      } else {
        assertThat(drop.getWidth()).isPositive().isLessThan(wide);
        assertThat(add.getWidth()).isEqualTo(button);
      }
    }
  }

  /** The editor panel's scroll pane, showing a new row of the type with a long text. */
  private JScrollPane shown(String type) {
    model.add(type);
    RowId row = model.state().selected().orElseThrow();
    if (type.equals("announcements")) {
      model.setItems(row, List.of(LONG, "Lunch"));
    } else if (type.equals("hymn")) {
      // A new hymn, so the box, the mark and the buttons are on (U5 Step 16).
      model.addNewHymn(row, "Grace", LONG);
    } else {
      model.setText(row, LONG);
    }
    EditorPanel panel = new EditorPanel(model, new UiText(), null, null, null, null);
    panel.show(model.editor(row), "");
    return panel.component();
  }

  private static void layOutAt(JScrollPane scroll, int width) {
    scroll.setSize(width, 600);
    // Twice, since a wrapped text knows its height only once it has its width.
    for (int i = 0; i < 2; i++) {
      forget(scroll);
      layOut(scroll);
    }
  }

  /** With no window a change of size does not reach the sizes the layouts keep, so drop them. */
  private static void forget(Container container) {
    container.invalidate();
    for (Component child : container.getComponents()) {
      if (child instanceof Container next) {
        forget(next);
      }
    }
  }

  private static void layOut(Container container) {
    container.doLayout();
    for (Component child : container.getComponents()) {
      if (child instanceof Container next) {
        layOut(next);
      }
    }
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

  /** The scroll pane and every scroll pane inside it. */
  private static List<JScrollPane> scrollPanes(Container container) {
    List<JScrollPane> found = new ArrayList<>();
    if (container instanceof JScrollPane pane) {
      found.add(pane);
    }
    for (Component child : container.getComponents()) {
      if (child instanceof Container inner) {
        found.addAll(scrollPanes(inner));
      }
    }
    return found;
  }
}
