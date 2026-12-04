package autoppt.core.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What {@code TemplateReader} reads from the template (contract C5). {@code slides} lists tags as
 * written, duplicates included, so Check template can report a tag that is not unique (FR13.1).
 */
public record TemplateInfo(
    String presentationId,
    List<TemplateSlide> slides,
    List<ScheduleRole> scheduleRoles,
    List<HymnBackground> hymnBackgrounds) {
  public TemplateInfo {
    Objects.requireNonNull(presentationId, "presentationId");
    slides = List.copyOf(slides);
    scheduleRoles = List.copyOf(scheduleRoles);
    hymnBackgrounds = List.copyOf(hymnBackgrounds);
  }

  /** The first slide carrying this tag. */
  public Optional<TemplateSlide> slideWithTag(String tag) {
    return slides.stream().filter(s -> s.tags().contains(tag)).findFirst();
  }
}
