package autoppt.core.config;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One entry of slide-types.yaml (contract C7). The key is the identity of the type; the tags are a
 * property of it: one {@code tag}, or an ordered {@code tags} list for a static type that spans
 * several template slides.
 */
public record SlideType(
    String key,
    List<String> tags,
    String layoutKind,
    Optional<String> editor,
    Optional<String> defaultTitle) {
  public SlideType {
    Objects.requireNonNull(key, "key");
    tags = List.copyOf(tags);
    if (tags.isEmpty()) {
      throw new IllegalArgumentException("a slide type needs a tag");
    }
    Objects.requireNonNull(layoutKind, "layoutKind");
    Objects.requireNonNull(editor, "editor");
    Objects.requireNonNull(defaultTitle, "defaultTitle");
  }
}
