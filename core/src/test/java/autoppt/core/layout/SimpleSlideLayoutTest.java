package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.config.EditorKind;
import autoppt.core.config.FontMap;
import autoppt.core.config.FontMetrics;
import autoppt.core.config.LayoutKind;
import autoppt.core.config.LayoutSettings;
import autoppt.core.dates.ServiceDate;
import autoppt.core.dates.ServiceDates;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Placeholder;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.RowId;
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.Style;
import autoppt.core.model.StyledRange;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The simple slides (plan Step 10; W5, BR7.1, BR7.2, BR7.5 to BR7.7, BR6.1, BR6.2): headers, the
 * sermon header, next week's schedule, Chinese Monthly Scripture and static slides.
 */
class SimpleSlideLayoutTest {

  private static final String HEADER = "autoppt:title-text 1";
  private static final String SERMON = "autoppt:title-text 13";
  private static final String CHINESE = "autoppt:title-text 2";
  private static final String SCHEDULE = "autoppt:schedule";
  private static final String FAMILY = TextMeasurer.BUNDLED_FAMILY;
  private static final RowId ROW = new RowId("s1");
  private static final double TITLE_SIZE = 40;
  private static final double SMALL = 32;

  /** The type's titleSmallScale (Q13): 40 pt times 0.8 gives SMALL. */
  private static final OptionalDouble SCALE = OptionalDouble.of(0.8);

  private static final Optional<String> GOTHIC = Optional.of("Century Gothic");

  /** Sunday 20 September 2026; next week is the 27th. */
  private static final ServiceDate DATE =
      new ServiceDate(
          LocalDate.of(2026, 9, 20),
          LocalDate.of(2026, 9, 27),
          ServiceDates.text(LocalDate.of(2026, 9, 20)));

  private static final FontMap FONTS =
      new FontMap(
          Map.of("Century Gothic", FAMILY),
          Map.of("Century Gothic", new FontMetrics(Optional.of(1.25), Optional.of(1.0))));

  private final TextMeasurer measurer = TextMeasurer.bundled();

  private static LayoutSettings settings(Optional<String> emptyRoleText) {
    return new LayoutSettings(
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.of(0.0),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        emptyRoleText);
  }

  private SimpleSlideLayout layout() {
    return new SimpleSlideLayout(measurer, settings(Optional.of("N/A")), FONTS);
  }

  private static TemplateSlide titled(String tag, double titleWidth) {
    Placeholder title =
        new Placeholder("{Title}", Optional.of(new BoxSize(titleWidth, 60, TITLE_SIZE)), GOTHIC);
    Placeholder text = new Placeholder("{Text}", Optional.of(new BoxSize(2000, 400, 28)), GOTHIC);
    return new TemplateSlide(tag, List.of(tag), List.of(title, text), Set.of());
  }

  private static TemplateInfo template(double titleWidth) {
    TemplateSlide schedule = new TemplateSlide("sch", List.of(SCHEDULE), List.of(), Set.of());
    return new TemplateInfo(
        "t",
        List.of(
            titled(HEADER, titleWidth),
            titled(SERMON, titleWidth),
            titled(CHINESE, titleWidth),
            schedule),
        List.of(
            new ScheduleRole("Presider", "{Presider}"), new ScheduleRole("Pianist", "{Pianist}")),
        List.of());
  }

  private PlannedRow header(String title, double titleWidth) throws LayoutException {
    return layout()
        .layout(
            ROW,
            LayoutKind.HEADER,
            HEADER_EDITOR,
            List.of(HEADER),
            title,
            SCALE,
            "",
            Map.of(),
            DATE,
            template(titleWidth));
  }

  private static final Optional<EditorKind> HEADER_EDITOR = Optional.of(EditorKind.HEADER);
  private static final Optional<EditorKind> SERMON_EDITOR = Optional.of(EditorKind.SERMON_HEADER);

