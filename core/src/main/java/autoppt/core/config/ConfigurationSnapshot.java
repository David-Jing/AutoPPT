package autoppt.core.config;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** The parsed configuration, read once and shared (performance-design D4, D6). */
public record ConfigurationSnapshot(
    AppConfig app,
    List<SlideType> slideTypes,
    Preset normalPreset,
    LayoutSettings layout,
    FontMap fonts) {
  public ConfigurationSnapshot {
    Objects.requireNonNull(app, "app");
    slideTypes = List.copyOf(slideTypes);
    Objects.requireNonNull(normalPreset, "normalPreset");
    Objects.requireNonNull(layout, "layout");
    Objects.requireNonNull(fonts, "fonts");
  }

  /** The slide type with this key. */
  public Optional<SlideType> slideType(String key) {
    return slideTypes.stream().filter(t -> t.key().equals(key)).findFirst();
  }
}
