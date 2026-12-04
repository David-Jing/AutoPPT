package autoppt.core.model;

import java.util.Objects;

/** The object id of one slide in a copy (contract C5). */
public record SlideRef(String objectId) {
  public SlideRef {
    Objects.requireNonNull(objectId, "objectId");
  }
}
