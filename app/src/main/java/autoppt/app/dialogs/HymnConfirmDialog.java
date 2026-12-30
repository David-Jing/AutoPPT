package autoppt.app.dialogs;

import autoppt.app.editor.HymnAsker.Question;
import autoppt.app.ui.Lines;
import autoppt.app.ui.UiText;
import java.awt.Component;
import java.awt.Dimension;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JRootPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/**
 * A hymn question (U5 frontend-components HymnConfirmDialog; mockup M7): its title and text,
 * Cancel, the default with the focus, and the action's button. Escape and the close button cancel.
 * Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 15.
 */
final class HymnConfirmDialog {

  private HymnConfirmDialog() {}

  /** Asks and waits; true only when the action's button was chosen. Swing thread only. */
  static boolean ask(Component opener, UiText text, Question question, String title) {
    boolean[] confirmed = {false};
    JDialog[] holder = new JDialog[1];
    Runnable cancel = () -> holder[0].dispose();
    JDialog dialog =
        Dialogs.modal(
            SwingUtilities.getWindowAncestor(opener),
            "hymn.confirm",
            title(text, question),
            cancel);
    holder[0] = dialog;
    JButton no =
        fill(
            dialog.getRootPane(),
            text,
            question,
            title,
            cancel,
            () -> {
              confirmed[0] = true;
              dialog.dispose();
            });
    Dialogs.place(dialog, no, new Dimension(440, 200));
    dialog.setVisible(true);
    opener.requestFocusInWindow();
    return confirmed[0];
  }

  /** Builds the text and the buttons in the root pane, and returns Cancel, which has the focus. */
  static JButton fill(
      JRootPane root,
      UiText text,
      Question question,
      String title,
      Runnable cancel,
      Runnable confirm) {
    JTextArea message = Lines.line("hymn.confirm.text");
    message.setText(message(text, question, title));
    JButton no = Dialogs.button("hymn.confirm.cancel", text.get("confirm.cancel"), cancel);
    JButton yes = Dialogs.button("hymn.confirm.action", action(text, question), confirm);
    Dialogs.fill(root, message, Dialogs.buttons(no, yes), no, cancel);
    return no;
  }

  /** The dialog's title; both discard questions share one. */
  static String title(UiText text, Question question) {
    return text.get(
        switch (question) {
          case SAVE -> "hymn.ask.saveTitle";
          case DISCARD_EDIT, DISCARD_NEW -> "hymn.ask.discardTitle";
          case DELETE -> "hymn.ask.deleteTitle";
          case CHOOSE_ANOTHER -> "hymn.ask.chooseAnotherTitle";
          case RELOAD_ALL -> "hymn.ask.reloadTitle";
        });
  }

  private static String message(UiText text, Question question, String title) {
    String key =
        switch (question) {
          case SAVE -> "hymn.ask.save";
          case DISCARD_EDIT -> "hymn.ask.discardEdit";
          case DISCARD_NEW -> "hymn.ask.discardNew";
          case DELETE -> "hymn.ask.delete";
          case CHOOSE_ANOTHER -> "hymn.ask.chooseAnother";
          case RELOAD_ALL -> "hymn.ask.reload";
        };
    return text.get(key, title);
  }

  private static String action(UiText text, Question question) {
    return text.get(
        switch (question) {
          case SAVE -> "hymn.save";
          case DISCARD_EDIT, DISCARD_NEW -> "hymn.discard";
          case DELETE -> "hymn.delete";
          case CHOOSE_ANOTHER -> "hymn.chooseAnother";
          case RELOAD_ALL -> "hymn.reloadAll";
        });
  }
}
