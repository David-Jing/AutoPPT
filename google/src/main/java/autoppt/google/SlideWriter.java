package autoppt.google;

import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.SlideRef;
import autoppt.core.model.SlidesFile;
import autoppt.core.model.Style;
import autoppt.core.model.StyledRange;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.ports.TemplateCopyPort;
import autoppt.google.PresentationReading.Shape;
import autoppt.google.PresentationReading.SlideView;
import com.google.api.client.http.HttpResponseException;
import com.google.api.services.drive.model.File;
import com.google.api.services.slides.v1.model.BatchUpdatePresentationRequest;
import com.google.api.services.slides.v1.model.CreateParagraphBulletsRequest;
import com.google.api.services.slides.v1.model.DeleteObjectRequest;
import com.google.api.services.slides.v1.model.DeleteTextRequest;
import com.google.api.services.slides.v1.model.Dimension;
import com.google.api.services.slides.v1.model.DuplicateObjectRequest;
import com.google.api.services.slides.v1.model.Link;
import com.google.api.services.slides.v1.model.Page;
import com.google.api.services.slides.v1.model.ParagraphStyle;
import com.google.api.services.slides.v1.model.Presentation;
import com.google.api.services.slides.v1.model.Range;
import com.google.api.services.slides.v1.model.ReplaceAllTextRequest;
import com.google.api.services.slides.v1.model.Request;
import com.google.api.services.slides.v1.model.SubstringMatchCriteria;
import com.google.api.services.slides.v1.model.TextStyle;
import com.google.api.services.slides.v1.model.UpdateParagraphStyleRequest;
import com.google.api.services.slides.v1.model.UpdateSlidesPositionRequest;
import com.google.api.services.slides.v1.model.UpdateTextStyleRequest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Copies the template and writes rows into the copy (contracts C1, C10, C11; functional-spec W6).
 *
 * <ul>
 *   <li>{@link #copyTemplate}: Drive {@code files.copy} with the app property {@code autoppt =
 *       in-progress}; never retried, here or by the client library.
 *   <li>{@link #clearNotes}: reads the copy once, keeps where each tagged slide is, then one {@code
 *       batchUpdate} of {@code deleteText} on every slide's notes shape that holds text.
 *   <li>{@link #writeRow}: one atomic {@code batchUpdate}: for each planned slide a {@code
 *       duplicateObject} whose {@code objectIds} map the slide and every element on it, the
 *       children of groups included, to derived ids ({@link DerivedIds}); {@code replaceAllText}
 *       scoped with {@code pageObjectIds} to the new slide; text and paragraph styles on the
 *       derived shape ids. A retry of the same row first reads the copy, and slides already there
 *       under the derived ids count as written; a 400 saying an id is not unique on a retry does
 *       the same.
 *   <li>{@link #finish}: one {@code batchUpdate}: one {@code updateSlidesPosition} per written
 *       slide in row order, then {@code deleteObject} for each original template slide.
 *   <li>{@link #markFinished}: Drive {@code files.update} with {@code autoppt = slides}.
 * </ul>
 *
 * <p>The tags live in the speaker notes, which {@link #clearNotes} empties, so the writer keeps the
 * copy's slides as read before clearing, for each copy it made ready. This is where to find a
 * tagged slide only; the order of slides comes from the refs the run passes to {@link #finish}.
 *
 * <p>One instance per app (review R6-03), so the copy made ready through {@link TemplateCopyPort}
 * is the one {@link SlideWriterPort} writes.
 */
@Singleton
public final class SlideWriter implements TemplateCopyPort, SlideWriterPort {

  static final String MARKER = "autoppt";
  static final String IN_PROGRESS = "in-progress";
  static final String FINISHED = "slides";

  private static final Pattern FILE_ID = Pattern.compile("[A-Za-z0-9_-]+");

  private final GoogleClients clients;
  private final Map<String, List<SlideView>> copies = new ConcurrentHashMap<>();
  private final Set<String> attemptedRows = ConcurrentHashMap.newKeySet();

  @Inject
  public SlideWriter(GoogleClients clients) {
    this.clients = clients;
  }

  @Override
  public SlidesFile copyTemplate(String templateId) throws PortFailure {
    return clients.run(
        "DRIVE_COPY",
        () -> {
          File copy =
              clients
                  .drive()
                  .files()
                  .copy(templateId, new File().setAppProperties(Map.of(MARKER, IN_PROGRESS)))
                  .setFields("id")
                  .setSupportsAllDrives(true)
                  .execute();
          String id = copy.getId();
          if (id == null || !FILE_ID.matcher(id).matches()) {
            throw new PortFailure(Kind.Malformed, "DRIVE_COPY_BAD_ID");
          }
          return new SlidesFile(id, checkedLink(id), SlidesFile.State.IN_PROGRESS);
        });
  }

  @Override
  public void clearNotes(SlidesFile copy) throws PortFailure {
    clients.run(
        "SLIDES_CLEAR_NOTES",
        () -> {
          List<SlideView> slides = PresentationReading.slides(read(copy.slidesId()));
          copies.putIfAbsent(copy.slidesId(), slides);
          List<Request> requests = new ArrayList<>();
          for (SlideView slide : slides) {
            if (slide.notesHaveText() && slide.notesObjectId().isPresent()) {
              requests.add(
                  new Request()
                      .setDeleteText(
                          new DeleteTextRequest()
                              .setObjectId(slide.notesObjectId().get())
                              .setTextRange(new Range().setType("ALL"))));
            }
          }
          if (!requests.isEmpty()) {
            batchUpdate(copy.slidesId(), requests);
          }
          return null;
        });
  }

  @Override
  public List<SlideRef> writeRow(SlidesFile target, PlannedRow row) throws PortFailure {
    List<SlideView> slides = copies.get(target.slidesId());
    if (slides == null) {
      throw new PortFailure(Kind.Unexpected, "SLIDES_WRITE_COPY_NOT_READY");
    }
    List<Request> requests = new ArrayList<>();
    List<SlideRef> refs = new ArrayList<>();
    for (int i = 0; i < row.slides().size(); i++) {
      refs.add(new SlideRef(addSlide(requests, slides, row, i)));
    }
    boolean retry = !attemptedRows.add(target.slidesId() + "|" + row.row().value());
    return clients.run(
        "SLIDES_WRITE",
        () -> {
          if (retry && allPresent(target.slidesId(), refs)) {
            return refs;
          }
          try {
            batchUpdate(target.slidesId(), requests);
          } catch (HttpResponseException e) {
            if (retry && GoogleFailures.saysIdNotUnique(e) && allPresent(target.slidesId(), refs)) {
              return refs;
            }
            throw e;
          }
          return List.copyOf(refs);
        });
  }

  @Override
  public void finish(SlidesFile target, List<SlideRef> orderedSlides) throws PortFailure {
    List<SlideView> slides = copies.get(target.slidesId());
    if (slides == null) {
      throw new PortFailure(Kind.Unexpected, "SLIDES_FINISH_COPY_NOT_READY");
    }
    List<Request> requests = new ArrayList<>();
    for (int i = 0; i < orderedSlides.size(); i++) {
      requests.add(
          new Request()
              .setUpdateSlidesPosition(
                  new UpdateSlidesPositionRequest()
                      .setSlideObjectIds(List.of(orderedSlides.get(i).objectId()))
                      .setInsertionIndex(i)));
    }
    for (SlideView original : slides) {
      requests.add(
          new Request()
              .setDeleteObject(new DeleteObjectRequest().setObjectId(original.objectId())));
    }
    clients.run(
        "SLIDES_FINISH",
        () -> {
          batchUpdate(target.slidesId(), requests);
          return null;
        });
  }

  @Override
  public void markFinished(SlidesFile target) throws PortFailure {
    clients.run(
        "DRIVE_MARK_FINISHED",
        () ->
            clients
                .drive()
                .files()
                .update(target.slidesId(), new File().setAppProperties(Map.of(MARKER, FINISHED)))
                .setFields("id")
                .setSupportsAllDrives(true)
                .execute());
  }

  /**
   * The link that opens the PPT, built only from a checked file id (NFR9.17).
   *
   * @throws IllegalArgumentException when the id holds anything but {@code A-Z a-z 0-9 - _}
   */
  @Override
  public URI link(SlidesFile target) {
    return checkedLink(target.slidesId());
  }

  static URI checkedLink(String fileId) {
    if (fileId == null || !FILE_ID.matcher(fileId).matches()) {
      throw new IllegalArgumentException("Malformed file id");
    }
    return URI.create("https://docs.google.com/presentation/d/" + fileId + "/edit");
  }

  /** Adds the requests of one planned slide and returns the new slide's id. */
  private static String addSlide(
      List<Request> requests, List<SlideView> slides, PlannedRow row, int index)
      throws PortFailure {
    PlannedSlide planned = row.slides().get(index);
    if (!planned.notes().isEmpty()) {
      // The Chinese Monthly Scripture reminder is written in a later call (U3/U4, contract C10).
      throw new PortFailure(Kind.Unexpected, "SLIDES_WRITE_NOTES_NOT_IN_U2");
    }
    SlideView source =
        PresentationReading.sourceFor(
                slides, planned.templateTag(), planned.backgroundIndex().orElse(-1))
            .orElseThrow(() -> new PortFailure(Kind.Unexpected, "SLIDES_WRITE_TAG_NOT_FOUND"));
    Map<String, String> ids = new LinkedHashMap<>();
    ids.put(source.objectId(), DerivedIds.derive(source.objectId(), row.row(), index));
    for (String elementId : source.elementIds()) {
      ids.put(elementId, DerivedIds.derive(elementId, row.row(), index));
    }
    String newSlide = ids.get(source.objectId());
    requests.add(
        new Request()
            .setDuplicateObject(
                new DuplicateObjectRequest().setObjectId(source.objectId()).setObjectIds(ids)));
    for (Map.Entry<String, String> replacement : new TreeMap<>(planned.replacements()).entrySet()) {
      requests.add(
          new Request()
              .setReplaceAllText(
                  new ReplaceAllTextRequest()
                      .setContainsText(
                          new SubstringMatchCriteria()
                              .setText(replacement.getKey())
                              .setMatchCase(true))
                      .setReplaceText(replacement.getValue())
                      .setPageObjectIds(List.of(newSlide))));
    }
    for (StyledRange range : planned.styledRanges()) {
      if (range.start() == range.end()) {
        continue;
      }
      Shape shape =
          source
              .shapeWith(range.placeholder())
              .orElseThrow(
                  () -> new PortFailure(Kind.Unexpected, "SLIDES_WRITE_PLACEHOLDER_NOT_FOUND"));
      int offset =
          PresentationReading.offsetAfterReplacement(
              shape.text(), range.placeholder(), planned.replacements());
      Range textRange =
          new Range()
              .setType("FIXED_RANGE")
              .setStartIndex(offset + range.start())
              .setEndIndex(offset + range.end());
      requests.add(styleRequest(ids.get(shape.objectId()), textRange, range.style()));
    }
    return newSlide;
  }

  private static Request styleRequest(String shapeId, Range range, Style style) {
    return switch (style) {
      case Style.Bold b -> text(shapeId, range, new TextStyle().setBold(true), "bold");
      case Style.Italic i -> text(shapeId, range, new TextStyle().setItalic(true), "italic");
      case Style.Superscript s ->
          text(shapeId, range, new TextStyle().setBaselineOffset("SUPERSCRIPT"), "baselineOffset");
      case Style.Link link ->
          text(shapeId, range, new TextStyle().setLink(new Link().setUrl(link.url())), "link");
      case Style.AlignEnd a ->
          // indentEnd, not trailing spaces, which Slides may trim (added 2026-12-05).
          paragraph(
              shapeId,
              range,
              new ParagraphStyle().setAlignment("END").setIndentEnd(points(a.indentEnd())),
              "alignment,indentEnd");
      case Style.HangingIndent indent ->
          paragraph(
              shapeId,
              range,
              new ParagraphStyle()
                  .setIndentStart(points(indent.start()))
                  .setIndentFirstLine(points(indent.firstLine())),
              "indentStart,indentFirstLine");
      case Style.SpaceAbove space ->
          paragraph(
              shapeId,
              range,
              new ParagraphStyle().setSpaceAbove(points(space.points())),
              "spaceAbove");
      case Style.BulletList b -> bullets(shapeId, range, "BULLET_DISC_CIRCLE_SQUARE");
      case Style.NumberedList n -> bullets(shapeId, range, "NUMBERED_DIGIT_ALPHA_ROMAN");
    };
  }

  private static Request text(String shapeId, Range range, TextStyle style, String fields) {
    return new Request()
        .setUpdateTextStyle(
            new UpdateTextStyleRequest()
                .setObjectId(shapeId)
                .setTextRange(range)
                .setStyle(style)
                .setFields(fields));
  }

  private static Request paragraph(
      String shapeId, Range range, ParagraphStyle style, String fields) {
    return new Request()
        .setUpdateParagraphStyle(
            new UpdateParagraphStyleRequest()
                .setObjectId(shapeId)
                .setTextRange(range)
                .setStyle(style)
                .setFields(fields));
  }

  private static Request bullets(String shapeId, Range range, String preset) {
    return new Request()
        .setCreateParagraphBullets(
            new CreateParagraphBulletsRequest()
                .setObjectId(shapeId)
                .setTextRange(range)
                .setBulletPreset(preset));
  }

  private static Dimension points(double value) {
    return new Dimension().setMagnitude(value).setUnit("PT");
  }

  private Presentation read(String presentationId) throws IOException {
    return clients.slides().presentations().get(presentationId).execute();
  }

  /** True when the copy already holds every one of the row's slides (an earlier attempt landed). */
  private boolean allPresent(String presentationId, List<SlideRef> refs) throws IOException {
    Presentation copy =
        clients.slides().presentations().get(presentationId).setFields("slides.objectId").execute();
    Set<String> present = ConcurrentHashMap.newKeySet();
    if (copy.getSlides() != null) {
      for (Page slide : copy.getSlides()) {
        present.add(slide.getObjectId());
      }
    }
    return refs.stream().allMatch(ref -> present.contains(ref.objectId()));
  }

  private void batchUpdate(String presentationId, List<Request> requests) throws IOException {
    clients
        .slides()
        .presentations()
        .batchUpdate(presentationId, new BatchUpdatePresentationRequest().setRequests(requests))
        .execute();
  }
}
