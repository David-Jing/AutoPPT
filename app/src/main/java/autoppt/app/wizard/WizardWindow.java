package autoppt.app.wizard;

import autoppt.app.ui.FieldUndo;
import autoppt.app.ui.Lines;
import autoppt.app.ui.OrderedFocus;
import autoppt.app.ui.Panels;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.app.wizard.WizardViewModel.Library;
import autoppt.app.wizard.WizardViewModel.SignIn;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.TransferHandler;
import javax.swing.WindowConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * The wizard window (mockups M1, M8b; frontend-components WizardWindow): a fixed full window with
 * one step on each card, "Step n of 4" at the top, Back at the bottom left and Next or Finish at
 * the right. Escape does nothing on any step and closing the window quits the app. The focus
 * orders, initial focus and default buttons follow the keyboard table of frontend-components.md.
 * Built and used on the Swing thread only; every action goes to {@link WizardViewModel}, which runs
 * the port calls off this thread. A status line's ⚠ or ✔ shows as a colour icon. Changed
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2. The name field has its own
 * undo (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
 */
public final class WizardWindow {

  private final WizardViewModel model;
  private final UiText text;
  private final JFrame frame;
  private final CardLayout cards = new CardLayout();
  private final JPanel steps = new JPanel(cards);
  private final JLabel marker = new JLabel();

  private final JButton browse;
  private final StatusLine scriptureLine = new StatusLine("wizard.scriptureLine");
  private final StatusLine libraryLine = new StatusLine("wizard.libraryLine");
  private final StatusLine setupMessage = new StatusLine("wizard.setupMessage");
  private final JButton deleteSetupFile;
  private final StatusLine deleteLine = new StatusLine("wizard.deleteLine");

  private final JTextField nameField = nameField();
  private final StatusLine nameMessage = new StatusLine("wizard.nameMessage");

  private final StatusLine againLine = new StatusLine("wizard.againLine");
  private final JButton signIn;
  private final StatusLine signInLine = new StatusLine("wizard.signInLine");
  private final JButton signInCancel;

  private final StatusLine libraryMessage = new StatusLine("wizard.libraryMessage");
  private final JProgressBar progress = new JProgressBar(0, 100);
  private final JButton tryAgain;

  private final JButton back;
  private final JButton next;
  private final JButton finish;
  private final WizardKeyboard.FocusMover focus = new WizardKeyboard.FocusMover();
  private WizardViewModel.State last;
  private boolean rendering;

  public WizardWindow(WizardViewModel model, UiText text, Runnable quit) {
    this.model = model;
    this.text = text;
    frame = new JFrame(text.get("wizard.title"));
    frame.setName("wizard");
    frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    frame.addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent event) {
            quit.run();
          }
        });

    browse = button("wizard.browse", text.get("wizard.browse"), this::chooseFile);
    deleteSetupFile =
        button(
            "wizard.deleteSetupFile", text.get("wizard.deleteSetupFile"), model::deleteSetupFile);
    signIn = button("wizard.signIn", text.get("wizard.signIn"), model::signIn);
    signInCancel =
        button("wizard.signInCancel", text.get("wizard.signInCancel"), model::cancelSignIn);
    tryAgain = button("wizard.tryAgain", text.get("button.tryAgain"), model::tryAgain);
    back = button("wizard.back", text.get("button.back"), model::back);
    next = button("wizard.next", text.get("button.next"), model::next);
    finish = button("wizard.finish", text.get("button.finish"), model::finish);
    nameField
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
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
            });
    progress.setName("wizard.progress");
    progress.setStringPainted(true);

    steps.add(setupStep(), "1");
    steps.add(nameStep(), "2");
    steps.add(signInStep(), "3");
    steps.add(libraryStep(), "4");

    marker.setName("wizard.marker");
    marker.setBorder(BorderFactory.createEmptyBorder(12, 16, 4, 16));
    JPanel buttons = new JPanel(new BorderLayout());
    buttons.setBorder(BorderFactory.createEmptyBorder(8, 16, 12, 16));
    buttons.add(back, BorderLayout.WEST);
    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
    right.add(next);
    right.add(finish);
    buttons.add(right, BorderLayout.EAST);

    frame.getContentPane().add(marker, BorderLayout.NORTH);
    frame.getContentPane().add(steps, BorderLayout.CENTER);
    frame.getContentPane().add(buttons, BorderLayout.SOUTH);
    frame.setSize(new Dimension(560, 420));
    frame.setResizable(false);
    frame.setLocationRelativeTo(null);
  }

  /**
   * The name field of step 2, with its own undo and redo. Built apart from the window so it can be
   * tested with none. Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  static JTextField nameField() {
    JTextField field = new JTextField(24);
    field.setName("wizard.name");
    FieldUndo.install(field);
    return field;
  }

  /**
   * Shows the name the view model holds. A name the app writes is not typing, so undo must not
   * blank it. Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  static void showName(JTextField field, String name) {
    if (!field.getText().equals(name)) {
      field.setText(name);
      FieldUndo.forget(field);
    }
  }

  private static JButton button(String id, String label, Runnable action) {
    JButton button = new JButton(label);
    button.setName(id);
    button.addActionListener(event -> action.run());
    return button;
  }

  private static JPanel column() {
    JPanel panel = new JPanel();
    panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
    panel.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
    return panel;
  }

  private static void add(JPanel panel, JComponent component) {
    component.setAlignmentX(Component.LEFT_ALIGNMENT);
    panel.add(component);
    panel.add(Box.createVerticalStrut(8));
  }

  private JPanel setupStep() {
    JPanel drop = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 16));
    drop.setName("wizard.dropZone");
    drop.setBorder(BorderFactory.createEtchedBorder());
    drop.add(new JLabel(text.get("wizard.dropHere")));
    drop.add(browse);
    drop.setTransferHandler(new SetupFileDrop());
    drop.setMaximumSize(new Dimension(Integer.MAX_VALUE, 80));
    JPanel panel = column();
    add(panel, drop);
    add(panel, scriptureLine);
    add(panel, libraryLine);
    add(panel, setupMessage);
    add(panel, deleteSetupFile);
    add(panel, deleteLine);
    return Panels.top(panel);
  }

  private JPanel nameStep() {
    JPanel panel = column();
    JLabel label = new JLabel(text.get("wizard.nameLabel"));
    label.setLabelFor(nameField);
    add(panel, label);
    nameField.setMaximumSize(new Dimension(320, nameField.getPreferredSize().height));
    add(panel, nameField);
    JTextArea hint = Lines.line("wizard.nameHint");
    hint.setText(text.get("wizard.nameHint"));
    add(panel, hint);
    add(panel, nameMessage);
    return Panels.top(panel);
  }

  private JPanel signInStep() {
    return signInStep(
        againLine, signIn, new JLabel(text.get("wizard.signInHint")), signInLine, signInCancel);
  }

  /** Step 3's card (mockup M1c), built without a frame so its layout can be tested headless. */
  static JPanel signInStep(
      JComponent againLine, JButton signIn, JLabel hint, JComponent signInLine, JButton cancel) {
    JPanel panel = column();
    add(panel, againLine);
    JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
    row.add(signIn);
    row.add(hint);
    add(panel, row);
    JPanel waiting = new JPanel(new BorderLayout(8, 0));
    waiting.add(signInLine, BorderLayout.CENTER);
    waiting.add(Panels.natural(cancel), BorderLayout.EAST);
    add(panel, waiting);
    return Panels.top(panel);
  }

  private JPanel libraryStep() {
    JPanel panel = column();
    add(panel, libraryMessage);
    add(panel, progress);
    add(panel, tryAgain);
    return Panels.top(panel);
  }

  private void chooseFile() {
    JFileChooser chooser = new JFileChooser();
    chooser.setDialogTitle(text.get("wizard.chooseFile"));
    if (chooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
      model.setupFileChosen(chooser.getSelectedFile().toPath());
    }
  }

  /** Accepts one dropped file on step 1. */
  private final class SetupFileDrop extends TransferHandler {
    private static final long serialVersionUID = 1L;

    @Override
    public boolean canImport(TransferSupport support) {
      return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
    }

    @Override
    public boolean importData(TransferSupport support) {
      try {
        List<?> files =
            (List<?>) support.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
        if (files.size() == 1 && files.getFirst() instanceof File file) {
          model.setupFileChosen(file.toPath());
          return true;
        }
      } catch (java.awt.datatransfer.UnsupportedFlavorException | java.io.IOException e) {
        // Not a file: nothing is dropped.
      }
      return false;
    }
  }

  private void typed() {
    if (!rendering) {
      model.nameChanged(nameField.getText());
    }
  }

  public void show() {
    frame.setVisible(true);
    focus.reset();
    if (last != null) {
      render(last);
    }
  }

  public void hide() {
    frame.setVisible(false);
  }

  public void close() {
    frame.dispose();
  }

  public JFrame frame() {
    return frame;
  }

  /** Shows the view model's state. */
  public void render(WizardViewModel.State state) {
    last = state;
    rendering = true;
    try {
      draw(state);
    } finally {
      rendering = false;
    }
  }

  private void draw(WizardViewModel.State state) {
    cards.show(steps, Integer.toString(state.step()));
    marker.setText(
        text.get("wizard.marker", state.step()) + "   " + text.get("wizard.step" + state.step()));

    browse.setEnabled(state.browseEnabled());
    scriptureLine.show(state.scriptureLine());
    libraryLine.show(state.libraryLine());
    setupMessage.show(state.setupMessage());
    deleteSetupFile.setVisible(state.deleteOffered());
    deleteLine.show(state.deleteLine());

    showName(nameField, state.name());
    nameMessage.show(state.nameMessage());

    boolean waiting = state.signIn() == SignIn.WAITING;
    againLine.show(state.againLine());
    signIn.setEnabled(state.signInEnabled());
    signInLine.show(state.signInLine());
    signInCancel.setVisible(waiting);
    signInCancel.setEnabled(state.cancelEnabled());

    libraryMessage.show(state.libraryMessage());
    progress.setVisible(state.library() == Library.DOWNLOADING);
    progress.setFocusable(state.library() == Library.DOWNLOADING);
    progress.setValue((int) Math.round(state.progress() * 100));
    tryAgain.setVisible(state.library() == Library.FAILED && state.tryAgainShown());

    back.setVisible(!state.signInAgain());
    back.setEnabled(state.backEnabled());
    next.setVisible(state.step() != 4);
    next.setEnabled(state.nextEnabled());
    finish.setVisible(state.step() == 4);
    finish.setEnabled(state.finishEnabled());

    applyKeyboard(state);
    frame.revalidate();
    frame.repaint();
  }

  /**
   * Applies the step's tab order, default button and focus, as {@link WizardKeyboard} decides them
   * (frontend-components).
   */
  private void applyKeyboard(WizardViewModel.State state) {
    WizardKeyboard.Keyboard keyboard = WizardKeyboard.of(state);
    List<Component> order = new ArrayList<>();
    keyboard.order().forEach(control -> order.add(component(control)));
    frame.setFocusTraversalPolicy(new OrderedFocus(order));
    frame.getRootPane().setDefaultButton(keyboard.defaultButton().map(this::button).orElse(null));
    focus.next(keyboard).map(this::component).ifPresent(Component::requestFocusInWindow);
  }

  private Component component(WizardKeyboard.Control control) {
    return switch (control) {
      case NAME -> nameField;
      case PROGRESS -> progress;
      default -> button(control);
    };
  }

  private JButton button(WizardKeyboard.Control control) {
    return switch (control) {
      case BROWSE -> browse;
      case DELETE_SETUP_FILE -> deleteSetupFile;
      case SIGN_IN -> signIn;
      case SIGN_IN_CANCEL -> signInCancel;
      case TRY_AGAIN -> tryAgain;
      case BACK -> back;
      case NEXT -> next;
      case FINISH -> finish;
      case NAME, PROGRESS -> throw new IllegalArgumentException("not a button: " + control);
    };
  }
}
