package autoppt.core.layout;

import autoppt.core.config.LayoutKind;
import autoppt.core.config.SettingsCheck;
import autoppt.core.config.SlideType;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * What each layout kind needs on its template slides: one fixed table, beside the layouts because
 * it follows what they write into and measure. A change to a layout's placeholders belongs here
 * too.
 *
 * @param placeholders the placeholders the slide needs, {Title}, {Text} and {Date} in that order
 * @param scheduleRole whether the slide needs at least one schedule role in its table
 */
public record KindNeeds(List<Need> placeholders, boolean scheduleRole) {

  /**
   * One placeholder a slide needs.
   *
   * @param placeholder the placeholder as written in the template, such as "{Title}"
   * @param measured whether a layout measures it, so it needs a box size and a font
   * @param tableCellAllowed whether it may be written in a table cell instead of a text box
   */
  public record Need(String placeholder, boolean measured, boolean tableCellAllowed) {}

  private static final String TITLE = "{Title}";
  private static final String TEXT = "{Text}";
  private static final String DATE = "{Date}";

  /** The order {@link #and} lists placeholders in. */
  private static final List<String> ORDER = List.of(TITLE, TEXT, DATE);

  private static final Need MEASURED_TITLE = new Need(TITLE, true, false);
  private static final Need MEASURED_TEXT = new Need(TEXT, true, false);

  private static final KindNeeds NOTHING = new KindNeeds(List.of(), false);
  private static final KindNeeds BOTH_MEASURED =
      new KindNeeds(List.of(MEASURED_TITLE, MEASURED_TEXT), false);
  private static final KindNeeds TEXT_NOT_MEASURED =
      new KindNeeds(List.of(MEASURED_TITLE, new Need(TEXT, false, false)), false);
  private static final KindNeeds SERMON_HEADER =
      new KindNeeds(List.of(new Need(TITLE, false, false), new Need(TEXT, false, false)), false);

  public KindNeeds {
    placeholders = List.copyOf(placeholders);
  }

  /**
   * What the slide tagged {@code tag} needs for {@code type}: {@code tag} is one of the type's tags
   * or its passageTag. Nothing for a tag the type's kind writes nothing on, and for a layout kind
   * that is not known, which {@link SettingsCheck} reports.
   */
  public static KindNeeds of(SlideType type, String tag) {
    return LayoutKind.of(type.layoutKind()).map(kind -> of(kind, type, tag)).orElse(NOTHING);
  }

  private static KindNeeds of(LayoutKind kind, SlideType type, String tag) {
    return switch (kind) {
      // With hasTitle missing, which SettingsCheck reports, only {Text} is asked for, so the
      // template check does not also report a {Title} problem that is really the missing setting.
      case PASSAGE ->
          type.hasTitle().orElse(false)
              ? BOTH_MEASURED
              : new KindNeeds(List.of(MEASURED_TEXT), false);
      case REFERENCE_PASSAGE, HYMN, TEXT_BLOCKS, QUOTE -> BOTH_MEASURED;
      case HEADER, TITLE_ONLY -> TEXT_NOT_MEASURED;
      // The Sermon Header on the type's tag, the reference-titled passage slides on passageTag.
      case SERMON -> {
        KindNeeds header = type.tags().contains(tag) ? SERMON_HEADER : NOTHING;
        yield type.passageTag().filter(tag::equals).isPresent()
            ? header.and(BOTH_MEASURED)
            : header;
      }
      case SCHEDULE -> new KindNeeds(List.of(new Need(DATE, false, true)), true);
      case STATIC -> NOTHING;
    };
  }

  /**
   * Everything either needs, for a tag several types share: a placeholder is measured when either
   * measures it, and may be in a table cell only when both allow it.
   */
  public KindNeeds and(KindNeeds other) {
    List<Need> all = new ArrayList<>();
    for (String placeholder : ORDER) {
      Stream.concat(placeholders.stream(), other.placeholders.stream())
          .filter(need -> need.placeholder().equals(placeholder))
          .reduce(
              (one, two) ->
                  new Need(
                      placeholder,
                      one.measured() || two.measured(),
                      one.tableCellAllowed() && two.tableCellAllowed()))
          .ifPresent(all::add);
    }
    return new KindNeeds(all, scheduleRole || other.scheduleRole);
  }
}
