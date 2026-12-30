package autoppt.app.dialogs;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.editor.HymnAsker.Question;
import autoppt.app.main.MainWindowViewModel.HymnProblem;
import autoppt.app.ui.UiText;
import autoppt.core.hymns.ShareKind;
import autoppt.core.model.RowId;
import java.awt.Component;
import java.awt.Container;
import java.awt.KeyboardFocusManager;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JProgressBar;
import javax.swing.JRootPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import org.junit.jupiter.api.Test;

/**
 * The hymn dialogs' buttons, texts and Escape, built with no window. Added 2026-12-30,
 * u5-hymns-and-sharing code-generation, Step 15; written after the code.
 */
class HymnDialogsTest {

  private final UiText text = new UiText();
  private final List<String> done = new ArrayList<>();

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

  private static JButton button(JRootPane root, String name) {
    return (JButton) find(root.getContentPane(), name);
  }

  private static String words(JRootPane root, String name) {
    return ((JTextArea) find(root.getContentPane(), name)).getText();
  }

  private static void escape(JRootPane root) {
    root.getActionMap().get("autoppt.escape").actionPerformed(new ActionEvent(root, 0, ""));
  }

  private JRootPane confirm(Question question, String title) {
    JRootPane root = new JRootPane();
    HymnConfirmDialog.fill(
        root, text, question, title, () -> done.add("cancel"), () -> done.add("confirm"));
    return root;
  }

  private void assertQuestion(Question question, String heading, String message, String action) {
    JRootPane root = confirm(question, "Grace");

    assertThat(HymnConfirmDialog.title(text, question)).isEqualTo(heading);
    assertThat(words(root, "hymn.confirm.text")).isEqualTo(message);
    assertThat(button(root, "hymn.confirm.action").getText()).isEqualTo(action);
    assertThat(root.getDefaultButton()).isSameAs(button(root, "hymn.confirm.cancel"));
  }

  @Test
  void eachQuestionHasItsTitleTextAndButtonsWithCancelTheDefault() {
    assertQuestion(
        Question.SAVE,
        "Save for everyone?",
        "Save your changes to 'Grace' for everyone? Everyone will see your version the next time"
            + " they check for updates.",
        "Save for everyone");
    assertQuestion(
        Question.DISCARD_EDIT,
        "Discard my changes?",
        "Discard your changes to 'Grace'? Your unsaved edits on this computer will be lost, and the"
            + " shared version will be used again. This can't be undone.",
        "Discard my changes");
    assertQuestion(
        Question.DISCARD_NEW,
        "Discard my changes?",
        "Discard 'Grace'? It was never saved for everyone, so it will be removed from this slide."
            + " This can't be undone.",
        "Discard my changes");
    assertQuestion(
        Question.DELETE,
        "Delete for everyone?",
        "Delete 'Grace' for everyone? It will be removed from the shared library for all users. You"
            + " can't undo this. A service already using the hymn keeps its lyrics.",
        "Delete for everyone");
    assertQuestion(
        Question.CHOOSE_ANOTHER,
        "Choose another hymn?",
        "Your changes to 'Grace' are only on this computer and will be lost. Choose another hymn"
            + " anyway?",
        "Choose another hymn");
    assertQuestion(
        Question.RELOAD_ALL,
        "Reset all local hymn edits?",
        "Replace every hymn on this computer with the shared version? Changes you haven't saved for"
            + " everyone will be lost.",
        "Reset all local hymn edits");
  }

  @Test
  void escapeCancelsAQuestionAndTheActionButtonConfirmsIt() {
    JRootPane root = confirm(Question.DELETE, "Grace");

    escape(root);
    button(root, "hymn.confirm.action").doClick(0);

    assertThat(done).containsExactly("cancel", "confirm");
  }

  private JRootPane problem(String title, String messageKey, boolean checkForUpdates) {
    JRootPane root = new JRootPane();
    HymnProblemDialog.fill(
        root,
        text,
        new HymnProblem(
            new RowId("r"), ShareKind.SAVE, title, text.get(messageKey), checkForUpdates),
        () -> done.add("close"),
        () -> done.add("check"));
    return root;
  }

