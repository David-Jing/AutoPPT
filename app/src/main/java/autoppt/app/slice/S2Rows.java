package autoppt.app.slice;

import autoppt.core.model.RowId;
import autoppt.core.run.RunRequest.Row;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Developer only (U3 spike S2, Q15): the Announcements and Spiritual Wisdom rows the slice window
 * adds after the typed passage row, so one Make slides makes the whole S2 PPT. Only the Gradle
 * {@code run} task sets {@link #PROPERTY}, from {@code -Ps2Rows}; the packaged app never does.
 */
final class S2Rows {

  /** The JVM property that turns the rows on. */
  static final String PROPERTY = "autoppt.dev.s2Rows";

  static final String ANNOUNCEMENTS =
      """
      Welcome to everyone joining us this morning.

      9. Bible study meets on Wednesday at 7:30 pm in the fellowship hall.
      10. The church picnic is on Saturday, October 3rd, at Riverside Park. Bring a dish to share \
      and a folding chair, and sign up at the welcome table so we know how many people are coming.
      """;

  static final String QUOTE = "We must accept finite disappointment, but never lose infinite hope.";

  static final String SOURCE = "Martin Luther King Jr.";

  private S2Rows() {}

  /** Whether the developer asked for the rows. */
  static boolean on() {
    return Boolean.getBoolean(PROPERTY);
  }

  static List<Row> rows() {
    return List.of(
        text("s2-announcements", "announcements", "Announcements", ANNOUNCEMENTS, ""),
        text(
            "s2-spiritual-wisdom",
            "spiritual-wisdom",
            "Spiritual Wisdom and Profound Sayings",
            QUOTE,
            SOURCE));
  }

  private static Row text(String id, String type, String title, String text, String source) {
    return new Row(new RowId(id), type, title, "", Optional.empty(), text, source, Map.of(), "");
  }
}
