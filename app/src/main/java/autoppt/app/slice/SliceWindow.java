package autoppt.app.slice;

import autoppt.app.ui.Lines;
import autoppt.app.ui.OrderedFocus;
import autoppt.app.ui.Panels;
import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.WindowConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The temporary slice window (frontend-components SliceWindow, Q4): a greeting, the passage field
 * with its visible label and a {@code ?} help button, Make slides as the default button, and the
 * run status area. The tab order is the passage field, {@code ?}, Make slides, Copy link, Sign in
 * again and Try again; the passage field has the first focus and gets it back after each run.
 * Escape does nothing and closing the window quits the app. Built and used on the Swing thread
 * only; the run and the sign-out go through {@link SliceViewModel}, which runs them off this
 * thread.
 */
public final class SliceWindow implements SliceViewModel.Listener {

  private static final Logger LOG = LoggerFactory.getLogger(SliceWindow.class);

  private final SliceViewModel model;
  private final UiText text;
  private final JFrame frame;
  private final JLabel greeting = new JLabel();
  private final JTextField passage = new JTextField(30);
  private final JButton help;
  private final JTextArea fieldWarning = Lines.line("slice.fieldWarning");
  private final JButton makeSlides;
  private final JTextArea rowLine = Lines.line("slice.status");
  private final JTextField link = new JTextField();
  private final JButton copyLink;
  private final JTextArea notices = Lines.line("slice.notices");
  private final JButton signInAgain;
  private final JButton tryAgain;
  private Runnable openSignInAgain = () -> {};
  private boolean rendering;

  public SliceWindow(SliceViewModel model, UiText text, Runnable quit) {
    this.model = model;
    this.text = text;
    frame = new JFrame(text.get("slice.title"));
    frame.setName("slice");
    frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    frame.addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent event) {
            quit.run();
          }
        });
    greeting.setName("slice.greeting");
    passage.setName("slice.passage");
    passage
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
    help = button("slice.help", text.get("slice.help"), this::showHelp);
    makeSlides = button("slice.makeSlides", text.get("slice.makeSlides"), model::makeSlides);
    copyLink = button("slice.copyLink", text.get("slice.copyLink"), model::copyLink);
    signInAgain = button("slice.signInAgain", text.get("slice.signInAgain"), model::signInAgain);
    tryAgain = button("slice.tryAgain", text.get("slice.tryAgain"), model::tryAgain);
    link.setName("slice.link");
    link.setEditable(false);
    link.setFocusable(false);

    JPanel content = new JPanel();
    content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
    content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
    add(content, greeting);
    JLabel label = new JLabel(text.get("slice.passageLabel"));
    label.setLabelFor(passage);
    add(content, label);
    JPanel field = new JPanel(new BorderLayout(8, 0));
    field.add(passage, BorderLayout.CENTER);
    field.add(Panels.natural(help), BorderLayout.EAST);
    field.setMaximumSize(new Dimension(Integer.MAX_VALUE, passage.getPreferredSize().height + 8));
    add(content, field);
    add(content, fieldWarning);
    JPanel run = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    run.add(makeSlides);
    add(content, run);
    add(content, rowLine);
    JPanel linkRow = new JPanel(new BorderLayout(8, 0));
    linkRow.add(link, BorderLayout.CENTER);
    linkRow.add(Panels.natural(copyLink), BorderLayout.EAST);
    linkRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, link.getPreferredSize().height + 8));
    add(content, linkRow);
    add(content, notices);
    JPanel again = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    again.add(signInAgain);
    again.add(tryAgain);
    add(content, again);

    frame.getContentPane().add(Panels.top(content), BorderLayout.CENTER);
    frame.setFocusTraversalPolicy(
        new OrderedFocus(List.of(passage, help, makeSlides, copyLink, signInAgain, tryAgain)));
    frame.getRootPane().setDefaultButton(makeSlides);
    frame.setSize(new Dimension(640, 360));
    frame.setLocationRelativeTo(null);
  }

  private static JButton button(String id, String label, Runnable action) {
    JButton button = new JButton(label);
    button.setName(id);
    button.addActionListener(event -> action.run());
    return button;
  }

  private static void add(JPanel panel, JComponent component) {
    component.setAlignmentX(Component.LEFT_ALIGNMENT);
    panel.add(component);
    panel.add(Box.createVerticalStrut(8));
  }

  private void typed() {
    if (!rendering) {
      model.passageChanged(passage.getText());
    }
  }

  private void showHelp() {
    // A modal message returns the focus to the ? button when it closes.
    JOptionPane.showMessageDialog(
        frame, text.get("slice.helpText"), text.get("slice.helpTitle"), JOptionPane.PLAIN_MESSAGE);
  }

  /** Where Sign in again leads once the sign-out is done. */
  public void onOpenSignInAgain(Runnable action) {
    this.openSignInAgain = action;
  }

  public void show() {
    frame.setVisible(true);
    passage.requestFocusInWindow();
  }

  public void hide() {
    frame.setVisible(false);
  }

  public JFrame frame() {
    return frame;
  }

  @Override
  public void changed(SliceViewModel.State state) {
    rendering = true;
    try {
      greeting.setText(state.greeting());
      greeting.setVisible(!state.greeting().isEmpty());
      if (!passage.getText().equals(state.passage())) {
        passage.setText(state.passage());
      }
      passage.setEnabled(!state.running());
      Lines.show(fieldWarning, state.fieldWarning());
      makeSlides.setEnabled(state.makeSlidesEnabled());
      Lines.show(rowLine, state.rowLine());
      link.setText(state.link().map(uri -> text.get("slice.linkLabel", uri)).orElse(""));
      link.setVisible(state.link().isPresent());
      copyLink.setVisible(state.link().isPresent());
      Lines.show(notices, String.join("\n", state.notices()));
      signInAgain.setVisible(state.signInAgainShown());
      signInAgain.setEnabled(state.signInAgainEnabled());
      tryAgain.setVisible(state.tryAgainShown());
      tryAgain.setEnabled(state.tryAgainEnabled());
    } finally {
      rendering = false;
    }
    frame.revalidate();
    frame.repaint();
  }

  @Override
  public void openLink(URI address) {
    try {
      if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
        Desktop.getDesktop().browse(address);
      }
    } catch (IOException | RuntimeException e) {
      // The link stays in the window with Copy link.
      LOG.warn("open link failed class={}", e.getClass().getName());
    }
  }

  @Override
  public void copyLink(URI address) {
    Toolkit.getDefaultToolkit()
        .getSystemClipboard()
        .setContents(new StringSelection(address.toString()), null);
  }

  @Override
  public void focusPassage() {
    passage.requestFocusInWindow();
  }

  @Override
  public void openSignInAgain() {
    openSignInAgain.run();
  }
}
