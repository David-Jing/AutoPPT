package autoppt.core.ports;

import autoppt.core.model.SlidesFile;

/** Implemented in google (SlideWriter). Used by MakeSlidesRun. */
public interface TemplateCopyPort {
  /**
   * Copies the template into the user's Drive under {@code name}. The copy is marked IN PROGRESS
   * (an app property autoppt = in-progress) at copy time, so it is never taken for a finished file.
   * AccessDenied or NotFound when the template is not shared or does not allow copying. Time limit
   * 30 s. NEVER RETRIED: a TimedOut (or any other failure) stops the run, because a lost reply
   * could leave a second copy behind.
   */
  SlidesFile copyTemplate(String templateId, String name) throws PortFailure;

  /**
   * Clears the speaker notes of every slide in the copy in one batchUpdate, right after {@link
   * #copyTemplate} and before the first row write, so every duplicate starts with empty notes and
   * no tag reaches Presenter View. Idempotent, so it is retried like a row write. A failure stops
   * the run with the copy left in progress. Time limit 30 s for one attempt.
   */
  void clearNotes(SlidesFile copy) throws PortFailure;

  /**
   * Moves a half-built copy to the Drive Trash (not a permanent delete), so a run that fails after
   * the copy leaves no PPT behind (all or nothing). Not retried; a failure leaves the copy marked
   * in progress.
   */
  void trashCopy(SlidesFile copy) throws PortFailure;
}
