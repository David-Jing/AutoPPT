package autoppt.core.fakes;

import autoppt.core.model.PlannedRow;
import autoppt.core.model.SlideRef;
import autoppt.core.model.SlidesFile;
import autoppt.core.model.TemplateInfo;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.ports.TemplateCopyPort;
import autoppt.core.ports.TemplateReaderPort;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Google Slides and Drive as the run sees them: the template reader, the copy and the writer. Every
 * call is recorded by name in order, and each call has its own failure script. {@code writeRow}
 * derives the object ids from the row id and position, as contract C1 says.
 */
public final class FakeGoogleSlides
    implements TemplateReaderPort, TemplateCopyPort, SlideWriterPort {

  private final List<String> calls = new ArrayList<>();
  private final List<PlannedRow> writtenRows = new ArrayList<>();
  private final FailureScript access = new FailureScript();
  private final FailureScript read = new FailureScript();
  private final FailureScript sharing = new FailureScript();
  private boolean viewersMayCopy = true;
  private final FailureScript copy = new FailureScript();
  private final FailureScript notes = new FailureScript();
  private final FailureScript write = new FailureScript();
  private final FailureScript finish = new FailureScript();
  private final FailureScript mark = new FailureScript();
  private final FailureScript trash = new FailureScript();
  private final List<String> trashed = new ArrayList<>();
  private final TemplateInfo template;
  private List<SlideRef> finishedOrder = List.of();
  private SlidesFile.State state;
  private int copies;
  private String notesCleared;
  private String copiedName;

  public FakeGoogleSlides(TemplateInfo template) {
    this.template = template;
  }

  public FailureScript accessFailures() {
    return access;
  }

  public FailureScript readFailures() {
    return read;
  }

  public FailureScript viewersMayCopyFailures() {
    return sharing;
  }

  /** What {@code viewersMayCopy} answers from now on; true until set. */
  public synchronized void setViewersMayCopy(boolean answer) {
    viewersMayCopy = answer;
  }

  public FailureScript copyFailures() {
    return copy;
  }

  public FailureScript notesFailures() {
    return notes;
  }

  /**
   * The name of the last copy made, or empty when no copy was made. Added 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 26-27.
   */
  public synchronized Optional<String> copiedName() {
    return Optional.ofNullable(copiedName);
  }

  /** The id of the copy whose notes were last cleared, or null when none was. */
  public synchronized String notesCleared() {
    return notesCleared;
  }

  public FailureScript writeFailures() {
    return write;
  }

  public FailureScript finishFailures() {
    return finish;
  }

  public FailureScript markFailures() {
    return mark;
  }

  public FailureScript trashFailures() {
    return trash;
  }

  /** The ids of the copies moved to the Trash, in order. */
  public synchronized List<String> trashed() {
    return List.copyOf(trashed);
  }

  public synchronized List<String> calls() {
    return List.copyOf(calls);
  }

  public synchronized List<PlannedRow> writtenRows() {
    return List.copyOf(writtenRows);
  }

  public synchronized List<SlideRef> finishedOrder() {
    return finishedOrder;
  }

  /** The marker of the last copy, or null when no copy was made. */
  public synchronized SlidesFile.State copyState() {
    return state;
  }

  @Override
  public synchronized void checkAccess(String templateId) throws PortFailure {
    calls.add("checkAccess");
    access.throwIfScripted();
  }

  @Override
  public synchronized TemplateInfo read(String templateId) throws PortFailure {
    calls.add("read");
    read.throwIfScripted();
    return template;
  }

  @Override
  public synchronized boolean viewersMayCopy(String templateId) throws PortFailure {
    calls.add("viewersMayCopy");
    sharing.throwIfScripted();
    return viewersMayCopy;
  }

  @Override
  public synchronized SlidesFile copyTemplate(String templateId, String name) throws PortFailure {
    calls.add("copyTemplate");
    copy.throwIfScripted();
    copiedName = name;
    copies++;
    state = SlidesFile.State.IN_PROGRESS;
    String id = "copy" + copies;
    return new SlidesFile(id, linkFor(id), SlidesFile.State.IN_PROGRESS);
  }

  @Override
  public synchronized void clearNotes(SlidesFile copy) throws PortFailure {
    calls.add("clearNotes");
    notes.throwIfScripted();
    notesCleared = copy.slidesId();
  }

  @Override
  public synchronized void trashCopy(SlidesFile copy) throws PortFailure {
    calls.add("trashCopy");
    trash.throwIfScripted();
    trashed.add(copy.slidesId());
  }

  @Override
  public synchronized List<SlideRef> writeRow(SlidesFile target, PlannedRow row)
      throws PortFailure {
    calls.add("writeRow");
    write.throwIfScripted();
    writtenRows.add(row);
    List<SlideRef> refs = new ArrayList<>();
    for (int i = 0; i < row.slides().size(); i++) {
      refs.add(new SlideRef(row.row().value() + "_" + i));
    }
    return refs;
  }

  @Override
  public synchronized void finish(SlidesFile target, List<SlideRef> orderedSlides)
      throws PortFailure {
    calls.add("finish");
    finish.throwIfScripted();
    finishedOrder = List.copyOf(orderedSlides);
  }

  @Override
  public synchronized void markFinished(SlidesFile target) throws PortFailure {
    calls.add("markFinished");
    mark.throwIfScripted();
    state = SlidesFile.State.FINISHED;
  }

  @Override
  public URI link(SlidesFile target) {
    return linkFor(target.slidesId());
  }

  private static URI linkFor(String id) {
    return URI.create("https://docs.google.com/presentation/d/" + id + "/edit");
  }
}
