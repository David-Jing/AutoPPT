package autoppt.core.model;

import java.util.List;

/**
 * The result of a library sync (contract C5; changed 2026-12-06, simplification: every sync
 * downloads the whole library, so there is no list of changed files and no full-download request).
 *
 * @param skipped the hymns skipped as malformed or too new
 * @param tooNew the paths of the hymns too new for this app
 */
public record RefreshResult(List<SkippedFile> skipped, List<String> tooNew) {
  public RefreshResult {
    skipped = List.copyOf(skipped);
    tooNew = List.copyOf(tooNew);
  }

  /** A sync that skipped nothing. */
  public static RefreshResult clean() {
    return new RefreshResult(List.of(), List.of());
  }
}
