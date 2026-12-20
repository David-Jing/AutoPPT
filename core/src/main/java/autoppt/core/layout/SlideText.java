package autoppt.core.layout;

import java.util.Locale;

/**
 * The fixed text the layouts write on the slides, in one place so a test can check it (S6,
 * NFR18.1). The Chinese Monthly Scripture reminder is {@link SimpleSlideLayout#CHINESE_REMINDER}.
 */
public final class SlideText {

  /** Before a passage's reference line: "—John 3:16" (BR2.7). */
  public static final String REFERENCE_DASH = "\u2014";

  /** Before the Spiritual Wisdom source line: "— Thomas à Kempis" (BR5.5). */
  public static final String SOURCE_DASH = "\u2014 ";

  /** At the end of a title cut to fit on 2 lines (BR6.2). */
  public static final String ELLIPSIS = "\u2026";

  /** What a hymn title is measured with, whatever the hymn's slide count (BR4.5). */
  public static final String MEASURED_HYMN_COUNTER = " (9/9)";

  /** The endings of a date's day: "September 21st, 2026" (BR7.2). */
  public static final String ST = "st";

  public static final String ND = "nd";
  public static final String RD = "rd";
  public static final String TH = "th";

  private static final String HYMN_COUNTER = " (%d/%d)";

  private SlideText() {}

  /** A hymn slide's counter after its title: " (2/5)" (BR4.4). */
  public static String hymnCounter(int slide, int slides) {
    return String.format(Locale.ROOT, HYMN_COUNTER, slide, slides);
  }
}
