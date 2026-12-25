package autoppt.app.ui;

import com.formdev.flatlaf.util.SystemInfo;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.KeyStroke;

/**
 * The undo and redo keys: the platform's shortcut key with Z, and for redo with Shift+Z, and Ctrl+Y
 * as well off macOS. Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
 *
 * @param undo the undo key
 * @param redo the redo keys
 */
public record UndoKeys(KeyStroke undo, List<KeyStroke> redo) {

  private static final String UNDO = "autoppt.undo";
  private static final String REDO = "autoppt.redo";

  public UndoKeys {
    redo = List.copyOf(redo);
  }

  /** The keys for a platform whose shortcut key has this extended modifier mask. */
  public static UndoKeys of(int menuMask, boolean mac) {
    List<KeyStroke> redo = new ArrayList<>();
    redo.add(KeyStroke.getKeyStroke(KeyEvent.VK_Z, menuMask | InputEvent.SHIFT_DOWN_MASK));
    if (!mac) {
      redo.add(KeyStroke.getKeyStroke(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK));
    }
    return new UndoKeys(KeyStroke.getKeyStroke(KeyEvent.VK_Z, menuMask), redo);
  }

  /**
   * This computer's keys. With a screen the shortcut key is the toolkit's; with none the toolkit
   * cannot be asked, so it is the one it would give: Command on macOS, else Ctrl. Changed
   * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3.
   */
  public static UndoKeys platform() {
    return of(menuMask(), SystemInfo.isMacOS);
  }

  private static int menuMask() {
    if (!GraphicsEnvironment.isHeadless()) {
      return Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    }
    return SystemInfo.isMacOS ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;
  }

  /** Binds the keys on the component, under one of {@link JComponent}'s input-map conditions. */
  public void bind(JComponent component, int condition, Runnable onUndo, Runnable onRedo) {
    bind(component, condition, action(onUndo), action(onRedo));
  }

  /**
   * As {@link #bind(JComponent, int, Runnable, Runnable)}, with the actions given: while one is
   * off, Swing gives its key to the next binding. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 2.
   */
  void bind(JComponent component, int condition, Action onUndo, Action onRedo) {
    InputMap keys = component.getInputMap(condition);
    keys.put(undo, UNDO);
    redo.forEach(key -> keys.put(key, REDO));
    component.getActionMap().put(UNDO, onUndo);
    component.getActionMap().put(REDO, onRedo);
  }

  private static Action action(Runnable run) {
    return new AbstractAction() {
      private static final long serialVersionUID = 1L;

      @Override
      public void actionPerformed(ActionEvent event) {
        run.run();
      }
    };
  }
}
