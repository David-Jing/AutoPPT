package autoppt.core.ports;

import autoppt.core.model.PlannedRow;
import autoppt.core.model.SlideRef;
import autoppt.core.model.SlidesFile;
import java.net.URI;
import java.util.List;

/** Implemented in google (SlideWriter). Used by MakeSlidesRun. */
public interface SlideWriterPort {
  /**
   * Writes ALL slides of one row in ONE atomic batchUpdate: all of them or none. A failed call
   * leaves nothing of the row in the copy, so a row that fails is simply left out. A retry is safe:
   * the new slides get object ids derived from the row id and the slide's position, so a retry
   * after a reply was lost finds those ids already present and returns them without writing again.
   * Returns the object ids of the slides it wrote, in order. Time limit 30 s.
   */
  List<SlideRef> writeRow(SlidesFile target, PlannedRow row) throws PortFailure;

  /**
   * Final step. Puts the written slides in list order (updateSlidesPosition) and deletes every
   * original template slide. orderedSlides is the concatenation of every successful writeRow result
   * in row order. Time limit 30 s.
   */
  void finish(SlidesFile target, List<SlideRef> orderedSlides) throws PortFailure;

  /**
   * Marks the copy FINISHED (app property autoppt = slides), only after a run whose every row was
   * attempted. A STOPPED run is never marked, so it is never taken for last week's file. Time limit
   * 30 s.
   */
  void markFinished(SlidesFile target) throws PortFailure;

  /** The link that opens the slides in the browser. Local only. */
  URI link(SlidesFile target);
}
