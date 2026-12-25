package autoppt.core.service;

import autoppt.core.dates.ServiceDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * An unchangeable copy of the service, made on the Swing thread and handed to a save or a run
 * (performance-design D2). Added 2026-12-25, u4-service-builder code-generation, Step 9.
 *
 * @param serviceDate the service's date, with next week's date and its text
 * @param rows the rows in list order
 * @param unknownKeys every top-level key of service.json this app does not know, as read, so a save
 *     writes it back (contract C9). A value may be null
 */
public record ServiceSnapshot(
    ServiceDate serviceDate, List<RowSnapshot> rows, Map<String, Object> unknownKeys) {
  public ServiceSnapshot {
    Objects.requireNonNull(serviceDate, "serviceDate");
    rows = List.copyOf(rows);
    unknownKeys = Collections.unmodifiableMap(new LinkedHashMap<>(unknownKeys));
  }
}
