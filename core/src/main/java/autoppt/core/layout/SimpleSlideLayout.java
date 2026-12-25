package autoppt.core.layout;

import autoppt.core.config.FontMap;
import autoppt.core.config.LayoutKind;
import autoppt.core.config.LayoutSettings;
import autoppt.core.dates.ServiceDate;
import autoppt.core.dates.ServiceDates;
import autoppt.core.layout.LayoutException.Reason;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.RowId;
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.StyledRange;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * The simple slides (functional-spec W5; BR7.1, BR7.2, BR7.5 to BR7.7).
 *
 * <ul>
 *   <li>A header (Sunday Service, Worship) writes its title in {Title} and the service date in
 *       {Text}, "September 27th, 2026" with the ending raised.
 *   <li>The Sermon Header, the first slide of the sermon layout kind, writes the sermon title and
 *       the speaker, and no date; the run adds the passage slides after it (Changed 2026-12-25,
 *       u4-service-builder code-generation, Step 20 feedback 3: it was a header with the editor
 *       sermon-header).
 *   <li>Next week's schedule writes each of the template's roles, or emptyRoleText for an empty
 *       one, and next week's date in {Date}.
 *   <li>Chinese Monthly Scripture writes only its title, leaves {Text} empty and puts the reminder
 *       in the slide's speaker notes.
 *   <li>A static type's slides are each of its tags in order, with nothing changed.
 * </ul>
 *
 * <p>Every title is fitted by the title rules ({@link Titles}); {Text} never moves.
 */
public final class SimpleSlideLayout {

  /** The Chinese Monthly Scripture slide's speaker note (FR11.2; the F12 note's wording). */
  public static final String CHINESE_REMINDER =
      "This slide is made with an empty body. Add the Chinese verse picture in Google Slides after"
          + " making the slides.";

  private static final String TITLE = "{Title}";
  private static final String TEXT = "{Text}";
  private static final String DATE = "{Date}";

  private final LayoutSettings settings;
  private final Titles titles;

  /** A layout that fits titles with {@code measurer}, using the layout values and the font map. */
  public SimpleSlideLayout(TextMeasurer measurer, LayoutSettings settings, FontMap fonts) {
    this.settings = settings;
    this.titles = new Titles(measurer, settings, fonts);
  }

  /**
   * The row's slides.
   *
   * @param kind {@code HEADER}, {@code SCHEDULE}, {@code TITLE_ONLY}, {@code STATIC} or {@code
   *     SERMON}, which gives the Sermon Header slide only (Changed 2026-12-25, u4-service-builder
   *     code-generation, Step 20 feedback 3)
   * @param tags the slide type's tags; a static type may have several, the others one
   * @param title the row's title as typed; not used for {@code SCHEDULE} and {@code STATIC}
   * @param titleSmallScale the slide type's titleSmallScale, used for a title on 2 lines (Q13); not
   *     used for the Sermon Header, whose title is never measured
   * @param speaker the Sermon Header's speaker; not used for the other kinds
   * @param roles each role's name by its placeholder key; used for {@code SCHEDULE} only
   * @throws LayoutException with the plain reason when a title cannot be measured or a setting is
   *     missing
   */
  public PlannedRow layout(
      RowId row,
      LayoutKind kind,
      List<String> tags,
      String title,
      OptionalDouble titleSmallScale,
      String speaker,
      Map<String, String> roles,
      ServiceDate date,
      TemplateInfo template)
      throws LayoutException {
    List<PlannedSlide> slides =
        switch (kind) {
          case HEADER -> List.of(header(tags.getFirst(), title, titleSmallScale, date, template));
          case SERMON -> List.of(sermonHeader(tags.getFirst(), title, speaker, template));
          case SCHEDULE -> List.of(schedule(tags.getFirst(), roles, date, template));
          case TITLE_ONLY -> List.of(titleOnly(tags.getFirst(), title, titleSmallScale, template));
          case STATIC -> tags.stream().map(SimpleSlideLayout::copied).toList();
          case PASSAGE, REFERENCE_PASSAGE, HYMN, TEXT_BLOCKS, QUOTE ->
              throw new IllegalArgumentException("not a simple slide kind: " + kind);
        };
    return new PlannedRow(row, slides);
  }

  /** The Sermon Header: its title never measured, the speaker in {Text}, and no date. */
  private PlannedSlide sermonHeader(String tag, String title, String speaker, TemplateInfo template)
      throws LayoutException {
    slide(tag, template);
    Titles.Title written = titles.unmeasured(title);
    return planned(tag, Map.of(TITLE, written.text(), TEXT, speaker), List.of(), "", written);
  }

  private PlannedSlide header(
      String tag,
      String title,
      OptionalDouble titleSmallScale,
      ServiceDate date,
      TemplateInfo template)
      throws LayoutException {
    Titles.Title fitted = titles.fit(title, titleSmallScale, slide(tag, template));
    String dateText = date.headerText();
    StyledRange ending = ServiceDates.endingRange(date.serviceDate(), TEXT, 0);
    return planned(tag, Map.of(TITLE, fitted.text(), TEXT, dateText), List.of(ending), "", fitted);
  }

  private PlannedSlide schedule(
      String tag, Map<String, String> roles, ServiceDate date, TemplateInfo template)
      throws LayoutException {
    String empty =
        settings
            .emptyRoleText()
            .orElseThrow(
                () -> new LayoutException(Reason.BOX_SIZE_MISSING, "missing=emptyRoleText"));
    Map<String, String> replacements = new HashMap<>();
    for (ScheduleRole role : template.scheduleRoles()) {
      String name = roles.getOrDefault(role.placeholderKey(), "").strip();
      replacements.put(role.placeholderKey(), name.isEmpty() ? empty : name);
    }
    replacements.put(DATE, ServiceDates.text(date.nextWeekDate()));
    StyledRange ending = ServiceDates.endingRange(date.nextWeekDate(), DATE, 0);
    return planned(tag, replacements, List.of(ending), "", noTitle());
  }

  private PlannedSlide titleOnly(
      String tag, String title, OptionalDouble titleSmallScale, TemplateInfo template)
      throws LayoutException {
    Titles.Title fitted = titles.fit(title, titleSmallScale, slide(tag, template));
    return planned(
        tag, Map.of(TITLE, fitted.text(), TEXT, ""), List.of(), CHINESE_REMINDER, fitted);
  }

  private static PlannedSlide copied(String tag) {
    return planned(tag, Map.of(), List.of(), "", noTitle());
  }

  private static TemplateSlide slide(String tag, TemplateInfo template) throws LayoutException {
    return template
        .slideWithTag(tag)
        .orElseThrow(() -> new LayoutException(Reason.TAG_MISSING, "tag=" + tag));
  }

  private static Titles.Title noTitle() {
    return new Titles.Title("", OptionalDouble.empty());
  }

  private static PlannedSlide planned(
      String tag,
      Map<String, String> replacements,
      List<StyledRange> styles,
      String notes,
      Titles.Title title) {
    // Only a hymn moves {Text} for a 2-line title (BR6.2), so the shift is always 0.
    return new PlannedSlide(
        tag, OptionalInt.empty(), replacements, new ArrayList<>(styles), notes, title.size(), 0);
  }
}
