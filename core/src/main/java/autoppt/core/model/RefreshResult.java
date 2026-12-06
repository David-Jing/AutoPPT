package autoppt.core.model;

import java.util.List;

/**
 * The result of a library refresh (contract C5).
 *
 * @param changedPaths the files downloaded because their SHA changed
 * @param skipped the files skipped as malformed or too new
 * @param tooNew the paths of files too new for this app
 * @param fullDownloadNeeded true when more files changed than one refresh carries, so nothing was
 *     downloaded and the caller runs the full download with progress (added 2026-12-05, review
 *     S-04)
 */
public record RefreshResult(
    List<String> changedPaths,
    List<SkippedFile> skipped,
    List<String> tooNew,
    boolean fullDownloadNeeded) {
  public RefreshResult {
    changedPaths = List.copyOf(changedPaths);
    skipped = List.copyOf(skipped);
    tooNew = List.copyOf(tooNew);
  }

  /** A refresh that carried every change. */
  public RefreshResult(List<String> changedPaths, List<SkippedFile> skipped, List<String> tooNew) {
    this(changedPaths, skipped, tooNew, false);
  }

  /** A refresh that found more changes than it carries and downloaded nothing. */
  public static RefreshResult needsFullDownload() {
    return new RefreshResult(List.of(), List.of(), List.of(), true);
  }
}
