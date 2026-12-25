package autoppt.google;

import autoppt.core.model.DriveFile;
import autoppt.core.model.SlidesFile;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.SlidesCleanerPort;
import com.google.api.services.drive.model.File;
import com.google.api.services.drive.model.FileList;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The clean-up after a finished run, in the user's Drive (functional-spec W7, security-design S6,
 * contracts C2 and C11). Added 2026-12-25, u4-service-builder code-generation, Step 6.
 *
 * <ul>
 *   <li>{@link #mostRecentEarlier}: {@code files.list} of the user's own files that are not in the
 *       Trash and are marked {@code autoppt = slides}, newest {@code createdTime} first, skipping
 *       the one just made.
 *   <li>{@link #leftoversInProgress}: the same with {@code autoppt = in-progress}.
 *   <li>{@link #moveToTrash}: {@code files.update} with {@code trashed = true}; a 404 counts as
 *       moved. It never calls {@code files.delete}.
 * </ul>
 *
 * <p>{@code 'me' in owners} keeps every file shared by someone else out (AC12.3.3). Each call has
 * the ordinary Google timeouts and is not retried (D7). Failures map to the C2 kinds through {@link
 * GoogleFailures}. A list reads one page only, which holds far more files than a user has.
 */
public final class SlidesCleaner implements SlidesCleanerPort {

  /** The most files one list reads; one page. */
  static final int PAGE_SIZE = 100;

  private final GoogleClients clients;

  @Inject
  public SlidesCleaner(GoogleClients clients) {
    this.clients = clients;
  }

  @Override
  public Optional<DriveFile> mostRecentEarlier(SlidesFile justMade) throws PortFailure {
    return list("DRIVE_LAST_WEEK", SlideWriter.FINISHED, justMade).stream().findFirst();
  }

  @Override
  public List<DriveFile> leftoversInProgress(SlidesFile justMade) throws PortFailure {
    return list("DRIVE_LEFTOVERS", SlideWriter.IN_PROGRESS, justMade);
  }

  @Override
  public void moveToTrash(String fileId) throws PortFailure {
    try {
      clients.run(
          "DRIVE_CLEAN_TRASH",
          () ->
              clients
                  .drive()
                  .files()
                  .update(fileId, new File().setTrashed(true))
                  .setFields("id")
                  .execute());
    } catch (PortFailure failure) {
      if (failure.kind() != Kind.NotFound) {
        throw failure;
      }
      // Already gone: counts as moved (contract C11).
    }
  }

  /** The user's own files with this marker, newest first, without the one just made. */
  private List<DriveFile> list(String call, String marker, SlidesFile justMade) throws PortFailure {
    FileList listed =
        clients.run(
            call,
            () ->
                clients
                    .drive()
                    .files()
                    .list()
                    .setQ(query(marker))
                    .setOrderBy("createdTime desc")
                    .setPageSize(PAGE_SIZE)
                    .setFields("files(id,name)")
                    .execute());
    List<DriveFile> files = new ArrayList<>();
    if (listed.getFiles() != null) {
      for (File file : listed.getFiles()) {
        String id = file.getId();
        if (id != null && !id.equals(justMade.slidesId())) {
          files.add(new DriveFile(id, file.getName() == null ? "" : file.getName()));
        }
      }
    }
    return List.copyOf(files);
  }

  /** The Drive query for the user's own, untrashed files marked {@code autoppt = <marker>}. */
  static String query(String marker) {
    return "'me' in owners and trashed = false and appProperties has { key='"
        + SlideWriter.MARKER
        + "' and value='"
        + marker
        + "' }";
  }
}
