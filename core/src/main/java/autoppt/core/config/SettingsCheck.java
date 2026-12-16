package autoppt.core.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The settings check of rule BR8.4: for each slide type a row of the service uses, every setting
 * that type needs, and nothing else, must be present. It neither logs nor stops the run; {@code
 * MakeSlidesRun} calls it once, before any slide is made, and stops on anything it returns.
 *
 * <p>Two facts come from the template, which this check does not read, so it reads them from the
 * slide type's tag (contract C10), the configuration's only sign of the template slide it uses: the
 * Opening Passage's slide ("autoppt:opening-passage") has no {Title}, and the Sermon Header's
 * ("autoppt:title-text 13") title is never written small (Q35 A). Every other type of a kind but
 * static and schedule has a {Title}. The fonts a measured box uses are also in the template, so a
 * measured type needs the metrics of every font fonts.yaml maps.
 */
public final class SettingsCheck {

  /** The tag of the Opening Passage's slide, which has no {Title} placeholder. */
  static final String OPENING_PASSAGE_TAG = "autoppt:opening-passage";

  /** The tag of the Sermon Header's slide, whose title is never written at titleSmallSize. */
  static final String SERMON_HEADER_TAG = "autoppt:title-text 13";

  /**
   * One setting the service needs that is not there: the file (as {@link Configuration} names it),
   * the slide type key and the setting's key. A font's value is keyed {@code
   * metrics.<font>.lineHeight} or {@code metrics.<font>.widthScale}. For a layout kind that is not
   * known, the file is slide-types.yaml and the key is the kind as written.
   */
  public record Missing(String file, String slideTypeKey, String key) {}

  private SettingsCheck() {}

  /**
   * Each missing setting and each unknown layout kind of the service's slide types, in row order,
   * each type once; empty when everything is there.
   */
  public static List<Missing> missing(ConfigurationSnapshot config, List<SlideType> serviceTypes) {
    List<Missing> missing = new ArrayList<>();
    for (SlideType type : serviceTypes.stream().distinct().toList()) {
      Optional<LayoutKind> kind = LayoutKind.of(type.layoutKind());
      if (kind.isEmpty()) {
        missing.add(new Missing(Configuration.SLIDE_TYPES, type.key(), type.layoutKind()));
      } else {
        check(config, type, kind.get(), missing);
      }
    }
    return List.copyOf(missing);
  }

  /** The settings of BR8.4's table for one type of a known kind. */
  private static void check(
      ConfigurationSnapshot config, SlideType type, LayoutKind kind, List<Missing> missing) {
    LayoutSettings layout = config.layout();
    if (hasTitle(type, kind)) {
      if (type.titleMaxLength().isEmpty()) {
        missing.add(new Missing(Configuration.SLIDE_TYPES, type.key(), "titleMaxLength"));
      }
      if (!type.tags().contains(SERMON_HEADER_TAG)) {
        need(missing, type, "titleSmallSize", layout.titleSmallSize());
      }
    }
    switch (kind) {
      case PASSAGE -> {
        need(missing, type, "verseTextStart", layout.verseTextStart());
        need(missing, type, "referenceRightIndent", layout.referenceRightIndent());
        need(missing, type, "verseGap", layout.verseGap());
      }
      case REFERENCE_PASSAGE -> {
        need(missing, type, "verseTextStart", layout.verseTextStart());
        need(missing, type, "verseGap", layout.verseGap());
      }
      case HYMN -> {
        need(missing, type, "blockGap", layout.blockGap());
        need(missing, type, "hymnSplitFrom", layout.hymnSplitFrom());
        need(missing, type, "hymnSplitTo", layout.hymnSplitTo());
      }
      case TEXT_BLOCKS -> need(missing, type, "paragraphGap", layout.paragraphGap());
      case QUOTE -> {
        need(missing, type, "referenceRightIndent", layout.referenceRightIndent());
        need(missing, type, "paragraphGap", layout.paragraphGap());
      }
      case SCHEDULE -> need(missing, type, "emptyRoleText", layout.emptyRoleText());
      case HEADER, STATIC, TITLE_ONLY -> {}
    }
    if (isMeasured(kind)) {
      need(missing, type, "safetyMargin", layout.safetyMargin());
      need(missing, type, "sideInset", layout.sideInset());
      for (String font : config.fonts().fonts().keySet().stream().sorted().toList()) {
        FontMetrics metrics = config.fonts().metrics(font);
        needFont(missing, type, "metrics." + font + ".lineHeight", metrics.lineHeight());
        needFont(missing, type, "metrics." + font + ".widthScale", metrics.widthScale());
      }
    }
  }

  /** Every kind but static and schedule writes a {Title}, except the Opening Passage's slide. */
  private static boolean hasTitle(SlideType type, LayoutKind kind) {
    return kind != LayoutKind.STATIC
        && kind != LayoutKind.SCHEDULE
        && !type.tags().contains(OPENING_PASSAGE_TAG);
  }

  /** The kinds whose text U3 measures to decide what fits on a slide. */
  private static boolean isMeasured(LayoutKind kind) {
    return switch (kind) {
      case PASSAGE, REFERENCE_PASSAGE, HYMN, TEXT_BLOCKS, QUOTE -> true;
      case HEADER, STATIC, SCHEDULE, TITLE_ONLY -> false;
    };
  }

  private static void need(
      List<Missing> missing, SlideType type, String key, Optional<?> layoutValue) {
    if (layoutValue.isEmpty()) {
      missing.add(new Missing(Configuration.LAYOUT, type.key(), key));
    }
  }

  private static void needFont(
      List<Missing> missing, SlideType type, String key, Optional<Double> fontValue) {
    if (fontValue.isEmpty()) {
      missing.add(new Missing(Configuration.FONTS, type.key(), key));
    }
  }
}