  @Test
  void aRefusalOffersCheckForUpdatesAsTheDefaultAndClose() {
    JRootPane root = problem("Hymn not saved", "hymn.saveRefused", true);

    assertThat(words(root, "hymn.problem.text")).startsWith("Someone else saved this hymn first.");
    assertThat(root.getDefaultButton())
        .isSameAs(button(root, "hymn.problem.checkForUpdates"))
        .extracting(JButton::getText)
        .isEqualTo("Check for updates");
    assertThat(button(root, "hymn.problem.close").getText()).isEqualTo("Close");
    assertThat(button(root, "hymn.problem.ok")).isNull();
    escape(root);
    button(root, "hymn.problem.checkForUpdates").doClick(0);
    assertThat(done).containsExactly("close", "check");
  }

  @Test
  void aFailureOffersOnlyOk() {
    JRootPane root = problem("Hymn not deleted", "hymn.deleteFailed", false);

    assertThat(words(root, "hymn.problem.text"))
        .isEqualTo("Couldn't delete the hymn. Nothing was changed.");
    assertThat(root.getDefaultButton()).isSameAs(button(root, "hymn.problem.ok"));
    assertThat(button(root, "hymn.problem.checkForUpdates")).isNull();
    escape(root);
    assertThat(done).containsExactly("close");
  }

  private NewHymnDialog.Parts newHymn(JRootPane root) {
    OptionalInt most = OptionalInt.of(50);
    return NewHymnDialog.fill(
        root,
        text,
        new NewHymnViewModel(most),
        most,
        () -> done.add("cancel"),
        () -> done.add("add"));
  }

  @Test
  void addHymnIsTheDefaultAndComesOnOnceBothBoxesHaveSomething() {
    JRootPane root = new JRootPane();
    NewHymnDialog.Parts parts = newHymn(root);

    assertThat(root.getDefaultButton()).isSameAs(parts.add());
    assertThat(parts.add().getText()).isEqualTo("Add hymn");
    assertThat(parts.add().isEnabled()).isFalse();

    parts.title().setText("Grace");
    assertThat(parts.add().isEnabled()).isFalse();
    parts.lyrics().setText("Amazing grace");
    assertThat(parts.add().isEnabled()).isTrue();
    parts.title().setText(" ");
    assertThat(parts.add().isEnabled()).isFalse();
  }

  /** Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 17. */
  @Test
  void theReloadProgressHasCloseOffAndNoDefaultOrEscape() {
    JRootPane root = new JRootPane();

    JButton close = ReloadProgressDialog.fill(root, text, new JProgressBar());

    assertThat(close.isEnabled()).isFalse();
    assertThat(root.getDefaultButton()).isNull();
    assertThat(root.getActionMap().get("autoppt.escape")).isNull();
    assertThat(((JLabel) find(root.getContentPane(), "reloadProgress.text")).getText())
        .isEqualTo("Downloading every hymn from the shared library\u2026");
  }

  /** Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 17. */
  @Test
  void theReloadFailureHasOkAsTheDefaultAndEscapeCloses() {
    JRootPane root = new JRootPane();

    JButton ok = ReloadFailedDialog.fill(root, text, () -> done.add("close"));

    assertThat(words(root, "reloadFailed.text"))
        .isEqualTo("Couldn't reset the hymns. Nothing was changed.");
    assertThat(text.get("hymn.reloadAll")).isEqualTo("Reset all local hymn edits");
    assertThat(text.get("reload.title")).isEqualTo("Resetting local hymn edits");
    assertThat(root.getDefaultButton()).isSameAs(ok);
    assertThat(ok.getText()).isEqualTo("OK");
    escape(root);
    assertThat(done).containsExactly("close");
  }

  @Test
  void theNewHymnBoxesStopTheTitleMoveOnTabAndEscapeCancels() {
    JRootPane root = new JRootPane();
    NewHymnDialog.Parts parts = newHymn(root);

    parts.title().setText("x".repeat(60));
    escape(root);

    assertThat(parts.title().getText()).hasSize(50);
    assertThat(parts.lyrics().getFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS))
        .contains(KeyStroke.getKeyStroke("pressed TAB"));
    assertThat(parts.lyrics().getAccessibleContext().getAccessibleDescription())
        .isEqualTo("Paste the lyrics here. Leave a blank line between parts.");
    assertThat(done).containsExactly("cancel");
  }
}
