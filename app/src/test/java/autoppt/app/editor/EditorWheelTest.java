package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UiText;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.List;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import org.junit.jupiter.api.Test;

/**
 * A wheel turn or swipe over a text box inside the editor's scroll pane, with no window. Added
 * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20.
 */
class EditorWheelTest {

  private final TextBox box =
      new TextBox(
          "box", new UiText(), new TextWarning(new UiText()), null, false, List.of(), typed -> {});

  /** The editor's scroll pane, too short for the box and what is under it. */
  private final JScrollPane editor = editorAround(box.component());

  private static JScrollPane editorAround(JPanel inner) {
    JPanel column = new JPanel();
    column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
    column.add(inner);
    column.add(Box.createVerticalStrut(600));
    JScrollPane editor = new JScrollPane(column);
    editor.setSize(400, 250);
    return editor;
  }

  @Test
  void aSwipeOverABoxWithNoScrollBarScrollsTheEditor() {
    box.show("Choir");
    settle(editor);
    assertThat(boxScroll().getVerticalScrollBar().isVisible()).isFalse();

    turnDownOver(box.area());

    assertThat(editor.getViewport().getViewPosition().y).isPositive();
  }

  @Test
  void aBoxThatShowsItsScrollBarScrollsItselfAndTheEditorStays() {
    box.show("A line\n".repeat(40));
    settle(editor);
    assertThat(boxScroll().getVerticalScrollBar().isVisible()).isTrue();

    turnDownOver(box.area());

    assertThat(boxScroll().getViewport().getViewPosition().y).isPositive();
    assertThat(editor.getViewport().getViewPosition().y).isZero();
  }

  private JScrollPane boxScroll() {
    return (JScrollPane) box.area().getParent().getParent();
  }

  /** Twice, since a wrapped text knows its height only once it has its width. */
  private static void settle(Container container) {
    layOut(container);
    layOut(container);
  }

  private static void layOut(Container container) {
    container.doLayout();
    for (Component child : container.getComponents()) {
      if (child instanceof Container next) {
        layOut(next);
      }
    }
  }

  /**
   * One notch of the wheel downwards with the pointer over the text. In a window, AWT hands a wheel
   * event over a text area to its scroll pane; with no window the components have no native peer
   * and AWT skips that step, so the event goes to the box's scroll pane directly (Changed
   * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20).
   */
  private static void turnDownOver(JTextArea area) {
    JScrollPane scroll = (JScrollPane) area.getParent().getParent();
    scroll.dispatchEvent(
        new MouseWheelEvent(
            scroll,
            MouseEvent.MOUSE_WHEEL,
            System.currentTimeMillis(),
            0,
            5,
            5,
            0,
            false,
            MouseWheelEvent.WHEEL_UNIT_SCROLL,
            3,
            1));
  }
}
