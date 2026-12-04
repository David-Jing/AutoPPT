package autoppt.core.fakes;

import autoppt.core.model.SlidesFile;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.SlidesCleanerPort;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The user's own Drive files as the cleaner sees them. Only files marked FINISHED are last week's,
 * and moving a file that is already gone counts as success (contract C1).
 */
public final class FakeSlidesCleaner implements SlidesCleanerPort {

  private final List<SlidesFile> files = new ArrayList<>();
  private final List<String> trashed = new ArrayList<>();
  private final FailureScript failures = new FailureScript();

  public FakeSlidesCleaner withFile(SlidesFile file) {
    files.add(file);
    return this;
  }

  public FailureScript failures() {
    return failures;
  }

  public synchronized List<String> trashed() {
    return List.copyOf(trashed);
  }

  @Override
  public synchronized Optional<SlidesFile> mostRecentEarlier(SlidesFile justMade)
      throws PortFailure {
    failures.throwIfScripted();
    return files.reversed().stream()
        .filter(f -> f.state() == SlidesFile.State.FINISHED)
        .filter(f -> !f.slidesId().equals(justMade.slidesId()))
        .findFirst();
  }

  @Override
  public synchronized void moveToTrash(String fileId) throws PortFailure {
    failures.throwIfScripted();
    files.removeIf(f -> f.slidesId().equals(fileId));
    trashed.add(fileId);
  }

  @Override
  public synchronized List<SlidesFile> leftoversInProgress(SlidesFile justMade) throws PortFailure {
    failures.throwIfScripted();
    return files.stream()
        .filter(f -> f.state() == SlidesFile.State.IN_PROGRESS)
        .filter(f -> !f.slidesId().equals(justMade.slidesId()))
        .toList();
  }
}
