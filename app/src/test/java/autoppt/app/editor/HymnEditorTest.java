package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.RecordingAuth;
import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.main.MainWindowViewModel;
import autoppt.app.run.ProgressViewModel;
import autoppt.app.run.RunFactory;
import autoppt.app.ui.Contrast;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.Themes;
import autoppt.app.ui.UiText;
import autoppt.app.ui.UndoKeys;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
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
import autoppt.core.hymns.ShareKind;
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
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.KeyboardFocusManager;
import java.awt.event.ActionEvent;
import java.awt.image.BufferedImage;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import javax.swing.Action;
import javax.swing.Box;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicComboBoxUI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The hymn editor against the fakes, with no window. Added 2026-12-30, u5-hymns-and-sharing
 * code-generation, Step 16; written after the code. The theme switch and the arriving hymns are
 * U4's picker tests, moved here.
 */
class HymnEditorTest {

  private static final String HYMN_TYPES =
      ConfigFiles.TYPES
          + "  - key: hymn\n    name: \"Hymn\"\n    tag: \"autoppt:hymn-background\"\n"
          + "    layoutKind: hymn\n    editor: hymn\n    titleMaxLength: 50\n"
          + "    titleSmallScale: 0.8\n";

  private static final String WARNING = "Type the lyrics.";

  @TempDir Path dir;

  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final FakeLibrarySync library = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private final FakeHymnStore store = new FakeHymnStore().withHymn("a", "sha");

  /** Answers the editor's questions and keeps what was asked. */
  private static final class Answers implements HymnAsker {
    private final List<String> asked = new ArrayList<>();
    private boolean yes = true;
    private Optional<NewHymn> typed = Optional.empty();

    @Override
    public boolean confirm(Component opener, Question question, String title) {
      asked.add(question + " " + title);
      return yes;
    }

    @Override
    public Optional<NewHymn> newHymn(Component opener, OptionalInt titleMost) {
      asked.add("NEW " + titleMost.orElse(0));
      return typed;
    }
  }

  private final Answers answers = new Answers();
  private MainWindowViewModel model;
  private RowId row;
  private HymnEditor editor;

  private static Hymn hymn(String id, String title, String sha, String... lines) {
    return new Hymn(
        id,
        title,
        "en",
        List.of(),
        List.of(new HymnBlock(List.of(lines))),
        Optional.empty(),
        Optional.empty(),
        sha);
  }

  private static Hymn grace() {
    return hymn("a", "Amazing Grace", "sha", "Amazing grace", "How sweet the sound");
  }

  private static Hymn assurance() {
    return hymn("b", "Blessed Assurance", "sha-b", "Blessed assurance");
  }

