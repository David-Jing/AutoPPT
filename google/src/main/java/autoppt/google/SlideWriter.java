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
import autoppt.google.PresentationReading.TableCellText;
import com.google.api.services.drive.model.File;
import com.google.api.services.slides.v1.model.AffineTransform;
import com.google.api.services.slides.v1.model.BatchUpdatePresentationRequest;
import com.google.api.services.slides.v1.model.CreateParagraphBulletsRequest;
import com.google.api.services.slides.v1.model.DeleteObjectRequest;
import com.google.api.services.slides.v1.model.DeleteTextRequest;
import com.google.api.services.slides.v1.model.Dimension;
import com.google.api.services.slides.v1.model.DuplicateObjectRequest;
import com.google.api.services.slides.v1.model.InsertTextRequest;
import com.google.api.services.slides.v1.model.Link;
import com.google.api.services.slides.v1.model.Page;
import com.google.api.services.slides.v1.model.ParagraphStyle;
import com.google.api.services.slides.v1.model.Presentation;
import com.google.api.services.slides.v1.model.Range;
import com.google.api.services.slides.v1.model.ReplaceAllTextRequest;
import com.google.api.services.slides.v1.model.Request;
import com.google.api.services.slides.v1.model.SubstringMatchCriteria;
import com.google.api.services.slides.v1.model.TableCellLocation;
import com.google.api.services.slides.v1.model.TextStyle;
import com.google.api.services.slides.v1.model.UpdatePageElementTransformRequest;
import com.google.api.services.slides.v1.model.UpdateParagraphStyleRequest;
import com.google.api.services.slides.v1.model.UpdateSlidesPositionRequest;
import com.google.api.services.slides.v1.model.UpdateTextStyleRequest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Copies the template and writes rows into the copy (contracts C1, C10, C11; functional-spec W6).
 *
 * <ul>
 *   <li>{@link #copyTemplate}: Drive {@code files.copy} with the given name (Changed 2026-12-26,
 *       u4-service-builder code-generation, Step 20 feedback 26-27) and the app property {@code
 *       autoppt = in-progress}; never retried, here or by the client library.
 *   <li>{@link #clearNotes}: reads the copy once, keeps where each tagged slide is, then one {@code
 *       batchUpdate} of {@code deleteText} on every slide's notes shape that holds text.
 *   <li>{@link #writeRow}: one atomic {@code batchUpdate}: for each planned slide a {@code
 *       duplicateObject} whose {@code objectIds} map the slide and every element on it, the
 *       children of groups included, to derived ids ({@link DerivedIds}); {@code replaceAllText}
 *       scoped with {@code pageObjectIds} to the new slide; a 2-line title's size and the moved
 *       {@code {Text}} box; text and paragraph styles on the derived shape ids, the bullets last
 *       (security-design "How SlideWriter writes D6"). A retried write whose ids already exist
 *       fails ({@code Unexpected}), and the run moves the copy to the Trash. After the batch, each
 *       planned note is written into its new slide's empty speaker notes; a retry after a failed
 *       note does not send the batch again and writes the note only where the notes are still
 *       empty.
 *   <li>{@link #finish}: one {@code batchUpdate}: one {@code updateSlidesPosition} per written
 *       slide in row order, then {@code deleteObject} for each original template slide.
 *   <li>{@link #markFinished}: Drive {@code files.update} with {@code autoppt = slides}.
 *   <li>{@link #trashCopy}: Drive {@code files.update} with {@code trashed = true}; the copy goes
 *       to the Trash and is never deleted.
 * </ul>
 *
 * <p>A style goes on the new slide's shape that holds its placeholder, or, when no shape does, on
 * the new table with the location of the cell that holds it (Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 demo fix).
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
  private static final double EMU_PER_POINT = 12_700;

  private final GoogleClients clients;
  private final Map<String, List<SlideView>> copies = new ConcurrentHashMap<>();

  /** The new slides of each row whose batch went through, by copy and row id. */
  private final Map<String, List<SlideRef>> writtenRows = new ConcurrentHashMap<>();

  @Inject
  public SlideWriter(GoogleClients clients) {
    this.clients = clients;
  }

  @Override
  public SlidesFile copyTemplate(String templateId, String name) throws PortFailure {
    return clients.run(
        "DRIVE_COPY",
        () -> {
          // Named at copy time (Changed 2026-12-26, u4-service-builder code-generation, Step 20
          // feedback 26-27).
          File copy =
              clients
                  .drive()
                  .files()
                  .copy(
                      templateId,
                      new File().setName(name).setAppProperties(Map.of(MARKER, IN_PROGRESS)))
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
  public void trashCopy(SlidesFile copy) throws PortFailure {
    clients.run(
        "DRIVE_TRASH",
        () ->
            clients
                .drive()
                .files()
                .update(copy.slidesId(), new File().setTrashed(true))
                .setFields("id")
                .setSupportsAllDrives(true)
                .execute());
  }

  @Override
  public List<SlideRef> writeRow(SlidesFile target, PlannedRow row) throws PortFailure {
    List<SlideView> slides = copies.get(target.slidesId());
    if (slides == null) {
      throw new PortFailure(Kind.Unexpected, "SLIDES_WRITE_COPY_NOT_READY");
    }
    String rowKey = target.slidesId() + "/" + row.row().value();
    List<SlideRef> refs = writtenRows.get(rowKey);
    if (refs == null) {
      List<Request> requests = new ArrayList<>();
      List<SlideRef> made = new ArrayList<>();
      for (int i = 0; i < row.slides().size(); i++) {
        made.add(new SlideRef(addSlide(requests, slides, row, i)));
      }
      clients.run(
          "SLIDES_WRITE",
          () -> {
            batchUpdate(target.slidesId(), requests);
            return null;
          });
      refs = List.copyOf(made);
      writtenRows.put(rowKey, refs);
    }
    // The notes follow the row's batch; a retry after a failed note reaches them again (D6 item 4).
    for (int i = 0; i < row.slides().size(); i++) {
      String note = row.slides().get(i).notes();
      if (!note.isEmpty()) {
        writeNote(target, refs.get(i).objectId(), note);
      }
    }
    return refs;
  }

  /**
   * Writes the note into the new slide's empty speaker notes shape. A shape that already holds text
   * is left as it is, so a retry writes the note once.
   */
  private void writeNote(SlidesFile target, String slideId, String note) throws PortFailure {
    Page page =
        clients.run(
            "SLIDES_READ_NOTE",
            () ->
                clients.slides().presentations().pages().get(target.slidesId(), slideId).execute());
    String notesId =
        PresentationReading.notesObjectId(page)
            .orElseThrow(() -> new PortFailure(Kind.Unexpected, "SLIDES_READ_NOTE_NO_NOTES"));
    if (!PresentationReading.notesText(page, notesId).isBlank()) {
      return;
    }
    Request insert =
        new Request()
            .setInsertText(
                new InsertTextRequest().setObjectId(notesId).setInsertionIndex(0).setText(note));
    clients.run(
        "SLIDES_WRITE_NOTE",
        () -> {
          batchUpdate(target.slidesId(), List.of(insert));
          return null;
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

  /**
   * Where a text to style is on the new slide: a shape, or one cell of a table (Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 demo fix).
   *
   * @param objectId the new shape's or table's object id
   * @param cell the cell's location in the table; empty for a shape
   * @param text the source shape's or cell's text, before the replacements
   */
  private record TextAt(String objectId, Optional<TableCellLocation> cell, String text) {

    static TextAt inShape(Map<String, String> ids, Shape shape) {
      return new TextAt(ids.get(shape.objectId()), Optional.empty(), shape.text());
    }

    static TextAt inCell(Map<String, String> ids, TableCellText cell) {
      TableCellLocation location =
          new TableCellLocation().setRowIndex(cell.rowIndex()).setColumnIndex(cell.columnIndex());
      return new TextAt(ids.get(cell.tableId()), Optional.of(location), cell.text());
    }
  }

  /**
   * Adds the requests of one planned slide and returns the new slide's id: the duplicate, the
   * replacements, the title size and the text box shift, every style but the bullets at the planned
   * offsets, then the bullets. A styled placeholder may be in a shape or in a table cell; the title
   * size and the text box shift are for shapes only (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 demo fix).
   */
  private static String addSlide(
      List<Request> requests, List<SlideView> slides, PlannedRow row, int index)
      throws PortFailure {
    PlannedSlide planned = row.slides().get(index);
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
    if (planned.titleSize().isPresent()) {
      Shape title = shapeWith(source, "{Title}");
      requests.add(
          text(
              TextAt.inShape(ids, title),
              new Range().setType("ALL"),
              new TextStyle().setFontSize(points(planned.titleSize().getAsDouble())),
              "fontSize"));
    }
    if (planned.textBoxTopShift() > 0) {
      Shape box = shapeWith(source, "{Text}");
      requests.add(
          new Request()
              .setUpdatePageElementTransform(
                  new UpdatePageElementTransformRequest()
                      .setObjectId(ids.get(box.objectId()))
                      .setApplyMode("ABSOLUTE")
                      .setTransform(shiftedDown(box, planned.textBoxTopShift()))));
    }
    for (StyledRange range : planned.styledRanges()) {
      if (range.start() == range.end() || range.style() instanceof Style.BulletList) {
        continue;
      }
      TextAt at = textAt(source, ids, range.placeholder());
      requests.add(styleRequest(at, plannedRange(at, range, planned), range.style()));
    }
    // Bullets go last, from the last paragraph to the first: Google removes each bullet
    // paragraph's leading tabs, which then moves no range still to be written (Q9 A).
    List<StyledRange> bullets =
        planned.styledRanges().stream()
            .filter(range -> range.style() instanceof Style.BulletList)
            .filter(range -> range.start() != range.end())
            .sorted(Comparator.comparingInt(StyledRange::start).reversed())
            .toList();
    for (StyledRange range : bullets) {
      Style.BulletList bullet = (Style.BulletList) range.style();
      TextAt at = textAt(source, ids, range.placeholder());
      Range withTabs = plannedRange(at, range, planned);
      requests.add(styleRequest(at, withTabs, bullet));
      // The list's own indents would replace U3's, so the level's indents follow (BR5.3).
      Range withoutTabs =
          new Range()
              .setType("FIXED_RANGE")
              .setStartIndex(withTabs.getStartIndex())
              .setEndIndex(withTabs.getEndIndex() - bullet.level());
      requests.add(
          paragraph(
              at,
              withoutTabs,
              new ParagraphStyle()
                  .setIndentStart(points(bullet.indentStart()))
                  .setIndentFirstLine(points(bullet.indentFirstLine())),
              "indentStart,indentFirstLine"));
    }
    return newSlide;
  }

  private static Shape shapeWith(SlideView source, String placeholder) throws PortFailure {
    return source.shapeWith(placeholder).orElseThrow(SlideWriter::placeholderNotFound);
  }

  /**
   * Where the styled placeholder is: the first shape that holds it, else the first table cell that
   * holds it (Changed 2026-12-25, u4-service-builder code-generation, Step 20 demo fix).
   */
  private static TextAt textAt(SlideView source, Map<String, String> ids, String placeholder)
      throws PortFailure {
    Optional<Shape> shape = source.shapeWith(placeholder);
    if (shape.isPresent()) {
      return TextAt.inShape(ids, shape.get());
    }
    return TextAt.inCell(
        ids, source.cellWith(placeholder).orElseThrow(SlideWriter::placeholderNotFound));
  }

  private static PortFailure placeholderNotFound() {
    return new PortFailure(Kind.Unexpected, "SLIDES_WRITE_PLACEHOLDER_NOT_FOUND");
  }

  /**
   * The range's characters in the shape's or cell's text after the replacements (Changed
   * 2026-12-25, u4-service-builder code-generation, Step 20 demo fix).
   */
  private static Range plannedRange(TextAt at, StyledRange range, PlannedSlide planned) {
    int offset =
        PresentationReading.offsetAfterReplacement(
            at.text(), range.placeholder(), planned.replacements());
    return new Range()
        .setType("FIXED_RANGE")
        .setStartIndex(offset + range.start())
        .setEndIndex(offset + range.end());
  }

  /**
   * The box's transform with its top moved down by {@code shift} points and its bottom kept, in EMU
   * (D6 item 3). The box is taken to be unrotated: there is no rotation check.
   */
  private static AffineTransform shiftedDown(Shape box, double shift) throws PortFailure {
    if (box.size().isEmpty()
        || box.size().get().getHeight() == null
        || box.size().get().getHeight().getMagnitude() == null
        || box.transform().isEmpty()) {
      throw new PortFailure(Kind.Unexpected, "SLIDES_WRITE_TEXT_BOX_NOT_READ");
    }
    AffineTransform from = box.transform().get();
    Dimension height = box.size().get().getHeight();
    double scaleY = from.getScaleY() == null ? 1 : from.getScaleY();
    double drawnHeight = emu(height.getMagnitude(), height.getUnit()) * scaleY;
    double moved = shift * EMU_PER_POINT;
    return new AffineTransform()
        .setScaleX(from.getScaleX() == null ? 1 : from.getScaleX())
        .setScaleY(scaleY * (drawnHeight - moved) / drawnHeight)
        .setShearX(from.getShearX() == null ? 0 : from.getShearX())
        .setShearY(from.getShearY() == null ? 0 : from.getShearY())
        .setTranslateX(emu(from.getTranslateX(), from.getUnit()))
        .setTranslateY(emu(from.getTranslateY(), from.getUnit()) + moved)
        .setUnit("EMU");
  }

  /** A length in EMU; a missing length is 0. */
  private static double emu(Double value, String unit) {
    if (value == null) {
      return 0;
    }
    return "PT".equals(unit) ? value * EMU_PER_POINT : value;
  }

  // Each request names a shape, or a table and a cell in it (Changed 2026-12-25, u4-service-builder
  // code-generation, Step 20 demo fix). A null cell location is left out of the request.

  private static Request styleRequest(TextAt at, Range range, Style style) {
    return switch (style) {
      case Style.Bold b -> text(at, range, new TextStyle().setBold(true), "bold");
      case Style.Italic i -> text(at, range, new TextStyle().setItalic(true), "italic");
      case Style.Superscript s ->
          text(at, range, new TextStyle().setBaselineOffset("SUPERSCRIPT"), "baselineOffset");
      case Style.Link link ->
          text(at, range, new TextStyle().setLink(new Link().setUrl(link.url())), "link");
      case Style.AlignEnd a ->
          // indentEnd, not trailing spaces, which Slides may trim (added 2026-12-05).
          paragraph(
              at,
              range,
              new ParagraphStyle().setAlignment("END").setIndentEnd(points(a.indentEnd())),
              "alignment,indentEnd");
      case Style.HangingIndent indent ->
          paragraph(
              at,
              range,
              new ParagraphStyle()
                  .setIndentStart(points(indent.start()))
                  .setIndentFirstLine(points(indent.firstLine())),
              "indentStart,indentFirstLine");
      case Style.SpaceAbove space ->
          paragraph(
              at, range, new ParagraphStyle().setSpaceAbove(points(space.points())), "spaceAbove");
      // Sent last, each followed by the level's indents (addSlide).
      case Style.BulletList b -> bullets(at, range, "BULLET_DISC_CIRCLE_SQUARE");
    };
  }

  private static Request text(TextAt at, Range range, TextStyle style, String fields) {
    return new Request()
        .setUpdateTextStyle(
            new UpdateTextStyleRequest()
                .setObjectId(at.objectId())
                .setCellLocation(at.cell().orElse(null))
                .setTextRange(range)
                .setStyle(style)
                .setFields(fields));
  }

  private static Request paragraph(TextAt at, Range range, ParagraphStyle style, String fields) {
    return new Request()
        .setUpdateParagraphStyle(
            new UpdateParagraphStyleRequest()
                .setObjectId(at.objectId())
                .setCellLocation(at.cell().orElse(null))
                .setTextRange(range)
                .setStyle(style)
                .setFields(fields));
  }

  private static Request bullets(TextAt at, Range range, String preset) {
    return new Request()
        .setCreateParagraphBullets(
            new CreateParagraphBulletsRequest()
                .setObjectId(at.objectId())
                .setCellLocation(at.cell().orElse(null))
                .setTextRange(range)
                .setBulletPreset(preset));
  }

  private static Dimension points(double value) {
    return new Dimension().setMagnitude(value).setUnit("PT");
  }

  private Presentation read(String presentationId) throws IOException {
    return clients.slides().presentations().get(presentationId).execute();
  }

  private void batchUpdate(String presentationId, List<Request> requests) throws IOException {
    clients
        .slides()
        .presentations()
        .batchUpdate(presentationId, new BatchUpdatePresentationRequest().setRequests(requests))
        .execute();
  }
}
