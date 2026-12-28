package autoppt.core.check;

import java.util.Objects;

/**
 * A heads-up about the template that never makes the check fail (BR1.3).
 *
 * @param slideNumber the template slide, counted from 1
 * @param tag the tag as written in the slide's speaker notes
 */
public record Notice(Kind kind, int slideNumber, String tag) {
  public Notice {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(tag, "tag");
    if (slideNumber < 1) {
      throw new IllegalArgumentException("slide numbers count from 1");
    }
  }

  public enum Kind {
    /** An autoppt tag no slide type names. */
    TAG_UNUSED
  }
}
