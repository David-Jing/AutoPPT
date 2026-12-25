package autoppt.core.fakes;

import autoppt.core.model.DriveFile;
import autoppt.core.model.SlidesFile;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.SlidesCleanerPort;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The user's own Drive files as the cleaner sees them, each with its marker. Only files marked
 * FINISHED are last week's, the newest added last, and moving a file that is already gone counts as
 * success (contract C1). Changed 2026-12-25 (u4-service-builder code-generation, Step 6): the finds
 * return the file's id and name.
 */
public final class FakeSlidesCleaner implements SlidesCleanerPort {

  private record Entry(DriveFile file, SlidesFile.State state) {}

  private final List<Entry> files = new ArrayList<>();
  private final List<String> trashed = new ArrayList<>();
  private final FailureScript failures = new FailureScript();

  /** A file of the user's marked {@code state}, newer than every file added before it. */
  public synchronized FakeSlidesCleaner withFile(
      String fileId, String name, SlidesFile.State state) {
    files.add(new Entry(new DriveFile(fileId, name), state));
    return this;
  }

  public FailureScript failures() {
    return failures;
  }

  public synchronized List<String> trashed() {
    return List.copyOf(trashed);
  }

  @Override
  public synchronized Optional<DriveFile> mostRecentEarlier(SlidesFile justMade)
      throws PortFailure {
    failures.throwIfScripted();
    return files.reversed().stream()
        .filter(e -> e.state() == SlidesFile.State.FINISHED)
        .map(Entry::file)
        .filter(f -> !f.fileId().equals(justMade.slidesId()))
        .findFirst();
  }

  @Override
  public synchronized void moveToTrash(String fileId) throws PortFailure {
    failures.throwIfScripted();
    files.removeIf(e -> e.file().fileId().equals(fileId));
    trashed.add(fileId);
  }

  @Override
  public synchronized List<DriveFile> leftoversInProgress(SlidesFile justMade) throws PortFailure {
    failures.throwIfScripted();
    return files.stream()
        .filter(e -> e.state() == SlidesFile.State.IN_PROGRESS)
        .map(Entry::file)
        .filter(f -> !f.fileId().equals(justMade.slidesId()))
        .toList();
  }
}
