package autoppt.core.service;

import java.util.Objects;
import java.util.Optional;

/**
 * A hymn row's local edit, not yet saved for everyone (functional-spec "Data the Unit keeps", R1).
 * Added 2026-12-29, u5-hymns-and-sharing code-generation, Step 2.
 *
 * @param lyrics the lyrics box text as typed
 * @param basedOnSha the version of the shared hymn the edit was made from; none for a new hymn
 * @param title the typed title of a new hymn; none for an edit of a shared hymn
 */
public record LocalHymnEdit(String lyrics, Optional<String> basedOnSha, Optional<String> title) {

  public LocalHymnEdit {
    Objects.requireNonNull(lyrics, "lyrics");
    Objects.requireNonNull(basedOnSha, "basedOnSha");
    Objects.requireNonNull(title, "title");
    if (title.isPresent() != basedOnSha.isEmpty()) {
      throw new IllegalArgumentException("a title is needed exactly when there is no basedOnSha");
    }
  }

  /** Whether this is a hymn not yet in the shared library. */
  public boolean isNewHymn() {
    return basedOnSha.isEmpty();
  }
}
