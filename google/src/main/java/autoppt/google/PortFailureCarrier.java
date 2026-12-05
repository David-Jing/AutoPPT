package autoppt.google;

import autoppt.core.ports.PortFailure;
import java.io.IOException;

/**
 * Carries a {@link PortFailure} through the Google client library, whose request initializer may
 * throw only {@link IOException}; for example a {@code KeyRejected} from the access-token refresh.
 * {@link GoogleFailures} unwraps it.
 */
final class PortFailureCarrier extends IOException {

  private static final long serialVersionUID = 1L;

  private final transient PortFailure failure;

  PortFailureCarrier(PortFailure failure) {
    super(failure.getMessage(), failure);
    this.failure = failure;
  }

  PortFailure failure() {
    return failure;
  }
}
