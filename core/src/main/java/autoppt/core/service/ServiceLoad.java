package autoppt.core.service;

import java.util.Objects;
import java.util.Optional;

/**
 * What {@link ServiceStore#load()} found: the saved service, no file, or a file that could not be
 * read or was corrupt.
 *
 * @param service the saved service; empty for no file or an unreadable one
 * @param recovered the file could not be read or was corrupt, and was deleted when possible, so the
 *     main window says once that a new service was started
 */
public record ServiceLoad(Optional<ServiceSnapshot> service, boolean recovered) {
  public ServiceLoad {
    Objects.requireNonNull(service, "service");
  }

  public static ServiceLoad none() {
    return new ServiceLoad(Optional.empty(), false);
  }

  public static ServiceLoad loaded(ServiceSnapshot service) {
    return new ServiceLoad(Optional.of(service), false);
  }

  public static ServiceLoad startedFresh() {
    return new ServiceLoad(Optional.empty(), true);
  }
}
