package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.RecordingAuth;
import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.main.MainWindowViewModel;
import autoppt.app.run.ProgressViewModel;
import autoppt.app.run.RunFactory;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.core.config.Configuration;
import autoppt.core.errors.ErrorModel;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.fakes.FakeGoogleSlides;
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
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.TemplateInfo;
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
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import javax.swing.Box;
import javax.swing.JScrollPane;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Every editor has the same vertical spacing, with no window: 12 px under the heading and between
 * field groups and lines, 4 px from a label to its field and from a field to its note or warning
 * line, and nothing for a hidden part. Added 2026-12-26, u4-service-builder code-generation, Step
 * 20 feedback 29. Written after the code.
 */
class EditorSpacingTest {

  private static final int WIDTH = 800;
  private static final String WARNING = "\u26a0 Check this";

  /** One type for each editor; the bible passage is ConfigFiles' own. */
  private static final String TYPES =
      ConfigFiles.TYPES
          + editorType("call-to-worship", "reference-passage", "reference-passage")
          + editorType("sermon", "sermon", "sermon")
          + editorType("announcements", "text-blocks", "text-blocks")
          + editorType("catechism", "text-blocks", "catechism")
          + editorType("spiritual-wisdom", "quote", "quote")
          + editorType("worship-header", "header", "header")
          + editorType("next-week-schedule", "schedule", "schedule")
          + editorType("chinese-monthly-scripture", "title-only", "title-only")
          + editorType("hymn", "hymn", "hymn")
          + editorType("doxology", "static", "null");

  /** Three roles, so the schedule's grid has two lines. */
  private static final List<ScheduleRole> ROLES =
      List.of(
          new ScheduleRole("Leader", "{Leader}"),
          new ScheduleRole("Pianist", "{Pianist}"),
          new ScheduleRole("Usher", "{Usher}"));

  @TempDir Path dir;

  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final FakeLibrarySync library = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private final FakeGoogleSlides slides =
      new FakeGoogleSlides(new TemplateInfo("t1", List.of(), ROLES, List.of()));
  private ConnectionMonitor monitor;
  private MainWindowViewModel model;

  private static String editorType(String key, String layoutKind, String editor) {
    return "  - key: "
        + key
        + "\n    name: \""
        + key
        + "\"\n    tag: \"autoppt:title-text 2\"\n    layoutKind: "
        + layoutKind
        + "\n    editor: "
        + editor
        + "\n    titleMaxLength: 50\n    titleSmallScale: 0.8\n";
  }

