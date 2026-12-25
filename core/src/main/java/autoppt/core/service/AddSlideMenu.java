package autoppt.core.service;

import java.util.List;
import java.util.Objects;

/**
 * What "+ Add slide" lists (functional-spec R11): every slide type that has a name, in
 * slide-types.yaml order, with the static types apart for the "Static slide" submenu. Added
 * 2026-12-25, u4-service-builder code-generation, Step 9.
 */
public record AddSlideMenu(List<Choice> slides, List<Choice> statics) {

  /** One menu entry: the slide-type key to add and the name shown. */
  public record Choice(String key, String name) {
    public Choice {
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(name, "name");
    }
  }

  public AddSlideMenu {
    slides = List.copyOf(slides);
    statics = List.copyOf(statics);
  }
}
