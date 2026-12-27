package autoppt.core.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The settings check of rule BR8.4: app.yaml's pptName, and for each slide type a row of the
 * service uses, every setting that type needs, and nothing else, must be present. It neither logs
 * nor stops the run; {@code MakeSlidesRun} calls it once, before any slide is made, and stops on
 * anything it returns. (pptName added 2026-12-26, u4-service-builder code-generation, Step 20
 * feedback 26-27.)
 *
 * <p>One fact comes from the template, which this check does not read, so it reads it from the
 * slide type's tag (contract C10), the configuration's only sign of the template slide it uses: the
 * Opening Passage's slide ("autoppt:opening-passage") has no {Title}. Every other type of a kind
 * but static and schedule has a {Title}. The fonts a box uses are also in the template, so each
 * font value is needed for every font fonts.yaml maps, and only where it is used (Step 3 Q1 C): a
 * kind whose body text is paged needs the height values (safetyMargin, lineHeight) and the width
 * values (sideInset, widthScale); a type whose title is measured, every type that needs
 * titleSmallScale (U3 Q13), needs the width values. Every type also needs its name, and a type
 * whose editor is text-blocks its numberedItems (Changed 2026-12-25, u4-service-builder
 * code-generation, Step 1).
 *
 * <p>The sermon makes a header slide, whose title is never written small, then passage slides like
 * a reference-titled passage, whose reference titles are measured. So it needs titleSmallScale, the
 * values a reference-titled passage needs, and its passageTag (Changed 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 3). Whether each tag is in the template is
 * found by the layout when the row is made.
 *
 * <p>Every type that lays out passages (passage, reference-passage and the sermon) needs both
 * verseNumberGap and wideVerseNumberGap, since no passage has been fetched yet and either may be
 * the one its verse numbers ask for (Changed 2026-12-26, u4-service-builder code-generation,
 * passage layout feedback 32-33).
 */
public final class SettingsCheck {

  /** The tag of the Opening Passage's slide, which has no {Title} placeholder. */
  public static final String OPENING_PASSAGE_TAG = "autoppt:opening-passage";

  /**
   * One setting the service needs that is not there: the file (as {@link Configuration} names it),
   * the slide type key and the setting's key. A font's value is keyed {@code
   * metrics.<font>.lineHeight} or {@code metrics.<font>.widthScale}. For a layout kind that is not
   * known, the file is slide-types.yaml and the key is the kind as written. For app.yaml's pptName,
   * which belongs to no slide type, the slide type key is empty (Added 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 26-27).
   */
  public record Missing(String file, String slideTypeKey, String key) {}

  private SettingsCheck() {}

  /**
   * A missing pptName first, then each missing setting and each unknown layout kind of the
   * service's slide types, in row order, each type once; empty when everything is there. (Changed
   * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27.)
   */
  public static List<Missing> missing(ConfigurationSnapshot config, List<SlideType> serviceTypes) {
    List<Missing> missing = new ArrayList<>();
    if (config.app().pptName().isEmpty()) {
      missing.add(new Missing(Configuration.APP, "", "pptName"));
    }
    for (SlideType type : serviceTypes.stream().distinct().toList()) {
      // Every type needs its name, and a type whose editor is text-blocks its numberedItems,
      // whatever its layout kind (Q9 A, Q10 A; Changed 2026-12-25, u4-service-builder
      // code-generation, Step 1).
      if (type.name().isEmpty()) {
        missing.add(new Missing(Configuration.SLIDE_TYPES, type.key(), "name"));
      }
      if (type.hasTextBlocksEditor() && type.numberedItems().isEmpty()) {
        missing.add(new Missing(Configuration.SLIDE_TYPES, type.key(), "numberedItems"));
      }
      Optional<LayoutKind> kind = LayoutKind.of(type.layoutKind());
      // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3.
      boolean sermon = type.hasSermonEditor() || kind.filter(LayoutKind.SERMON::equals).isPresent();
      if (sermon && type.passageTag().isEmpty()) {
        missing.add(new Missing(Configuration.SLIDE_TYPES, type.key(), "passageTag"));
      }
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
    boolean titleIsMeasured = hasTitle(type, kind);
    if (hasTitle(type, kind) && type.titleMaxLength().isEmpty()) {
      missing.add(new Missing(Configuration.SLIDE_TYPES, type.key(), "titleMaxLength"));
    }
    if (titleIsMeasured && type.titleSmallScale().isEmpty()) {
      missing.add(new Missing(Configuration.SLIDE_TYPES, type.key(), "titleSmallScale"));
    }
    switch (kind) {
      case PASSAGE -> {
        need(missing, type, "verseTextStart", layout.verseTextStart());
        need(missing, type, "verseNumberScale", layout.verseNumberScale());
        // Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33:
        // the verse number gaps, here and below.
        need(missing, type, "verseNumberGap", layout.verseNumberGap());
        need(missing, type, "wideVerseNumberGap", layout.wideVerseNumberGap());
        need(missing, type, "referenceRightIndent", layout.referenceRightIndent());
        need(missing, type, "verseGap", layout.verseGap());
      }
      case REFERENCE_PASSAGE, SERMON -> {
        need(missing, type, "verseTextStart", layout.verseTextStart());
        need(missing, type, "verseNumberScale", layout.verseNumberScale());
        need(missing, type, "verseNumberGap", layout.verseNumberGap());
        need(missing, type, "wideVerseNumberGap", layout.wideVerseNumberGap());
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
    List<String> fonts = config.fonts().fonts().keySet().stream().sorted().toList();
    if (isPaged(kind)) {
      need(missing, type, "safetyMargin", layout.safetyMargin());
      for (String font : fonts) {
        FontMetrics metrics = config.fonts().metrics(font);
        needFont(missing, type, "metrics." + font + ".lineHeight", metrics.lineHeight());
      }
    }
    if (isPaged(kind) || titleIsMeasured) {
      need(missing, type, "sideInset", layout.sideInset());
      for (String font : fonts) {
        FontMetrics metrics = config.fonts().metrics(font);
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

  /**
   * The kinds whose body text U3 pages: it measures height and width to decide what fits on a
   * slide. A title is measured by width only (one line, else two at the small size).
   */
  private static boolean isPaged(LayoutKind kind) {
    return switch (kind) {
      case PASSAGE, REFERENCE_PASSAGE, HYMN, TEXT_BLOCKS, QUOTE, SERMON -> true;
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
