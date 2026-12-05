package autoppt.core.model;

import java.net.URI;
import java.util.Objects;

/**
 * A copy of the template in the user's Drive (contract C5).
 *
 * @param slidesId the Drive file id
 * @param link the link that opens it in the browser
 * @param state the app marker: in progress until the run finished
 */
public record SlidesFile(String slidesId, URI link, State state) {

  /** The value of the Drive app property {@code autoppt} (contract C10). */
  public enum State {
    /** {@code autoppt=in-progress}: the copy is being written and is not yet a finished PPT. */
    IN_PROGRESS,
    /** {@code autoppt=slides}: the run finished this PPT. */
    FINISHED
  }

  public SlidesFile {
    Objects.requireNonNull(slidesId, "slidesId");
    Objects.requireNonNull(link, "link");
    Objects.requireNonNull(state, "state");
  }
}
