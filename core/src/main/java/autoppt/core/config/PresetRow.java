package autoppt.core.config;

import java.util.Objects;
import java.util.Optional;

/** One row of a preset: a slide-type key and, for some types, a default title (contract C7). */
public record PresetRow(String type, Optional<String> title) {
  public PresetRow {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(title, "title");
  }
}
