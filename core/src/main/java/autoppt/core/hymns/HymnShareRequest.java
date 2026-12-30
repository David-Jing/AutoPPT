package autoppt.core.hymns;

import autoppt.core.model.Hymn;
import autoppt.core.model.RowId;
import java.util.Objects;
import java.util.Optional;

/**
 * One hymn action, frozen on the Swing thread and handed off it (U5 performance-design D2). Added
 * 2026-12-29, u5-hymns-and-sharing code-generation, Step 5.
 *
 * @param row the row the action started in
 * @param hymn for a save, the shared hymn with the typed blocks; for an add, the new hymn's title
 *     and blocks, with no id yet; for a delete, the hymn on screen
 * @param versionSha the version the change is made from; none for an add
 * @param userName the name saved in Settings
 */
public record HymnShareRequest(
    RowId row, ShareKind kind, Hymn hymn, Optional<String> versionSha, String userName) {

  public HymnShareRequest {
    Objects.requireNonNull(row, "row");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(hymn, "hymn");
    Objects.requireNonNull(versionSha, "versionSha");
    Objects.requireNonNull(userName, "userName");
  }
}
