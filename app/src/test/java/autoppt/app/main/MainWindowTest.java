package autoppt.app.main;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.CutLabel;
import autoppt.app.ui.Dates;
import autoppt.app.ui.UiText;
import autoppt.app.ui.UndoKeys;
import autoppt.app.ui.Widths;
import java.awt.Component;
import java.awt.Container;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerDateModel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * The parts of the main window, built with no window so they run headless. Added 2026-12-25,
 * u4-service-builder code-generation, Step 20 review fixes; written before the code.
 */
class MainWindowTest {

  private final UiText text = new UiText();

  private static JFormattedTextField field(JSpinner date) {
    return ((JSpinner.DefaultEditor) date.getEditor()).getTextField();
  }

  @Test
  void theDateFieldIsAsWideAsItsWidestDateAndItsTextSitsAtTheLeft() {
    JSpinner date = MainWindow.dateSpinner(new SpinnerDateModel(), text);
    JFormattedTextField field = field(date);

    assertThat(date.getName()).isEqualTo("main.date");
    assertThat(field.getHorizontalAlignment()).isEqualTo(JTextField.LEFT);
    FontMetrics metrics = field.getFontMetrics(field.getFont());
    Insets insets = field.getInsets();
    int widest = Widths.widest(Dates.everyDisplay(), metrics::stringWidth);
    assertThat(field.getPreferredSize().width)
        .isGreaterThanOrEqualTo(widest + insets.left + insets.right);
  }

  @Test
  void theDateFieldUndoesItsTypingAndHandsTheUndoKeyOnAfterTheArrows() throws Exception {
    JSpinner date = MainWindow.dateSpinner(new SpinnerDateModel(), text);
    JFormattedTextField field = field(date);
    String shown = field.getText();
    Object name = field.getInputMap(JComponent.WHEN_FOCUSED).get(UndoKeys.platform().undo());
    assertThat(name).isEqualTo("autoppt.undo");
    Action undo = field.getActionMap().get(name);
    // With nothing to undo, the key goes on to the window.
    assertThat(undo.isEnabled()).isFalse();

    field.getDocument().insertString(0, "1", null);
    assertThat(undo.isEnabled()).isTrue();
    undo.actionPerformed(new ActionEvent(field, 0, ""));
    assertThat(field.getText()).isEqualTo(shown);

    // As an arrow of the spinner does: the window's undo takes this back, not the field's.
    date.setValue(date.getNextValue());
    assertThat(field.getText()).isNotEqualTo(shown);
    assertThat(undo.isEnabled()).isFalse();
  }

  @Test
  void makeSlidesIsNeverTheDefaultButton() {
    List<String> pressed = new ArrayList<>();

    JButton makeSlides = MainWindow.makeSlidesButton("Make slides", () -> pressed.add("made"));

    assertThat(makeSlides.getName()).isEqualTo("main.makeSlides");
    assertThat(makeSlides.isDefaultCapable()).isFalse();
    makeSlides.doClick(0);
    assertThat(pressed).containsExactly("made");
  }

  /** The bottom bar at this width, with the note and the sign-in status. */
  private JPanel bar(CutLabel note, JLabel signIn, String line, int width) {
    MainWindow.showSignIn(signIn, MainWindowViewModel.SignInStatus.SIGNED_IN, text);
    JPanel bar = MainWindow.bottomBar(new JButton(text.get("main.settings")), note, signIn);
    MainWindow.showNote(note, line);
    bar.setSize(width, bar.getPreferredSize().height);
    layOut(bar);
    return bar;
  }

  private static void layOut(Container container) {
    container.doLayout();
    for (Component child : container.getComponents()) {
      if (child instanceof Container inner) {
        layOut(inner);
      }
    }
  }

  @Test
  void aLongNoteStaysOnOneLineCutWithAnEllipsisAndWholeInItsTooltip() {
    String line =
        "A newer version of AutoPPT is needed for some of the shared library. Ask the developer for"
            + " the new version of the app before this Sunday.";
    CutLabel note = new CutLabel();
    JLabel signIn = new JLabel();

    JPanel bar = bar(note, signIn, line, 900);

    assertThat(note.getText()).endsWith("\u2026").hasSizeLessThan(line.length());
    assertThat(line).startsWith(note.getText().substring(0, note.getText().length() - 1));
    assertThat(note.getToolTipText()).isEqualTo(line);
    assertThat(note.getAccessibleContext().getAccessibleName()).isEqualTo(line);
    assertThat(note.getPreferredSize().width).isLessThanOrEqualTo(note.getWidth());
    Rectangle place = SwingUtilities.convertRectangle(note.getParent(), note.getBounds(), bar);
    Rectangle status = SwingUtilities.convertRectangle(signIn.getParent(), signIn.getBounds(), bar);
    assertThat(place.x + place.width).isLessThanOrEqualTo(status.x);
    assertThat(place.y + place.height).isLessThanOrEqualTo(bar.getHeight());
    assertThat(status.x + status.width).isLessThanOrEqualTo(900);

    // A wider window shows it whole again.
    bar.setSize(2000, bar.getHeight());
    layOut(bar);
    assertThat(note.getText()).isEqualTo(line);
  }

  @Test
  void aShortNoteShowsWholeWithItsIconAndAnEmptyOneIsHidden() {
    CutLabel note = new CutLabel();
    JLabel signIn = new JLabel();

    bar(note, signIn, "\u26a0 Changes not saved", 900);

    assertThat(note.getText()).isEqualTo("Changes not saved");
    assertThat(note.getToolTipText()).isEqualTo("Changes not saved");
    assertThat(note.getIcon()).isNotNull();
    assertThat(note.isVisible()).isTrue();

    MainWindow.showNote(note, "");
    assertThat(note.isVisible()).isFalse();
    assertThat(note.getToolTipText()).isNull();
    assertThat(note.getIcon()).isNull();
  }
}