  /** The main window's view model with a selected hymn row, whose editor follows it. */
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
            new ShareHymn(store, library, MonotonicClock.system()),
            new ErrorModel("1.0.0", new Redactor()),
            new UiText());
    model.open(
        new MainWindowViewModel.Listener() {
          @Override
          public void changed(MainWindowViewModel.State state) {
            refresh();
          }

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
    editor = new HymnEditor(model, new UiText(), answers, model.editor(row).orElseThrow());
  }

  /** As the window does on a change: the editor shows the row as it is now. */
  private void refresh() {
    if (editor != null) {
      model.editor(row).ifPresent(editor::update);
    }
  }

  private void openWithGrace() throws Exception {
    library.withHymn(grace()).withHymn(assurance());
    open();
    model.chooseHymn(row, grace());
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

  private <T extends Component> T part(Class<T> kind, String name) {
    return kind.cast(find(editor.component(), name));
  }

  /** Whether the part and everything holding it, up to the editor's panel, is visible. */
  private boolean shown(String name) {
    Component part = find(editor.component(), name);
    for (Component at = part; at != null && at != editor.component(); at = at.getParent()) {
      if (!at.isVisible()) {
        return false;
      }
    }
    return part != null;
  }

  private JTextArea lyrics() {
    return part(JTextArea.class, "hymn.lyrics");
  }

  private JButton button(String name) {
    return part(JButton.class, name);
  }

  private JComboBox<?> combo() {
    return part(JComboBox.class, "hymn.choose");
  }

  private static JTextField search(JComboBox<?> combo) {
    return (JTextField) combo.getEditor().getEditorComponent();
  }

  private List<String> entries() {
    List<String> entries = new ArrayList<>();
    for (int i = 0; i < combo().getItemCount(); i++) {
      entries.add(combo().getItemAt(i).toString());
    }
    return entries;
  }

  /** Picks the entry in the drop-down, and waits for what runs after the pick. */
  private void pick(String entry) throws Exception {
    SwingUtilities.invokeAndWait(() -> combo().setSelectedIndex(entries().indexOf(entry)));
    SwingUtilities.invokeAndWait(() -> {});
  }

  /** Presses New hymn on the Swing thread, and waits for what runs after it. */
  private void pressNewHymn() throws Exception {
    SwingUtilities.invokeAndWait(() -> button("hymn.new").doClick(0));
    SwingUtilities.invokeAndWait(() -> {});
  }

  /** Which of Discard, Save and Delete are on. */
  private List<Boolean> buttons() {
    return List.of(
        button("hymn.discard").isEnabled(),
        button("hymn.save").isEnabled(),
        button("hymn.delete").isEnabled());
  }

  private String words(String name) {
    return part(JTextArea.class, name).getText();
  }

  /** The icon at the left of a status line's words. */
  private Icon icon(String name) {
    Container line = find(editor.component(), name).getParent();
    return ((JLabel) ((BorderLayout) line.getLayout()).getLayoutComponent(BorderLayout.WEST))
        .getIcon();
  }

  /** What a screen reader hears for a status line. */
  private String spoken(String name) {
    return find(editor.component(), name).getParent().getAccessibleContext().getAccessibleName();
  }

  /**
   * The names of what is under the hymn buttons, top down, whether shown or not. A status line is
   * named by its words' component.
   */
  private List<String> underTheButtons() {
    Container column = find(editor.component(), "editor.heading").getParent();
    Component row = find(editor.component(), "hymn.discard").getParent();
    List<Component> parts =
        Arrays.stream(column.getComponents())
            .filter(part -> !(part instanceof Box.Filler))
            .toList();
    return parts.subList(parts.indexOf(row) + 1, parts.size()).stream()
        .map(
            part ->
                part instanceof StatusLine line
                    ? ((BorderLayout) line.getLayout())
                        .getLayoutComponent(BorderLayout.CENTER)
                        .getName()
                    : part.getName())
        .toList();
  }

  // Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 22.
  @Test
  void everyHymnMessageIsUnderTheButtonsInOneOrder() throws Exception {
    openWithGrace();

    assertThat(underTheButtons())
        .containsExactly(
            "hymn.actionLine", "hymn.edited", "hymn.newer", "hymn.gone", "hymn.deleteHint");
  }

  @Test
  void aRowWithNoHymnThenASharedOneThenOneWithNothingToShow() throws Exception {
    library.withHymn(grace()).withHymn(assurance());
    open();

    assertThat(words("editor.warning")).isEqualTo("Choose a hymn");
    assertThat(lyrics().getText()).isEmpty();
    assertThat(lyrics().isEnabled()).isFalse();
    assertThat(buttons()).containsExactly(false, false, false);
    assertThat(shown("hymn.edited")).isFalse();
    assertThat(shown("hymn.newerLyrics")).isFalse();
    assertThat(entries()).containsExactly("Amazing Grace", "Blessed Assurance");

    model.chooseHymn(row, grace());

    assertThat(search(combo()).getText()).isEqualTo("Amazing Grace");
    assertThat(lyrics().getText()).isEqualTo("Amazing grace\nHow sweet the sound");
    assertThat(lyrics().isEnabled()).isTrue();
    assertThat(shown("hymn.edited")).isFalse();
    assertThat(buttons()).containsExactly(false, false, true);
    assertThat(words("hymn.lyricsHint")).isEqualTo("Leave a blank line between parts.");

    lyrics().setText("  \n ");

    assertThat(words("editor.warning")).isEqualTo(WARNING);
    assertThat(buttons()).containsExactly(true, false, true);
  }

  @Test
  void anEditShowsTheMarkAndTypingItBackLeavesTheBoxAsTyped() throws Exception {
    openWithGrace();

    lyrics().append("!");

    assertThat(shown("hymn.edited")).isTrue();
    assertThat(words("hymn.edited")).isEqualTo("Not saved for everyone yet");
    assertThat(icon("hymn.edited")).isNotNull();
    // The dot is for the eye: a screen reader does not hear the sign-in status's word for it.
    assertThat(spoken("hymn.edited")).isEqualTo("Not saved for everyone yet");
    assertThat(shown("hymn.newer")).isFalse();
    assertThat(buttons()).containsExactly(true, true, true);

    // The same blocks as the shared version, but not the same text.
    String back = "\nAmazing grace \nHow sweet the sound\n\n";
    lyrics().setText(back);
    lyrics().setCaretPosition(3);
    refresh();

    assertThat(shown("hymn.edited")).isFalse();
    assertThat(buttons()).containsExactly(false, false, true);
    assertThat(lyrics().getText()).isEqualTo(back);
    assertThat(lyrics().getCaretPosition()).isEqualTo(3);
  }

  @Test
  void aNewerVersionShowsUnderTheEditUntilMyTextIsUsedOnIt() throws Exception {
    openWithGrace();
    lyrics().setText("My words");
    library.recordDeleted("hymns/a.md");
    library.withHymn(hymn("a", "Amazing Grace", "sha2", "Their words"));

    model.checkForUpdates();

    assertThat(shown("hymn.newer")).isTrue();
    assertThat(words("hymn.newer")).isEqualTo("A newer shared version is available");
    assertThat(spoken("hymn.newer")).isEqualTo("Warning A newer shared version is available");
    assertThat(lyrics().getText()).isEqualTo("My words");
    assertThat(words("hymn.newerLyrics")).isEqualTo("Their words");
    assertThat(part(JTextArea.class, "hymn.newerLyrics").isEditable()).isFalse();
    assertThat(shown("hymn.useMyTextOnNewer")).isTrue();
    assertThat(words("hymn.deleteHint"))
        .isEqualTo(
            "To delete this hymn, first choose Use my text on the newer version or Discard my"
                + " changes.");
    assertThat(buttons()).containsExactly(true, true, false);

    button("hymn.useMyTextOnNewer").doClick(0);

    assertThat(shown("hymn.newer")).isFalse();
    assertThat(shown("hymn.newerLyrics")).isFalse();
    assertThat(shown("hymn.deleteHint")).isFalse();
    assertThat(lyrics().getText()).isEqualTo("My words");
    assertThat(buttons()).containsExactly(true, true, true);
  }

  @Test
  void aNewHymnAsksThenIsAddedForEveryoneAndCanBeDeleted() throws Exception {
    library.withHymn(assurance());
    library.onWritten(hymn("love-incarnate", "Love Incarnate", "sha1", "Love divine"));
    open();
    answers.typed = Optional.of(new HymnAsker.NewHymn("Love Incarnate", "Love divine"));

    pressNewHymn();

    assertThat(answers.asked).containsExactly("NEW 50");
    assertThat(search(combo()).getText()).isEqualTo("Love Incarnate");
    assertThat(lyrics().getText()).isEqualTo("Love divine");
    assertThat(shown("hymn.edited")).isTrue();
    assertThat(buttons()).containsExactly(true, true, false);

    button("hymn.save").doClick(0);

    assertThat(answers.asked).endsWith("SAVE Love Incarnate");
    assertThat(store.calls()).extracting(FakeHymnStore.Call::kind).containsExactly("create");
    assertThat(words("hymn.actionLine")).isEqualTo("Saved for everyone.");
    assertThat(shown("hymn.edited")).isFalse();

    button("hymn.delete").doClick(0);

    assertThat(answers.asked).endsWith("DELETE Love Incarnate");
    assertThat(shown("hymn.gone")).isTrue();
  }

  @Test
  void eachButtonActsOnlyWhenItsQuestionIsConfirmed() throws Exception {
    openWithGrace();
    lyrics().setText("My words");
    answers.yes = false;

    button("hymn.discard").doClick(0);
    button("hymn.save").doClick(0);
    button("hymn.delete").doClick(0);

    assertThat(answers.asked)
        .containsExactly(
            "DISCARD_EDIT Amazing Grace", "SAVE Amazing Grace", "DELETE Amazing Grace");
    assertThat(store.calls()).isEmpty();
    assertThat(lyrics().getText()).isEqualTo("My words");

    answers.yes = true;
    button("hymn.discard").doClick(0);

    assertThat(lyrics().getText()).isEqualTo("Amazing grace\nHow sweet the sound");
    assertThat(shown("hymn.edited")).isFalse();

    model.addNewHymn(row, "Mine", "La");
    button("hymn.discard").doClick(0);

    assertThat(answers.asked).endsWith("DISCARD_NEW Mine");
    assertThat(lyrics().getText()).isEmpty();
  }

  @Test
  void anotherHymnOrNewHymnOverAnEditAsksFirstAndCancelKeepsTheRow() throws Exception {
    openWithGrace();
    lyrics().setText("My words");
    answers.yes = false;

    pick("Blessed Assurance");
    pressNewHymn();

    assertThat(answers.asked)
        .containsExactly("CHOOSE_ANOTHER Amazing Grace", "CHOOSE_ANOTHER Amazing Grace");
    assertThat(search(combo()).getText()).isEqualTo("Amazing Grace");
    assertThat(lyrics().getText()).isEqualTo("My words");
    assertThat(entries()).containsExactly("Amazing Grace", "Blessed Assurance");

    answers.yes = true;
    pressNewHymn();

    // The question, then the dialog, which is cancelled here.
    assertThat(answers.asked).endsWith("CHOOSE_ANOTHER Amazing Grace", "NEW 50");
    assertThat(lyrics().getText()).isEqualTo("My words");

    pick("Blessed Assurance");

    assertThat(search(combo()).getText()).isEqualTo("Blessed Assurance");
    assertThat(lyrics().getText()).isEqualTo("Blessed assurance");
    assertThat(shown("hymn.edited")).isFalse();
  }

  /**
   * A drop-down UI whose list counts as open with no window, so the arrow keys' moves can be made
   * in a headless test.
   */
  private static final class OpenList extends BasicComboBoxUI {
    private boolean open;

    @Override
    public boolean isPopupVisible(JComboBox<?> box) {
      return open;
    }

    @Override
    public void setPopupVisible(JComboBox<?> box, boolean visible) {
      open = visible;
    }

    /** What the Down arrow does in the open list. */
    void down() {
      selectNextPossibleValue();
    }

    /** What the Up arrow does in the open list. */
    void up() {
      selectPreviousPossibleValue();
    }

    int highlighted() {
      return popup.getList().getSelectedIndex();
    }
  }

  @Test
  void theArrowKeysOnlyMoveTheHighlightAndEnterPicksOnce() throws Exception {
    openWithGrace();
    lyrics().setText("My words");
    OpenList list = new OpenList();
    SwingUtilities.invokeAndWait(
        () -> {
          combo().setUI(list);
          list.open = true;
        });

    // Down to the last hymn, and once more.
    SwingUtilities.invokeAndWait(
        () -> {
          list.down();
          list.down();
          list.down();
        });
    SwingUtilities.invokeAndWait(() -> {});

    assertThat(list.highlighted()).isEqualTo(1);
    assertThat(answers.asked).isEmpty();
    assertThat(lyrics().getText()).isEqualTo("My words");

    // Enter in the search field.
    SwingUtilities.invokeAndWait(() -> search(combo()).postActionEvent());
    SwingUtilities.invokeAndWait(() -> {});

    assertThat(answers.asked).containsExactly("CHOOSE_ANOTHER Amazing Grace");
    assertThat(lyrics().getText()).isEqualTo("Blessed assurance");
    assertThat(list.open).isFalse();
  }

  @Test
  void aHymnGoneFromTheLibraryCanStillBeTypedInButNotSavedOrDeleted() throws Exception {
    openWithGrace();
    library.recordDeleted("hymns/a.md");

    model.checkForUpdates();

    assertThat(shown("hymn.gone")).isTrue();
    assertThat(lyrics().isEnabled()).isTrue();
    assertThat(buttons()).containsExactly(false, false, false);

    lyrics().setText("Kept here");

    assertThat(shown("hymn.gone")).isTrue();
    assertThat(shown("hymn.edited")).isTrue();
    assertThat(shown("hymn.newer")).isFalse();
    assertThat(buttons()).containsExactly(true, false, false);
    assertThat(editor.afterProblem(ShareKind.DELETE)).isSameAs(lyrics());
  }

  @Test
  void whileASaveRunsTheBoxAndTheButtonsAreOff() throws Exception {
    library.onWritten(hymn("a", "Amazing Grace", "sha1", "My words"));
    openWithGrace();
    lyrics().setText("My words");
    assertThat(editor.afterProblem(ShareKind.SAVE)).isSameAs(button("hymn.save"));
    work.hold(TaskKind.HYMN_SHARE);

    button("hymn.save").doClick(0);

    assertThat(words("hymn.actionLine")).isEqualTo("Saving for everyone\u2026");
    assertThat(lyrics().isEnabled()).isFalse();
    assertThat(buttons()).containsExactly(false, false, false);
    // Another hymn can be picked while a save runs, so New hymn stays on as the drop-down does.
    assertThat(combo().isEnabled()).isTrue();
    assertThat(button("hymn.new").isEnabled()).isTrue();
    assertThat(editor.afterProblem(ShareKind.SAVE)).isSameAs(lyrics());

    work.runHeld(TaskKind.HYMN_SHARE);

    assertThat(words("hymn.actionLine")).isEqualTo("Saved for everyone.");
    assertThat(lyrics().isEnabled()).isTrue();
    assertThat(lyrics().getText()).isEqualTo("My words");
    assertThat(buttons()).containsExactly(false, false, true);
  }

  @Test
  void tabMovesTheFocusInBothBoxes() throws Exception {
    openWithGrace();

    for (String name : List.of("hymn.lyrics", "hymn.newerLyrics")) {
      assertThat(
              part(JTextArea.class, name)
                  .getFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS))
          .as(name)
          .contains(KeyStroke.getKeyStroke("pressed TAB"));
    }
  }

  @Test
  void theNewSearchFieldOfAThemeSwitchKeepsTheTitleTheSearchAndItsUndo() throws Exception {
    openWithGrace();
    JTextField before = search(combo());

    // As a theme switch does.
    combo().updateUI();

    JTextField typed = search(combo());
    assertThat(typed).isNotSameAs(before);
    assertThat(typed.getName()).isEqualTo("hymn.search");
    assertThat(typed.getText()).isEqualTo("Amazing Grace");

    SwingUtilities.invokeAndWait(() -> typed.setText("Bless"));
    SwingUtilities.invokeAndWait(() -> {});
    assertThat(entries()).containsExactly("Blessed Assurance");

    Object name = typed.getInputMap(JComponent.WHEN_FOCUSED).get(UndoKeys.platform().undo());
    assertThat(name).isEqualTo("autoppt.undo");
    Action undo = typed.getActionMap().get(name);
    assertThat(undo.isEnabled()).isTrue();
    SwingUtilities.invokeAndWait(() -> undo.actionPerformed(new ActionEvent(typed, 0, "")));
    // The search the undo starts runs on the Swing thread, so the text is read there once it is
    // done.
    SwingUtilities.invokeAndWait(() -> {});
    String[] text = new String[1];
    SwingUtilities.invokeAndWait(() -> text[0] = typed.getText());
    assertThat(text[0]).isEqualTo("Amazing Grace");
  }

  @Test
  void openingTheListAfterAPickShowsEveryHymnUntilTheUserTypes() throws Exception {
    openWithGrace();
    JTextField typed = search(combo());
    SwingUtilities.invokeAndWait(() -> typed.setText("Bless"));
    SwingUtilities.invokeAndWait(() -> {});
    assertThat(entries()).containsExactly("Blessed Assurance");
    pick("Blessed Assurance");
    SwingUtilities.invokeAndWait(() -> {});
    // The picked title in the field is no search: the list is whole again and stays closed. A
    // pick empties the field and then writes the title, as setText does here.
    SwingUtilities.invokeAndWait(() -> typed.setText("Blessed Assurance"));
    SwingUtilities.invokeAndWait(() -> {});
    assertThat(entries()).containsExactly("Amazing Grace", "Blessed Assurance");
    assertThat(combo().isPopupVisible()).isFalse();

    SwingUtilities.invokeAndWait(() -> combo().firePopupMenuWillBecomeVisible());
    assertThat(entries()).containsExactly("Amazing Grace", "Blessed Assurance");

    SwingUtilities.invokeAndWait(() -> typed.setText("Amaz"));
    SwingUtilities.invokeAndWait(() -> {});
    SwingUtilities.invokeAndWait(() -> combo().firePopupMenuWillBecomeVisible());
    assertThat(entries()).containsExactly("Amazing Grace");
  }

  @Test
  void hymnsThatArriveFillTheListAndTakeAwayTheNoHymnsNote() throws Exception {
    open();
    assertThat(entries()).isEmpty();
    assertThat(shown("hymn.none")).isTrue();
    assertThat(words("hymn.none"))
        .isEqualTo(
            "No hymns yet. Open Settings and choose Check for updates, or choose \u2295 to add"
                + " one.");
    assertThat(button("hymn.new").isEnabled()).isTrue();

    library.withHymn(grace());
    model.checkForUpdates();

    assertThat(entries()).containsExactly("Amazing Grace");
    assertThat(shown("hymn.none")).isFalse();
  }

  // Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 1.
  @Test
  void newHymnIsAButtonBesideTheDropDownThatEnterAlsoPresses() throws Exception {
    openWithGrace();
    JButton newHymn = button("hymn.new");

    // A picture, not text: a square as high as the drop-down.
    assertThat(newHymn.getText()).isEmpty();
    assertThat(newHymn.getIcon()).isNotNull();
    int high = combo().getPreferredSize().height;
    assertThat(newHymn.getPreferredSize()).isEqualTo(new Dimension(high, high));
    assertThat(newHymn.getToolTipText()).isEqualTo("New hymn\u2026");
    assertThat(newHymn.getAccessibleContext().getAccessibleName()).isEqualTo("New hymn\u2026");
    assertThat(newHymn.isFocusable()).isTrue();
    // In the drop-down's row, after it.
    assertThat(newHymn.getParent().getComponents()).containsExactly(combo(), newHymn);

    for (String key : List.of("pressed ENTER", "released ENTER")) {
      Object action = newHymn.getInputMap().get(KeyStroke.getKeyStroke(key));
      SwingUtilities.invokeAndWait(
          () ->
              newHymn.getActionMap().get(action).actionPerformed(new ActionEvent(newHymn, 0, "")));
    }

    assertThat(answers.asked).containsExactly("NEW 50");
  }

  // Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 22.
  @Test
  void newHymnsPictureIsAnAccentDiscWithAWhitePlusInBothThemes() throws Exception {
    LookAndFeel before = UIManager.getLookAndFeel();
    try {
      openWithGrace();
      for (Theme theme : Theme.values()) {
        Themes.apply(theme);
        Icon icon = button("hymn.new").getIcon();
        int size = icon.getIconWidth();
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        icon.paintIcon(button("hymn.new"), graphics, 0, 0);
        graphics.dispose();
        Color accent = UIManager.getColor("Component.accentColor");

        assertThat(image.getRGB(size / 2, size / 2)).as("%s", theme).isEqualTo(-1);
        assertThat(image.getRGB(size / 2, 1)).as("%s", theme).isEqualTo(accent.getRGB());
        assertThat(Contrast.ratio(Color.WHITE, accent)).as("%s", theme).isGreaterThanOrEqualTo(3);
      }
    } finally {
      // Themes sets this one itself.
      UIManager.put("Spinner.editorAlignment", null);
      UIManager.setLookAndFeel(before);
    }
  }
}