  /** The main window's view model, with the types above and one hymn. */
  @BeforeEach
  void open() throws Exception {
    library.withFile(new LibraryFile(Configuration.SLIDE_TYPES, "b-spacing", 1, TYPES));
    library.withHymn(
        new Hymn(
            "a",
            "Amazing Grace",
            "en",
            List.of(),
            List.of(new HymnBlock(List.of("Amazing Grace"))),
            Optional.empty(),
            Optional.empty(),
            "sha"));
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    monitor =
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

  /** With no warning: the hidden warning line, where an editor has one, adds nothing. */
  @Test
  void everyEditorSpacesItsPartsByTheSameScale() {
    // Heading; Title label, field, note; Passage label, field.
    assertGaps("bible-passage", "", 12, 4, 4, 12, 4);
    // Heading; Passage label, field, note.
    assertGaps("call-to-worship", "", 12, 4, 4);
    // Heading; Title; Speaker; Passage label, field, note.
    assertGaps("sermon", "", 12, 4, 12, 4, 12, 4, 4);
    // Heading; Title label, field, note; Body label, box.
    assertGaps("catechism", "", 12, 4, 4, 12, 4);
    // Heading; Title label, field, note; Quote label, box; Source label, field, note.
    assertGaps("spiritual-wisdom", "", 12, 4, 4, 12, 4, 12, 4, 4);
    // Heading; Title label, field, note; the line about the date.
    assertGaps("worship-header", "", 12, 4, 4, 12);
    // Heading; date line; role fields, note.
    assertGaps("next-week-schedule", "", 12, 12, 4);
    // Heading; Title label, field, note; the line of text.
    assertGaps("chinese-monthly-scripture", "", 12, 4, 4, 12);
    // Heading; "Choose a hymn" label, field; Lyrics label, box, hint; the buttons (Changed
    // 2026-12-30, u5-hymns-and-sharing code-generation, Step 16). The messages under the buttons
    // are hidden and add nothing (Changed 2026-12-30, Step 22).
    assertGaps("hymn", "", 12, 4, 12, 4, 4, 12);
    // Heading; the line of text.
    assertGaps("doxology", "", 12);
  }

  // Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31: every editor's
  // warning is under the heading.
  @Test
  void aWarningLineIsALineOfItsOwnUnderTheHeading() {
    assertGaps("bible-passage", WARNING, 12, 12, 4, 4, 12, 4);
    assertGaps("call-to-worship", WARNING, 12, 12, 4, 4);
    assertGaps("sermon", WARNING, 12, 12, 4, 12, 4, 12, 4, 4);
    assertGaps("catechism", WARNING, 12, 12, 4, 4, 12, 4);
    assertGaps("spiritual-wisdom", WARNING, 12, 12, 4, 4, 12, 4, 12, 4, 4);
    assertGaps("worship-header", WARNING, 12, 12, 4, 4, 12);
    assertGaps("next-week-schedule", WARNING, 12, 12, 12, 4);
    assertGaps("chinese-monthly-scripture", WARNING, 12, 12, 4, 4, 12);
    assertGaps("hymn", WARNING, 12, 12, 4, 12, 4, 4, 12);
    assertGaps("doxology", WARNING, 12, 12);
  }

  // Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31.
  @Test
  void theWarningLineIsTheFirstPartUnderTheHeadingInEveryEditor() {
    for (String type :
        List.of(
            "bible-passage",
            "call-to-worship",
            "sermon",
            "announcements",
            "catechism",
            "spiritual-wisdom",
            "worship-header",
            "next-week-schedule",
            "chinese-monthly-scripture",
            "hymn",
            "doxology")) {
      List<Component> parts = visibleParts(column(shown(view(added(type), false, false, WARNING))));

      assertThat(parts.get(0).getName()).as(type).isEqualTo("editor.heading");
      assertThat(parts.get(1)).as(type).isInstanceOf(StatusLine.class);
      assertThat(find((Container) parts.get(1), "editor.warning")).as(type).isNotNull();
    }
  }

  @Test
  void theItemsAndTheButtonRowAreGroupsAndNoItemsAddNoSpace() {
    RowId row = added("announcements");
    model.setItems(row, List.of("One", "Two"));
    JScrollPane editor = shown(view(row, false, false, ""));
    Container column = column(editor);

    // Heading; Title label, field, note; the items; the buttons, note.
    assertThat(gaps(column)).containsExactly(12, 4, 4, 12, 12, 4);
    Container items = find(editor, "text.item1").getParent().getParent().getParent().getParent();
    assertThat(gaps(items)).containsExactly(12);

    model.setItems(row, List.of());

    assertThat(gaps(column(shown(view(row, false, false, ""))))).containsExactly(12, 4, 4, 12, 4);
  }

  // Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22: the note is under the
  // buttons.
  @Test
  void theGoneHymnNoteIsFourUnderTheButtons() {
    RowId row = added("hymn");

    Container column = column(shown(view(row, false, true, "")));

    assertThat(gaps(column)).containsExactly(12, 4, 12, 4, 4, 12, 4);
    List<Component> parts = visibleParts(column);
    assertThat(parts.get(parts.size() - 1).getName()).isEqualTo("hymn.gone");
  }

  // Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 22.
  @Test
  void theHymnMessagesShownTogetherAreFourApartUnderTheButtons() {
    EditorView from = view(added("hymn"), false, true, "");
    Hymn newer =
        new Hymn(
            "a",
            "Amazing Grace",
            "en",
            List.of(),
            List.of(new HymnBlock(List.of("Their words"))),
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
            "\u2714 Saved for everyone.");

    // Heading; "Choose a hymn" label, field; Lyrics label, box, hint; the newer version's label,
    // box and button; the buttons and the five messages.
    assertThat(gaps(column(shown(all))))
        .containsExactly(12, 4, 12, 4, 4, 12, 4, 4, 12, 4, 4, 4, 4, 4);
  }

  @Test
  void theGoneTypeNoteAndItsButtonAreLines() {
    RowId row = added("doxology");

    assertThat(gaps(column(shown(view(row, true, false, ""))))).containsExactly(12, 12);
  }

  @Test
  void theScheduleRolesLinesAreAGroupApart() {
    JScrollPane editor = shown(view(added("next-week-schedule"), false, false, ""));

    Component first = find(editor, "schedule.role.{Leader}");
    Component under = find(editor, "schedule.role.{Usher}");

    assertThat(under.getY() - first.getY() - first.getHeight()).isEqualTo(12);
  }

  @Test
  void aTextBoxsWarningLineIsFourUnderTheBox() {
    JScrollPane editor = shown(view(added("catechism"), false, false, ""));
    StatusLine warning = (StatusLine) find(editor, "catechism.body.warning").getParent();
    Component box = find(editor, "catechism.body").getParent().getParent();

    warning.show(WARNING);
    layOutAt(editor);

    assertThat(warning.getY() - box.getY() - box.getHeight()).isEqualTo(4);
  }

  private void assertGaps(String type, String warning, Integer... expected) {
    Container column = column(shown(view(added(type), false, false, warning)));

    assertThat(gaps(column)).as(type).containsExactly(expected);
  }

  private RowId added(String type) {
    model.add(type);
    return model.state().selected().orElseThrow();
  }

  /** The row's view as the view model gives it, with these states in its place. */
  private EditorView view(RowId row, boolean typeGone, boolean hymnGone, String warning) {
    EditorView from = model.editor(row).orElseThrow();
    return new EditorView(
        from.row(),
        from.heading(),
        from.kind(),
        typeGone,
        from.titleField(),
        from.titleMaxLength(),
        from.openingPassage(),
        from.numberedItems(),
        hymnGone,
        warning,
        from.scheduleDateLine(),
        from.templateId(),
        from.hymnState(),
        from.lyricsEditable(),
        from.actionLine());
  }

  /** The editor panel's scroll pane showing the view, laid out. */
  private JScrollPane shown(EditorView view) {
    ScheduleRolesViewModel roles = new ScheduleRolesViewModel(work, slides, monitor, new UiText());
    EditorPanel panel = new EditorPanel(model, new UiText(), roles, null, null, null);
    panel.show(Optional.of(view), "");
    layOutAt(panel.component());
    return panel.component();
  }

  /** The editor's column, which holds its heading. */
  private static Container column(JScrollPane editor) {
    return find(editor, "editor.heading").getParent();
  }

  /** A column's visible parts, top down, without the space between them. */
  private static List<Component> visibleParts(Container column) {
    return Arrays.stream(column.getComponents())
        .filter(part -> part.isVisible() && !(part instanceof Box.Filler))
        .toList();
  }

  /** The space between each visible part of a column and the one under it, top down. */
  private static List<Integer> gaps(Container column) {
    List<Component> parts = visibleParts(column);
    List<Integer> gaps = new ArrayList<>();
    for (int i = 1; i < parts.size(); i++) {
      Component above = parts.get(i - 1);
      gaps.add(parts.get(i).getY() - above.getY() - above.getHeight());
    }
    return gaps;
  }

  private static void layOutAt(JScrollPane scroll) {
    scroll.setSize(WIDTH, 600);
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
}
