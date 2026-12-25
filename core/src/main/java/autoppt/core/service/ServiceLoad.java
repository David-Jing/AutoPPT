package autoppt.core.service;

import java.util.Objects;
import java.util.Optional;

/**
 * What {@link ServiceStore#load()} found (functional-spec W1 step 1, SM1): the saved service, no
 * file, or a file that could not be read and was kept as service.json.bad. Added 2026-12-25,
 * u4-service-builder code-generation, Step 12.
 *
 * @param service the saved service; empty for no file or an unreadable one
 * @param recovered the file could not be read and was kept as service.json.bad, so the main window
 *     says once that a new service was started (R5)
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

  public static ServiceLoad recoveredFromBadFile() {
    return new ServiceLoad(Optional.empty(), true);
  }
}
