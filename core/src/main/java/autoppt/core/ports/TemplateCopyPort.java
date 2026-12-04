package autoppt.core.ports;

import autoppt.core.model.SlidesFile;

/** Implemented in google (SlideWriter). Used by MakeSlidesRun. */
public interface TemplateCopyPort {
  /**
   * Copies the template into the user's Drive. The copy is marked IN PROGRESS (an app property
   * autoppt = in-progress) at copy time, so it is never taken for a finished file (R-05).
   * AccessDenied or NotFound when the template is not shared or does not allow copying. Time limit
   * 30 s. NEVER RETRIED: a TimedOut (or any other failure) stops the run, because a lost reply
   * could leave a second copy behind (R-13).
   */
  SlidesFile copyTemplate(String templateId) throws PortFailure;
}
