package autoppt.core.run;

import autoppt.core.config.SlideType;
import autoppt.core.dates.ServiceDate;
import autoppt.core.layout.TextBlockLayout;
import autoppt.core.model.Hymn;
import autoppt.core.model.RowId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One Make slides run: the template, the service date and every row of the service, in list order
 * (functional-spec W6; U3 plan Step 11).
 *
 * @param templateId the template to copy
 * @param serviceDate the service's date, for the headers and next week's schedule
 * @param rows the rows in list order; at least one
 * @param deleteLastWeeks "Delete last week's slides when I make new ones", read from UserSettings
 *     when the request is built (R14, R24; Changed 2026-12-25, u4-service-builder code-generation,
 *     Step 7)
 */
public record RunRequest(
    String templateId, ServiceDate serviceDate, List<Row> rows, boolean deleteLastWeeks) {
  public RunRequest {
    Objects.requireNonNull(templateId, "templateId");
    Objects.requireNonNull(serviceDate, "serviceDate");
    rows = List.copyOf(rows);
    if (rows.isEmpty()) {
      throw new IllegalArgumentException("a run needs a row");
    }
  }

  /**
   * One row of the service. Each field a slide type does not use is empty.
   *
   * @param id the row's id
   * @param slideType the row's slide type key in slide-types.yaml
   * @param title the title as typed; written only where the template slide has a {Title}
   * @param passage a passage row's field as typed
   * @param hymn a hymn row's hymn, as the operator chose it, any local edit applied (U3 Q10)
   * @param text a catechism or quote row's Markdown; the service builder gives a text-blocks row
   *     none, only its items (Changed 2026-12-25, u4-service-builder code-generation, Step 20
   *     review fixes)
   * @param source a quote's source; blank for none
   * @param roles a schedule row's names by role placeholder key
   * @param speaker a sermon row's speaker (Changed 2026-12-25, u4-service-builder code-generation,
   *     Step 20 feedback 3)
   * @param items a text-blocks editor row's items, each the Markdown of its own slides, with its
   *     number when the type numbers them. Empty for other rows (Changed 2026-12-25,
   *     u4-service-builder code-generation, Step 20 feedback 5)
   */
  public record Row(
      RowId id,
      String slideType,
      String title,
      String passage,
      Optional<Hymn> hymn,
      String text,
      String source,
      Map<String, String> roles,
      String speaker,
      List<String> items) {
    public Row {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(slideType, "slideType");
      Objects.requireNonNull(title, "title");
      Objects.requireNonNull(passage, "passage");
      Objects.requireNonNull(hymn, "hymn");
      Objects.requireNonNull(text, "text");
      Objects.requireNonNull(source, "source");
      roles = Map.copyOf(roles);
      Objects.requireNonNull(speaker, "speaker");
      items = List.copyOf(items);
    }

    /**
     * Whether the row has nothing to make: a row of a text-blocks editor type (Announcements,
     * Supplications) with no item that has text. It needs no template slide, is not laid out or
     * written, and ends Done; a service of only such rows makes no PPT, and Make slides is off for
     * it. Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12. "Has text" is
     * {@link TextBlockLayout#hasVisibleText} (Changed 2026-12-25, u4-service-builder
     * code-generation, Step 20 review fixes).
     */
    public boolean makesNoSlides(SlideType type) {
      return type.hasTextBlocksEditor()
          && !TextBlockLayout.hasVisibleText(text)
          && items.stream().noneMatch(TextBlockLayout::hasVisibleText);
    }

    /** A passage row: its type, its title and its passage field. */
    public static Row passage(RowId id, String slideType, String title, String passage) {
      return new Row(
          id, slideType, title, passage, Optional.empty(), "", "", Map.of(), "", List.of());
    }
  }
}
