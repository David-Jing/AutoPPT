package autoppt.core.service;

import autoppt.core.model.Hymn;
import java.util.Objects;
import java.util.Optional;

/**
 * What a hymn row shows and which of its buttons are on (U5 functional-spec R2, R3, R12). Added
 * 2026-12-29, u5-hymns-and-sharing code-generation, Step 4.
 *
 * @param hasChanges the typed lyrics of a shared hymn differ from the version they were made from
 * @param isNewHymn the row holds a new hymn not yet saved for everyone
 * @param gone the row's hymn is no longer in the shared library
 * @param newerVersion the library's version, when the row has changes made from another one
 * @param canSave Save for everyone is on
 * @param canDiscard Discard my changes is on
 * @param canDelete Delete for everyone is on
 */
public record HymnRowState(
    boolean hasChanges,
    boolean isNewHymn,
    boolean gone,
    Optional<Hymn> newerVersion,
    boolean canSave,
    boolean canDiscard,
    boolean canDelete) {

  public HymnRowState {
    Objects.requireNonNull(newerVersion, "newerVersion");
  }
}
