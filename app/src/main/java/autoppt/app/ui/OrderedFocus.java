package autoppt.app.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.FocusTraversalPolicy;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;

/**
 * The tab order of a screen, as the keyboard table of frontend-components.md lists it
 * (performance-design D8). Tab and Shift+Tab move through the listed components in order and skip
 * any that is hidden or off. Also holds the Escape binding helper.
 */
public final class OrderedFocus extends FocusTraversalPolicy {

  private final List<Component> order;

  public OrderedFocus(List<? extends Component> order) {
    this.order = new ArrayList<>(order);
  }

  private boolean usable(Component component) {
    return component.isShowing() && component.isEnabled() && component.isFocusable();
  }

  private Component step(Component from, int direction) {
    int size = order.size();
    int start = order.indexOf(from);
    if (start < 0) {
      return direction > 0 ? getFirstComponent(null) : getLastComponent(null);
    }
    for (int i = 1; i <= size; i++) {
      int index = Math.floorMod(start + i * direction, size);
      Component candidate = order.get(index);
      if (usable(candidate)) {
        return candidate;
      }
    }
    return null;
  }

  @Override
  public Component getComponentAfter(Container root, Component current) {
    return step(current, 1);
  }

  @Override
  public Component getComponentBefore(Container root, Component current) {
    return step(current, -1);
  }

  @Override
  public Component getFirstComponent(Container root) {
    return order.stream().filter(this::usable).findFirst().orElse(null);
  }

  @Override
  public Component getLastComponent(Container root) {
    for (int i = order.size() - 1; i >= 0; i--) {
      if (usable(order.get(i))) {
        return order.get(i);
      }
    }
    return null;
  }

  @Override
  public Component getDefaultComponent(Container root) {
    return getFirstComponent(root);
  }

  /** Binds Escape on the window to the action; screens where Escape does nothing bind nothing. */
  public static void onEscape(JRootPane root, Runnable action) {
    root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
        .put(KeyStroke.getKeyStroke("ESCAPE"), "autoppt.escape");
    root.getActionMap()
        .put(
            "autoppt.escape",
            new javax.swing.AbstractAction() {
              private static final long serialVersionUID = 1L;

              @Override
              public void actionPerformed(java.awt.event.ActionEvent event) {
                action.run();
              }
            });
  }
}
