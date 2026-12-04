package autoppt.core.model;

import java.util.List;

/**
 * The result of a library refresh (contract C5).
 *
 * @param changedPaths the files downloaded because their SHA changed
 * @param skipped the files skipped as malformed or too new
 * @param tooNew the paths of files too new for this app
 */
public record RefreshResult(
    List<String> changedPaths, List<SkippedFile> skipped, List<String> tooNew) {
  public RefreshResult {
    changedPaths = List.copyOf(changedPaths);
    skipped = List.copyOf(skipped);
    tooNew = List.copyOf(tooNew);
  }
}
