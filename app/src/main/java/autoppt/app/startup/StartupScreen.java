package autoppt.app.startup;

import autoppt.app.ui.OrderedFocus;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.WindowConstants;

/**
 * The start-up screen (mockup M0; frontend-components StartupScreen): a small fixed window with the
 * app name, the version and one status line. No control takes focus while it checks. Try again is
 * the default button with the focus in NC and LNA; Quit is the default in UR. Escape does nothing
 * in NC and quits in LNA and UR; closing the window always quits. Built and used on the Swing
 * thread only; it shows what {@link StartupViewModel} says, a ⚠ or ✔ as a colour icon. Changed
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2.
 */
public final class StartupScreen {

  private final StartupViewModel model;
  private final JFrame frame;
  private final JLabel version = new JLabel();
  private final StatusLine status = new StatusLine("startup.status");
  private final JProgressBar progress = new JProgressBar(0, 100);
  private final JButton tryAgain;
  private final JButton quit;

  public StartupScreen(StartupViewModel model, UiText text) {
    this.model = model;
    frame = new JFrame(text.get("app.title"));
    frame.setName("startup");
    frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    frame.addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent event) {
            model.quit();
          }
        });
    tryAgain = new JButton(text.get("button.tryAgain"));
    tryAgain.setName("startup.tryAgain");
    tryAgain.addActionListener(event -> model.tryAgain());
    quit = new JButton(text.get("button.quit"));
    quit.setName("startup.quit");
    quit.addActionListener(event -> model.quit());
    progress.setName("startup.progress");
    progress.setStringPainted(true);
    progress.setFocusable(false);

    JLabel name = new JLabel(text.get("app.name"));
    name.setFont(name.getFont().deriveFont(Font.BOLD, name.getFont().getSize2D() * 1.6f));
    name.setAlignmentX(0.5f);
    version.setAlignmentX(0.5f);
    status.setAlignmentX(0.5f);
    progress.setAlignmentX(0.5f);

    JPanel middle = new JPanel();
    middle.setLayout(new BoxLayout(middle, BoxLayout.Y_AXIS));
    middle.setBorder(BorderFactory.createEmptyBorder(16, 24, 8, 24));
    middle.add(name);
    middle.add(version);
    middle.add(Box.createVerticalStrut(16));
    middle.add(status);
    middle.add(Box.createVerticalStrut(8));
    middle.add(progress);

    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 8));
    buttons.add(tryAgain);
    buttons.add(quit);

    frame.getContentPane().add(middle, BorderLayout.CENTER);
    frame.getContentPane().add(buttons, BorderLayout.SOUTH);
    frame.setFocusTraversalPolicy(new OrderedFocus(List.of(tryAgain, quit)));
    OrderedFocus.onEscape(frame.getRootPane(), model::escape);
    frame.setSize(new Dimension(420, 240));
    frame.setResizable(false);
    frame.setLocationRelativeTo(null);
  }

  public void show() {
    frame.setVisible(true);
  }

  public void close() {
    frame.dispose();
  }

  /** Shows the view model's state. */
  public void render(StartupViewModel.State state) {
    version.setText(state.version());
    status.show(state.message());
    boolean downloading = state.phase() == StartupViewModel.Phase.DOWNLOADING;
    progress.setVisible(downloading);
    progress.setValue((int) Math.round(state.progress() * 100));
    tryAgain.setVisible(state.tryAgainShown());
    quit.setVisible(state.quitShown());
    if (state.tryAgainShown()) {
      frame.getRootPane().setDefaultButton(tryAgain);
      tryAgain.requestFocusInWindow();
    } else if (state.quitShown()) {
      frame.getRootPane().setDefaultButton(quit);
      quit.requestFocusInWindow();
    } else {
      frame.getRootPane().setDefaultButton(null);
    }
    frame.revalidate();
    frame.repaint();
  }
}
