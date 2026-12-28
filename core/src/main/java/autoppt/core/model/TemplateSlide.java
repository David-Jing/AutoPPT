package autoppt.core.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * One slide of the template as {@code TemplateReader} reads it (contract C5).
 *
 * @param objectId the slide's object id in the template
 * @param tags the tags in its speaker notes, as written, duplicates kept
 * @param placeholders the placeholders on the slide
 * @param fontsInUse the fonts used in placeholder boxes
 * @param cellPlaceholders the placeholders found in the slide's table cells, for example "{Date}"
 */
public record TemplateSlide(
    String objectId,
    List<String> tags,
    List<Placeholder> placeholders,
    Set<String> fontsInUse,
    Set<String> cellPlaceholders) {
  public TemplateSlide {
    Objects.requireNonNull(objectId, "objectId");
    tags = List.copyOf(tags);
    placeholders = List.copyOf(placeholders);
    fontsInUse = Set.copyOf(fontsInUse);
    cellPlaceholders = Set.copyOf(cellPlaceholders);
  }

  /** A slide with no placeholder in a table cell. */
  public TemplateSlide(
      String objectId, List<String> tags, List<Placeholder> placeholders, Set<String> fontsInUse) {
    this(objectId, tags, placeholders, fontsInUse, Set.of());
  }

  /** The placeholder with this name, if the slide has one. */
  public Optional<Placeholder> placeholder(String name) {
    return placeholders.stream().filter(p -> p.name().equals(name)).findFirst();
  }
}
