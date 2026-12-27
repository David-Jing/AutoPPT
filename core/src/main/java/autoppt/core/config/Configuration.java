package autoppt.core.config;

import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reads the configuration files from the library cache (contract C7), or from the developer's
 * configuration folder when one is set ({@link DevConfigFolder}, added 2026-12-05). Read-only in
 * the app (FR13.3). Only presets/normal.yaml is read of the presets. A file that is too new and has
 * no readable cached copy blocks the configuration as {@code NeedsAppUpdate} (R9): the cache never
 * replaces a readable copy with a too-new one, so finding one here means no readable copy exists.
 */
public final class Configuration {

  /** The template list and language, relative to the library folder. */
  public static final String APP = "config/app.yaml";

  /** The slide types, relative to the library folder. */
  public static final String SLIDE_TYPES = "config/slide-types.yaml";

  /** The one default slide list, relative to the library folder. */
  public static final String NORMAL_PRESET = "config/presets/normal.yaml";

  /** The layout values, relative to the library folder. */
  public static final String LAYOUT = "config/layout.yaml";

  /** The font map, relative to the library folder. */
  public static final String FONTS = "config/fonts.yaml";

  /** The configuration schema version this app knows. */
  public static final int KNOWN_VERSION = 1;

  private final ConfigSource source;
  private final SchemaVersionReader reader = new SchemaVersionReader();

  /** Reads the configuration files through the library's cache readers. */
  @Inject
  public Configuration(LibrarySyncPort library) {
    this(ConfigSource.library(library));
  }

  /** Reads the configuration files from {@code source}. */
  public Configuration(ConfigSource source) {
    this.source = java.util.Objects.requireNonNull(source, "source");
  }

  /** Parses every configuration file from the cache. */
  public ConfigurationSnapshot load() throws PortFailure {
    AppConfig app = app(read(APP));
    List<SlideType> types = slideTypes(read(SLIDE_TYPES));
    Set<String> keys = types.stream().map(SlideType::key).collect(Collectors.toSet());
    Preset preset = preset(read(NORMAL_PRESET), keys);
    LayoutSettings layout = layout(read(LAYOUT));
    FontMap fonts = fonts(read(FONTS));
    return new ConfigurationSnapshot(app, types, preset, layout, fonts);
  }

  private JsonNode read(String path) throws PortFailure {
    String content =
        source.read(path).orElseThrow(() -> new PortFailure(Kind.Malformed, "CONFIG_MISSING"));
    return reader.readYaml(content, KNOWN_VERSION);
  }

  private static AppConfig app(JsonNode root) throws PortFailure {
    List<TemplateRef> templates = new ArrayList<>();
    for (JsonNode node : list(root, "templates")) {
      String id = text(node, "id");
      String presentationId = optionalText(node, "presentationId").orElse(id);
      templates.add(new TemplateRef(id, text(node, "language"), presentationId));
    }
    if (templates.isEmpty()) {
      throw new PortFailure(Kind.Malformed, "CONFIG_NO_TEMPLATE");
    }
    // A missing pptName never fails the load; the settings check reports it at Make slides (Added
    // 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27).
    return new AppConfig(templates, optionalText(root, "pptName"));
  }

  private static List<SlideType> slideTypes(JsonNode root) throws PortFailure {
    Map<String, SlideType> types = new LinkedHashMap<>();
    for (JsonNode node : list(root, "types")) {
      String key = text(node, "key");
      List<String> tags = new ArrayList<>();
      optionalText(node, "tag").ifPresent(tags::add);
      for (JsonNode tag : node.path("tags")) {
        tags.add(tag.asText());
      }
      if (tags.isEmpty() || types.containsKey(key)) {
        throw new PortFailure(Kind.Malformed, "CONFIG_BAD_SLIDE_TYPE");
      }
      try {
        types.put(
            key,
            new SlideType(
                key,
                optionalText(node, "name"),
                tags,
                text(node, "layoutKind"),
                optionalText(node, "editor"),
                optionalText(node, "defaultTitle"),
                optionalWholeNumber(node, "titleMaxLength"),
                optionalScale(node, "titleSmallScale"),
                optionalBoolean(node, "numberedItems"),
                // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3.
                optionalText(node, "passageTag")));
      } catch (IllegalArgumentException e) {
        throw new PortFailure(Kind.Malformed, "CONFIG_BAD_SLIDE_TYPE", e);
      }
    }
    return List.copyOf(types.values());
  }

  /** A whole number, or nothing when absent; anything else makes the slide type malformed. */
  private static OptionalInt optionalWholeNumber(JsonNode node, String field) throws PortFailure {
    JsonNode value = node.get(field);
    if (value == null || value.isNull()) {
      return OptionalInt.empty();
    }
    if (!value.isInt()) {
      throw new PortFailure(Kind.Malformed, "CONFIG_BAD_SLIDE_TYPE");
    }
    return OptionalInt.of(value.asInt());
  }

  /** true or false, or nothing when absent; anything else makes the slide type malformed. */
  private static Optional<Boolean> optionalBoolean(JsonNode node, String field) throws PortFailure {
    JsonNode value = node.get(field);
    if (value == null || value.isNull()) {
      return Optional.empty();
    }
    if (!value.isBoolean()) {
      throw new PortFailure(Kind.Malformed, "CONFIG_BAD_SLIDE_TYPE");
    }
    return Optional.of(value.asBoolean());
  }

