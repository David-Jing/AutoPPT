package autoppt.core.ports;

import autoppt.core.model.DriveFile;
import autoppt.core.model.SlidesFile;
import java.util.List;
import java.util.Optional;

/**
 * Implemented in google (SlidesCleaner). Used by MakeSlidesRun. Time limit for each call 30 s. The
 * two finds return the file's id and name, because the summary line names last week's file and a
 * {@link SlidesFile} carries no name.
 */
public interface SlidesCleanerPort {
  /**
   * The user's most recent earlier file that is marked FINISHED (autoppt = slides), owned by the
   * user, and not justMade. A file marked in-progress is never returned. Empty when none. Never
   * returns a file shared by someone else.
   */
  Optional<DriveFile> mostRecentEarlier(SlidesFile justMade) throws PortFailure;

  /**
   * Moves one file to the Drive Trash, by id, so a half-built file that was remembered locally can
   * be trashed. NotFound means it is already gone and counts as success.
   */
  void moveToTrash(String fileId) throws PortFailure;

  /**
   * The user's own files marked IN PROGRESS (autoppt = in-progress), other than justMade. These are
   * leftovers: a half-built copy of a stopped run, or an orphan copy from any cause. Never returns
   * a file shared by someone else.
   */
  List<DriveFile> leftoversInProgress(SlidesFile justMade) throws PortFailure;
}
