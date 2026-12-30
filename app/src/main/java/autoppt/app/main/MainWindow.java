package autoppt.app.main;

import autoppt.app.editor.EditorPanel;
import autoppt.app.ui.AccentButton;
import autoppt.app.ui.CutLabel;
import autoppt.app.ui.Dates;
import autoppt.app.ui.FieldUndo;
import autoppt.app.ui.Lines;
import autoppt.app.ui.StatusDot;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.app.ui.UndoKeys;
import autoppt.app.ui.Widths;
import autoppt.core.settings.UserSettings;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.beans.PropertyChangeListener;
import java.text.DateFormatSymbols;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerDateModel;
import javax.swing.WindowConstants;
import javax.swing.text.JTextComponent;

/**
 * The main window (M2, frontend-components MainWindow), a thin Swing view over {@link
 * MainWindowViewModel}. The top bar has the date picker at its left, its text left aligned, with
 * the past-date line under it, and New service and Make slides at its right. The slide list is on
 * the left, the editor panel on the right, and the bottom bar has Settings and the one note at its
 * left, with the sign-in status, a colour dot and its line, at its right end. It opens at 1100 by
 * 700, centred, and cannot be made smaller than 900 by 600. Every interactive part has a stable
 * name. It holds no rules: what it shows comes from {@link MainWindowViewModel.State}, and every
 * action goes to the view model. A note's leading symbol shows as a colour icon.
 *
 * <p>Make slides has no key of its own and is never the default button: only a click, or Space
 * while it has the focus, starts it. It is filled with the theme's accent colour ({@link
 * AccentButton}; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). The
 * date picker is as wide as its widest date, and the slide list as wide as its rows. The undo and
 * redo keys take back and make again the changes of the service, except in a text field, which
 * undoes its own typing; the date field with nothing typed passes them on. The bottom bar's note
 * stays on one line, cut with "…" when it does not fit, with all of it in its tooltip. (Changed
 * 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.)
 *
 * <p>Built and used on the Swing thread only. The screen flow opens it, places it at its saved size
 * and position, and gives it the closing steps and the connection cover; New service and Settings
 * call the actions given here, which open their dialogs. Added 2026-12-25, u4-service-builder
 * code-generation, Step 16 (Changed 2026-12-25, Step 18). Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback. Changed 2026-12-25, u4-service-builder code-generation, Step
 * 20 feedback 2. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4.
 */
public final class MainWindow {

  /** What the main window asks of the screen flow. */
  public interface Actions {
    /** New service: the confirmation first (R3, M7). */
    void newService();

    /** Settings opens as a modal dialog (W9, M6). */
    void settings();

    /** The window's close button: the closing steps of W5 step 4. */
    void close();
  }

  /**
   * Room beside the widest date for the caret. Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback.
   */
  private static final int DATE_MARGIN = 8;

  private final MainWindowViewModel model;
  private final EditorPanel editors;
  private final JFrame frame;
  private final UiText text;
  private final JSpinner date;
  private final JTextArea pastDate = Lines.line("main.pastDate");
  private final JButton newService;
  private final JButton makeSlides;
  private final SlideList slides;
  private final JButton settings;
  private final CutLabel note = new CutLabel();
  private final JLabel signIn = new JLabel();
  private boolean rendering;