  /** A number, or nothing when absent; anything else makes the slide type malformed. */
  private static OptionalDouble optionalScale(JsonNode node, String field) throws PortFailure {
    JsonNode value = node.get(field);
    if (value == null || value.isNull()) {
      return OptionalDouble.empty();
    }
    if (!value.isNumber()) {
      throw new PortFailure(Kind.Malformed, "CONFIG_BAD_SLIDE_TYPE");
    }
    return OptionalDouble.of(value.asDouble());
  }

  private static Preset preset(JsonNode root, Set<String> keys) throws PortFailure {
    List<PresetRow> rows = new ArrayList<>();
    List<String> skipped = new ArrayList<>();
    for (JsonNode node : list(root, "rows")) {
      String type = text(node, "type");
      if (keys.contains(type)) {
        rows.add(new PresetRow(type, optionalText(node, "title")));
      } else {
        skipped.add(type);
      }
    }
    return new Preset(rows, skipped);
  }

  /**
   * Every layout value as given or missing, with no fallback (BR8.1); a missing one is reported at
   * Make slides by {@link SettingsCheck}, so the app still opens. sourceIndent is not read.
   */
  private static LayoutSettings layout(JsonNode root) throws PortFailure {
    try {
      return new LayoutSettings(
          optionalNumber(root, "verseGap"),
          optionalNumber(root, "blockGap"),
          optionalNumber(root, "paragraphGap"),
          optionalNumber(root, "safetyMargin"),
          optionalNumber(root, "sideInset"),
          optionalNumber(root, "referenceRightIndent"),
          optionalNumber(root, "verseTextStart"),
          optionalNumber(root, "verseNumberScale"),
          optionalNumber(root, "verseNumberGap"),
          optionalNumber(root, "wideVerseNumberGap"),
          optionalNumber(root, "hymnSplitFrom"),
          optionalNumber(root, "hymnSplitTo"),
          optionalText(root, "emptyRoleText"));
    } catch (IllegalArgumentException e) {
      throw new PortFailure(Kind.Malformed, "CONFIG_BAD_LAYOUT", e);
    }
  }

  private static FontMap fonts(JsonNode root) throws PortFailure {
    JsonNode fonts = root.path("fonts");
    if (!fonts.isObject()) {
      throw new PortFailure(Kind.Malformed, "CONFIG_BAD_FONTS");
    }
    Map<String, String> map = new LinkedHashMap<>();
    for (Map.Entry<String, JsonNode> entry : fonts.properties()) {
      map.put(entry.getKey(), entry.getValue().asText());
    }
    Map<String, FontMetrics> metrics = new LinkedHashMap<>();
    JsonNode given = root.path("metrics");
    if (!given.isMissingNode() && !given.isNull()) {
      if (!given.isObject()) {
        throw new PortFailure(Kind.Malformed, "CONFIG_BAD_FONTS");
      }
      for (Map.Entry<String, JsonNode> entry : given.properties()) {
        if (!map.containsKey(entry.getKey())) {
          throw new PortFailure(Kind.Malformed, "CONFIG_BAD_FONTS");
        }
        metrics.put(entry.getKey(), metrics(entry.getValue()));
      }
    }
    return new FontMap(map, metrics);
  }

  /**
   * One font's {@code lineHeight} (a multiple of the font size) and {@code widthScale}, each as
   * given or missing with no fallback (BR8.1); additive, so schemaVersion stays 1.
   */
  private static FontMetrics metrics(JsonNode node) throws PortFailure {
    if (!node.isObject()) {
      throw new PortFailure(Kind.Malformed, "CONFIG_BAD_FONTS");
    }
    try {
      return new FontMetrics(fontNumber(node, "lineHeight"), fontNumber(node, "widthScale"));
    } catch (IllegalArgumentException e) {
      throw new PortFailure(Kind.Malformed, "CONFIG_BAD_FONTS", e);
    }
  }

  private static Optional<Double> fontNumber(JsonNode node, String field) throws PortFailure {
    JsonNode value = node.get(field);
    if (value == null || value.isNull()) {
      return Optional.empty();
    }
    if (!value.isNumber()) {
      throw new PortFailure(Kind.Malformed, "CONFIG_BAD_FONTS");
    }
    return Optional.of(value.asDouble());
  }

  private static List<JsonNode> list(JsonNode root, String field) throws PortFailure {
    JsonNode node = root.path(field);
    if (!node.isArray()) {
      throw new PortFailure(
          Kind.Malformed, "CONFIG_NO_" + field.toUpperCase(java.util.Locale.ROOT));
    }
    List<JsonNode> items = new ArrayList<>();
    node.forEach(items::add);
    return items;
  }

  private static String text(JsonNode node, String field) throws PortFailure {
    return optionalText(node, field)
        .orElseThrow(() -> new PortFailure(Kind.Malformed, "CONFIG_FIELD_MISSING"));
  }

  private static Optional<String> optionalText(JsonNode node, String field) {
    JsonNode value = node.get(field);
    if (value == null || value.isNull() || value.isContainerNode() || value.asText().isBlank()) {
      return Optional.empty();
    }
    return Optional.of(value.asText());
  }

  private static Optional<Double> optionalNumber(JsonNode node, String field) throws PortFailure {
    JsonNode value = node.get(field);
    if (value == null || value.isNull()) {
      return Optional.empty();
    }
    if (!value.isNumber()) {
      throw new PortFailure(Kind.Malformed, "CONFIG_BAD_NUMBER");
    }
    return Optional.of(value.asDouble());
  }
}
