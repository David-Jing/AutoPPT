package autoppt.app.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * The item boxes of a text-blocks row (frontend-components TextEditor): "+ Add item" adds an empty
 * item after the last, and Up, Down and Remove move or take out one item. Each returns the new
 * list; an index at an end changes nothing. Added 2026-12-25, u4-service-builder code-generation,
 * Step 16.
 */
public final class Items {

  private Items() {}

  public static List<String> add(List<String> items) {
    List<String> changed = new ArrayList<>(items);
    changed.add("");
    return List.copyOf(changed);
  }

  public static List<String> set(List<String> items, int index, String text) {
    List<String> changed = new ArrayList<>(items);
    changed.set(index, text);
    return List.copyOf(changed);
  }

  public static List<String> remove(List<String> items, int index) {
    List<String> changed = new ArrayList<>(items);
    changed.remove(index);
    return List.copyOf(changed);
  }

  public static List<String> moveUp(List<String> items, int index) {
    return index <= 0 ? items : swap(items, index - 1, index);
  }

  public static List<String> moveDown(List<String> items, int index) {
    return index >= items.size() - 1 ? items : swap(items, index, index + 1);
  }

  private static List<String> swap(List<String> items, int first, int second) {
    List<String> changed = new ArrayList<>(items);
    changed.set(first, items.get(second));
    changed.set(second, items.get(first));
    return List.copyOf(changed);
  }
}