  public MainWindow(MainWindowViewModel model, UiText text, EditorPanel editors, Actions actions) {
    this.model = Objects.requireNonNull(model, "model");
    this.editors = Objects.requireNonNull(editors, "editors");
    Objects.requireNonNull(actions, "actions");
    this.text = Objects.requireNonNull(text, "text");
    frame = new JFrame(text.get("main.title"));
    frame.setName("main");
    frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    frame.addWindowListener(
        new java.awt.event.WindowAdapter() {
          @Override
          public void windowClosing(java.awt.event.WindowEvent event) {
            actions.close();
          }
        });

    date = dateSpinner(new SpinnerDateModel(), text);
    date.addChangeListener(
        event -> {
          if (!rendering) {
            model.setDate(toLocalDate((Date) date.getValue()));
          }
        });
    newService = button("main.newService", text.get("main.newService"), actions::newService);
    makeSlides = makeSlidesButton(text.get("main.makeSlides"), model::makeSlides);
    settings = button("main.settings", text.get("main.settings"), actions::settings);
    note.setName("main.note");
    signIn.setName("main.signedIn");

    slides = new SlideList(model, text, editors::focusEditor);
    // Typing on two visits to a field is two undo steps (Added 2026-12-25, u4-service-builder
    // code-generation, Step 20 review fixes).
    KeyboardFocusManager.getCurrentKeyboardFocusManager()
        .addPropertyChangeListener("permanentFocusOwner", fieldFocus(model));

    JPanel dateColumn = new JPanel();
    dateColumn.setLayout(new BoxLayout(dateColumn, BoxLayout.Y_AXIS));
    date.setAlignmentX(JComponent.LEFT_ALIGNMENT);
    date.setMaximumSize(date.getPreferredSize());
    pastDate.setAlignmentX(JComponent.LEFT_ALIGNMENT);
    pastDate.setLineWrap(false);
    dateColumn.add(date);
    dateColumn.add(pastDate);
    JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
    left.add(dateColumn);
    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    right.add(newService);
    right.add(makeSlides);
    JPanel top = new JPanel(new BorderLayout());
    top.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
    top.add(left, BorderLayout.CENTER);
    top.add(right, BorderLayout.EAST);

    JPanel bottom = bottomBar(settings, note, signIn);

    JPanel middle = new JPanel(new BorderLayout());
    middle.add(slides.component(), BorderLayout.WEST);
    middle.add(editors.component(), BorderLayout.CENTER);

    JPanel north = new JPanel(new BorderLayout());
    north.add(top, BorderLayout.CENTER);
    north.add(new JSeparator(), BorderLayout.SOUTH);
    JPanel south = new JPanel(new BorderLayout());
    south.add(new JSeparator(), BorderLayout.NORTH);
    south.add(bottom, BorderLayout.CENTER);

    frame.getContentPane().add(north, BorderLayout.NORTH);
    frame.getContentPane().add(middle, BorderLayout.CENTER);
    frame.getContentPane().add(south, BorderLayout.SOUTH);
    // A focused text field takes these keys for its own typing before they reach the window.
    UndoKeys.platform()
        .bind(frame.getRootPane(), JComponent.WHEN_IN_FOCUSED_WINDOW, model::undo, model::redo);
    frame.setMinimumSize(new Dimension(WindowPlace.MIN_WIDTH, WindowPlace.MIN_HEIGHT));
    frame.setSize(new Dimension(WindowPlace.WIDTH, WindowPlace.HEIGHT));
    frame.setLocationRelativeTo(null);
  }

  /**
   * The date picker: as wide as its widest date, its text at the left. Its text field has its own
   * undo for typing; a date changed with the arrows, or once typed and accepted, leaves it nothing
   * to undo, so the undo key goes on to the window's undo of the service. Built apart from the
   * window so it can be tested without one. Added 2026-12-25, u4-service-builder code-generation,
   * Step 20 review fixes.
   */
  static JSpinner dateSpinner(SpinnerDateModel dates, UiText text) {
    JSpinner date = new JSpinner(dates);
    date.setName("main.date");
    date.getAccessibleContext().setAccessibleName(text.get("main.dateLabel"));
    JSpinner.DateEditor dateEditor = new JSpinner.DateEditor(date, Dates.PATTERN);
    dateEditor.getFormat().setDateFormatSymbols(DateFormatSymbols.getInstance(Dates.LOCALE));
    date.setEditor(dateEditor);
    JFormattedTextField field = dateEditor.getTextField();
    // A spinner's editor aligns its text right by default. Themes keeps it left after a theme is
    // applied; this covers the window before then (Changed 2026-12-25, u4-service-builder
    // code-generation, Step 20 feedback 3).
    field.setHorizontalAlignment(JTextField.LEFT);
    fitWidestDate(field);
    dates.setCalendarField(Calendar.DAY_OF_MONTH);
    FieldUndo.installPassingOn(field);
    // What the app writes into the field is not typing: a new value, or a rewrite such as a theme
    // switch made while the field did not have the focus.
    field.addPropertyChangeListener("value", event -> FieldUndo.forget(field));
    field.addFocusListener(
        new FocusAdapter() {
          @Override
          public void focusGained(FocusEvent event) {
            if (!event.isTemporary()) {
              FieldUndo.forget(field);
            }
          }
        });
    return date;
  }

  /**
   * Make slides. Making slides is always a deliberate click: no look and feel may make Enter press
   * it. It stands out in the accent colour (Changed 2026-12-25, u4-service-builder code-generation,
   * Step 20 feedback 9). Built apart from the window (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes).
   */
  static JButton makeSlidesButton(String label, Runnable action) {
    JButton makeSlides = button("main.makeSlides", label, action);
    makeSlides.setDefaultCapable(false);
    AccentButton.style(makeSlides);
    return makeSlides;
  }