  @Test
  void aHeaderWritesItsTitleInCapitalsAndTheServiceDateWithTheEndingRaised()
      throws LayoutException {
    PlannedSlide slide = header("Sunday Service", 2000).slides().getFirst();

    assertThat(slide.templateTag()).isEqualTo(HEADER);
    assertThat(slide.replacements())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of("{Title}", "SUNDAY SERVICE", "{Text}", "September 20th, 2026"));
    assertThat(slide.styledRanges())
        .containsExactly(new StyledRange("{Text}", 12, 14, new Style.Superscript()));
    assertThat(slide.notes()).isEmpty();
    assertThat(slide.titleSize()).isEmpty();
    assertThat(slide.textBoxTopShift()).isZero();
  }

  @Test
  void aHeaderTitleOnTwoLinesIsWrittenAtTheSmallSizeAndTextDoesNotMove() throws LayoutException {
    double box =
        Math.max(
                measurer.width(FAMILY, "WORSHIP AND", SMALL),
                measurer.width(FAMILY, "PRAISE", SMALL))
            + 1;

    PlannedSlide slide = header("Worship and praise", box).slides().getFirst();

    assertThat(slide.replacements()).containsEntry("{Title}", "WORSHIP AND PRAISE");
    assertThat(slide.titleSize()).hasValue(SMALL);
    assertThat(slide.textBoxTopShift()).isZero();
  }

  @Test
  void theSermonHeaderWritesTheSpeakerWithNoDateAndItsTitleIsNeverSmall() throws LayoutException {
    String title = "the sermon title that is much longer than a narrow title box";

    PlannedSlide slide =
        layout()
            .layout(
                ROW,
                LayoutKind.HEADER,
                SERMON_EDITOR,
                List.of(SERMON),
                title,
                OptionalDouble.empty(),
                "Pastor Lee",
                Map.of(),
                DATE,
                template(50))
            .slides()
            .getFirst();

    assertThat(slide.templateTag()).isEqualTo(SERMON);
    assertThat(slide.replacements())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of("{Title}", title.toUpperCase(java.util.Locale.ROOT), "{Text}", "Pastor Lee"));
    assertThat(slide.styledRanges()).isEmpty();
    assertThat(slide.titleSize()).isEmpty();
  }

  // The Sermon Header is known by its editor, not by the tag autoppt:title-text 13 (Q12 A;
  // Changed 2026-12-25, u4-service-builder code-generation, Step 2).

  @Test
  void theSermonHeaderIsKnownByItsEditorWhateverItsTag() throws LayoutException {
    PlannedSlide slide =
        layout()
            .layout(
                ROW,
                LayoutKind.HEADER,
                SERMON_EDITOR,
                List.of(HEADER),
                "the sermon title that is much longer than a narrow title box",
                OptionalDouble.empty(),
                "Pastor Lee",
                Map.of(),
                DATE,
                template(50))
            .slides()
            .getFirst();

    assertThat(slide.templateTag()).isEqualTo(HEADER);
    assertThat(slide.replacements()).containsEntry("{Text}", "Pastor Lee");
    assertThat(slide.styledRanges()).isEmpty();
    assertThat(slide.titleSize()).isEmpty();
  }

  @Test
  void aHeaderEditorOnTheTitleText13SlideIsAnOrdinaryHeaderWithTheDate() throws LayoutException {
    PlannedSlide slide =
        layout()
            .layout(
                ROW,
                LayoutKind.HEADER,
                HEADER_EDITOR,
                List.of(SERMON),
                "Sunday Service",
                SCALE,
                "Pastor Lee",
                Map.of(),
                DATE,
                template(2000))
            .slides()
            .getFirst();

    assertThat(slide.replacements())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of("{Title}", "SUNDAY SERVICE", "{Text}", "September 20th, 2026"));
  }

  @Test
  void aHeaderWithNoEditorWritesTheDate() throws LayoutException {
    PlannedSlide slide =
        layout()
            .layout(
                ROW,
                LayoutKind.HEADER,
                Optional.empty(),
                List.of(HEADER),
                "Sunday Service",
                SCALE,
                "",
                Map.of(),
                DATE,
                template(2000))
            .slides()
            .getFirst();

    assertThat(slide.replacements()).containsEntry("{Text}", "September 20th, 2026");
  }

  @Test
  void theScheduleWritesEachRoleTheEmptyRoleTextAndNextWeeksDate() throws LayoutException {
    PlannedSlide slide =
        layout()
            .layout(
                ROW,
                LayoutKind.SCHEDULE,
                Optional.of(EditorKind.SCHEDULE),
                List.of(SCHEDULE),
                "",
                OptionalDouble.empty(),
                "",
                Map.of("{Presider}", "Grace", "{Pianist}", "  "),
                DATE,
                template(2000))
            .slides()
            .getFirst();

    assertThat(slide.replacements())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of("{Presider}", "Grace", "{Pianist}", "N/A", "{Date}", "September 27th, 2026"));
    assertThat(slide.styledRanges())
        .containsExactly(new StyledRange("{Date}", 12, 14, new Style.Superscript()));
    assertThat(slide.notes()).isEmpty();
  }

  @Test
  void aScheduleWithNoEmptyRoleTextCannotBeMeasured() {
    SimpleSlideLayout noText = new SimpleSlideLayout(measurer, settings(Optional.empty()), FONTS);

    assertThatThrownBy(
            () ->
                noText.layout(
                    ROW,
                    LayoutKind.SCHEDULE,
                    Optional.of(EditorKind.SCHEDULE),
                    List.of(SCHEDULE),
                    "",
                    OptionalDouble.empty(),
                    "",
                    Map.of(),
                    DATE,
                    template(2000)))
        .isInstanceOfSatisfying(
            LayoutException.class, e -> assertThat(e.detail()).isEqualTo("missing=emptyRoleText"))
        .hasMessage("Couldn't measure the slide. Ask the developer.");
  }

  @Test
  void chineseMonthlyScriptureHasOnlyItsTitleAnEmptyTextAndTheReminderInItsNotes()
      throws LayoutException {
    PlannedSlide slide =
        layout()
            .layout(
                ROW,
                LayoutKind.TITLE_ONLY,
                Optional.of(EditorKind.TITLE_ONLY),
                List.of(CHINESE),
                "\u672C\u6708\u91D1\u53E5",
                SCALE,
                "",
                Map.of(),
                DATE,
                template(2000))
            .slides()
            .getFirst();

    assertThat(slide.replacements())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of("{Title}", "\u672C\u6708\u91D1\u53E5", "{Text}", ""));
    assertThat(slide.notes()).isEqualTo(SimpleSlideLayout.CHINESE_REMINDER);
    assertThat(SimpleSlideLayout.CHINESE_REMINDER)
        .isEqualTo(
            "This slide is made with an empty body. Add the Chinese verse picture in Google Slides"
                + " after making the slides.");
  }

  @Test
  void staticSlidesAreEachTagInOrderWithNothingChanged() throws LayoutException {
    List<String> tags = List.of("autoppt:static creed 1", "autoppt:static creed 2");

    PlannedRow row =
        layout()
            .layout(
                ROW,
                LayoutKind.STATIC,
                Optional.empty(),
                tags,
                "",
                OptionalDouble.empty(),
                "",
                Map.of(),
                DATE,
                template(2000));

    assertThat(row.slides()).extracting(PlannedSlide::templateTag).containsExactlyElementsOf(tags);
    for (PlannedSlide slide : row.slides()) {
      assertThat(slide.replacements()).isEmpty();
      assertThat(slide.styledRanges()).isEmpty();
      assertThat(slide.notes()).isEmpty();
    }
  }

  @Test
  void aKindThatIsNotASimpleSlideIsRefused() {
    assertThatThrownBy(
            () ->
                layout()
                    .layout(
                        ROW,
                        LayoutKind.PASSAGE,
                        Optional.of(EditorKind.PASSAGE),
                        List.of(HEADER),
                        "",
                        SCALE,
                        "",
                        Map.of(),
                        DATE,
                        template(2000)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