  /**
   * The bottom bar: Settings at the left, then the note, which takes the room left and is cut with
   * "…" when it does not fit, and the sign-in status at the right end. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 review fixes.
   */
  static JPanel bottomBar(JButton settings, JLabel note, JLabel signIn) {
    JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 4));
    controls.add(settings);
    note.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 16));
    signIn.setHorizontalAlignment(JLabel.RIGHT);
    // The same room around it as around the controls beside it.
    signIn.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 16));
    JPanel bottom = new JPanel(new BorderLayout());
    bottom.add(controls, BorderLayout.WEST);
    bottom.add(note, BorderLayout.CENTER);
    bottom.add(signIn, BorderLayout.EAST);
    return bottom;
  }

  /**
   * Shows the bottom bar's note on one line, with its status icon and the whole of it in its
   * tooltip; hidden when empty. Added 2026-12-25, u4-service-builder code-generation, Step 20
   * review fixes.
   */
  static void showNote(CutLabel note, String line) {
    StatusLine.label(note, line);
    note.showWhole(note.getText());
    note.setVisible(!line.isEmpty());
  }

  /**
   * Tells the view model of each text field that gets the focus for good, so typing on two visits
   * is two undo steps; a button or a list that takes the focus is not a field. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 review fixes.
   */
  static PropertyChangeListener fieldFocus(MainWindowViewModel model) {
    return event -> {
      if (event.getNewValue() instanceof JTextComponent field) {
        model.fieldFocused(field);
      }
    };
  }

  /**
   * Makes the date field wide enough for the widest date it can show, in its own font, so the date
   * is never scrolled sideways. Changed 2026-12-25, u4-service-builder code-generation, Step 20
   * feedback.
   */
  private static void fitWidestDate(JTextField field) {
    FontMetrics metrics = field.getFontMetrics(field.getFont());
    Insets insets = field.getInsets();
    int width =
        Widths.widest(Dates.everyDisplay(), metrics::stringWidth)
            + insets.left
            + insets.right
            + DATE_MARGIN;
    Dimension size = new Dimension(width, field.getPreferredSize().height);
    field.setPreferredSize(size);
    field.setMaximumSize(size);
  }

  private static JButton button(String name, String label, Runnable action) {
    JButton button = new JButton(label);
    button.setName(name);
    button.addActionListener(event -> action.run());
    return button;
  }

  private static LocalDate toLocalDate(Date value) {
    return value.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
  }

  private static Date toDate(LocalDate value) {
    return Date.from(value.atStartOfDay(ZoneId.systemDefault()).toInstant());
  }

  public JFrame frame() {
    return frame;
  }

  /**
   * Places the window at its saved size and position, or centred the first time, moved onto the
   * main screen when the saved place is off every screen (W1 step 4; added 2026-12-25, Step 18).
   */
  public void place(Optional<UserSettings.WindowBounds> saved) {
    GraphicsEnvironment screens = GraphicsEnvironment.getLocalGraphicsEnvironment();
    List<Rectangle> areas = new ArrayList<>();
    for (GraphicsDevice device : screens.getScreenDevices()) {
      areas.add(device.getDefaultConfiguration().getBounds());
    }
    frame.setBounds(WindowPlace.of(saved, areas, screens.getMaximumWindowBounds()));
  }

  /** The window's size and position now, to save when it closes (W5 step 4). */
  public UserSettings.WindowBounds bounds() {
    return WindowPlace.saved(frame.getBounds());
  }

  /** The window closes for good after the final saves. */
  public void dispose() {
    frame.dispose();
  }

  /** Shows the window with the focus in the slide list. */
  public void show() {
    frame.setVisible(true);
    slides.list().requestFocusInWindow();
  }

  /** Shows the view model's state; called on the Swing thread after every change. */
  public void changed(MainWindowViewModel.State state) {
    rendering = true;
    try {
      if (!toLocalDate((Date) date.getValue()).equals(state.serviceDate())) {
        date.setValue(toDate(state.serviceDate()));
      }
      Lines.show(pastDate, state.pastDateLine());
      newService.setEnabled(state.opened());
      makeSlides.setEnabled(state.makeSlidesEnabled());
      // Says why it is off while a row warns (Changed 2026-12-25, u4-service-builder
      // code-generation, Step 20 feedback 10-11) or there is nothing to make (Changed 2026-12-25,
      // u4-service-builder code-generation, Step 20 feedback 12).
      makeSlides.setToolTipText(state.makeSlidesTip().isEmpty() ? null : state.makeSlidesTip());
      slides.show(state.rows(), state.selected());
      editors.show(state.selected().flatMap(model::editor), state.emptyService());
      showNote(note, state.bottomNote());
      showSignIn(signIn, state.signInStatus(), text);
    } finally {
      rendering = false;
    }
    frame.revalidate();
    frame.repaint();
  }

  /**
   * Shows the sign-in status on the label: its colour dot, its line, and both said to a screen
   * reader. Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4.
   */
  static void showSignIn(JLabel label, MainWindowViewModel.SignInStatus status, UiText text) {
    StatusDot dot =
        switch (status) {
          case SIGNED_IN -> StatusDot.GREEN;
          case OFFLINE -> StatusDot.AMBER;
          case SIGN_IN_NEEDED -> StatusDot.RED;
        };
    String key =
        switch (status) {
          case SIGNED_IN -> "main.signedIn";
          case OFFLINE -> "main.offline";
          case SIGN_IN_NEEDED -> "main.signInNeeded";
        };
    String line = text.get(key);
    label.setIcon(dot.sized(label.getFont()));
    label.setText(line);
    label.getAccessibleContext().setAccessibleName(text.get(dot.key()) + " " + line);
  }
}
