package autoppt.google;

import autoppt.core.model.Anchor;
import autoppt.core.model.BoxSize;
import autoppt.core.model.HymnBackground;
import autoppt.core.model.Placeholder;
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import com.google.api.services.slides.v1.model.AffineTransform;
import com.google.api.services.slides.v1.model.Dimension;
import com.google.api.services.slides.v1.model.Page;
import com.google.api.services.slides.v1.model.PageElement;
import com.google.api.services.slides.v1.model.ParagraphMarker;
import com.google.api.services.slides.v1.model.ParagraphStyle;
import com.google.api.services.slides.v1.model.Presentation;
import com.google.api.services.slides.v1.model.Size;
import com.google.api.services.slides.v1.model.TableCell;
import com.google.api.services.slides.v1.model.TableCellLocation;
import com.google.api.services.slides.v1.model.TableRow;
import com.google.api.services.slides.v1.model.TextContent;
import com.google.api.services.slides.v1.model.TextElement;
import com.google.api.services.slides.v1.model.TextStyle;
import com.google.api.services.slides.v1.model.WeightedFontFamily;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads what the app needs from a Slides presentation (contract C10): the tags in each slide's
 * speaker notes, the placeholders with their box size, font and vertical anchoring, the
 * placeholders written in table cells, the schedule roles, the hymn-background pool, and, for the
 * writer, every element id and the notes shape of each slide.
 *
 * <p>A box's anchoring is its {@code shapeProperties.contentAlignment}, read up the same parent
 * chain when unset or {@code CONTENT_ALIGNMENT_UNSPECIFIED}; it stays empty when none says.
 *
 * <p>A placeholder's font size, family, bold and paragraph line spacing are the effective ones,
 * resolved the way Slides renders them. The Slides API returns inherited text style fields unset; a
 * shape with a parent placeholder inherits each unset field from the newline run of the parent's
 * paragraph at the same list level (level 0 for a paragraph not in a list), and so on up {@code
 * Placeholder.parentObjectId}: the slide's shape, then the layout's, then the master's. Sources:
 *
 * <ul>
 *   <li>TextStyle and ParagraphStyle inheritance:
 *       https://developers.google.com/workspace/slides/api/reference/rest/v1/presentations.pages/text#TextStyle
 *   <li>"Inherited styles" (eight ParagraphMarker/TextRun pairs, one per list level):
 *       https://developers.google.com/workspace/slides/api/concepts/text
 *   <li>Placeholder.parentObjectId ("If unset, ... the shape does not inherit properties from any
 *       other shape"):
 *       https://developers.google.com/workspace/slides/api/reference/rest/v1/presentations.pages/other#Page.Placeholder
 *   <li>"Placeholders on the master contain the defaults for text styles":
 *       https://developers.google.com/workspace/slides/api/concepts/page-elements
 * </ul>
 *
 * <p>The API exposes no theme font: {@code PageProperties} has only {@code pageBackgroundFill} and
 * {@code colorScheme}, and {@code MasterProperties} only {@code displayName}
 * (https://developers.google.com/workspace/slides/api/reference/rest/v1/presentations.pages). The
 * master's placeholder is therefore the last level. Text with no parent falls back to "the defaults
 * in the Slides editor", which the API does not state, so a field still unset stays empty (bold
 * reads as false) and the layout reports what is missing.
 */
final class PresentationReading {

  static final String TAG_PREFIX = "autoppt:";
  static final String HYMN_BACKGROUND = "autoppt:hymn-background";
  static final String SCHEDULE = "autoppt:schedule";

  /** A placeholder as written in the template, for example {@code {Text}}. */
  static final Pattern PLACEHOLDER = Pattern.compile("\\{[A-Za-z][A-Za-z0-9 _-]*\\}");

  private static final double EMU_PER_POINT = 12_700;

  private PresentationReading() {}

  /**
   * One text shape of a slide, with the text runs it was read from.
   *
   * @param parentObjectId the shape's parent placeholder on a layout or master, when it has one
   * @param size the shape's size as read, before its transform's scale
   * @param transform the shape's transform as read (scale, shear, translate and unit)
   * @param anchor the shape's own vertical anchoring; empty when it leaves it to its parent
   */
  record Shape(
      String objectId,
      String text,
      List<Run> runs,
      OptionalDouble width,
      OptionalDouble height,
      Optional<String> parentObjectId,
      Optional<Size> size,
      Optional<AffineTransform> transform,
      Optional<Anchor> anchor) {}

  /**
   * One text run: where it starts in the shape's text, its length, its own style, and the list
   * nesting level of its paragraph (0 when the paragraph is not in a list).
   */
  record Run(int start, int length, Look look, int level) {}

  /**
   * The style fields the layout needs: three from the run's text style and the line spacing
   * (percent) from its paragraph's style. Each is empty when the style leaves it unset, which in
   * the Slides API means it is inherited from the parent placeholder; paragraph styles inherit the
   * same way as text styles (ParagraphStyle, changed 2026-12-05).
   */
  record Look(
      Optional<Double> fontSizePt,
      Optional<String> fontFamily,
      Optional<Boolean> bold,
      Optional<Double> lineSpacingPercent) {

    static final Look NONE =
        new Look(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());

    /** This look, with each unset field taken from {@code parent}. */
    Look over(Look parent) {
      return new Look(
          fontSizePt.or(parent::fontSizePt),
          fontFamily.or(parent::fontFamily),
          bold.or(parent::bold),
          lineSpacingPercent.or(parent::lineSpacingPercent));
    }

    /** This look with the line spacing of its paragraph. */
    Look withLineSpacing(Optional<Double> percent) {
      return new Look(fontSizePt, fontFamily, bold, percent);
    }

    boolean complete() {
      return fontSizePt.isPresent()
          && fontFamily.isPresent()
          && bold.isPresent()
          && lineSpacingPercent.isPresent();
    }
  }

  /**
   * One table cell. Added because a template placeholder can sit in a table (Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 demo fix).
   *
   * @param tableId the table's object id
   * @param rowIndex the cell's row in the table, from 0
   * @param columnIndex the cell's column in the table, from 0
   * @param text the cell's text, its characters counted as a shape's are
   */
  record TableCellText(String tableId, int rowIndex, int columnIndex, String text) {}

  /**
   * One slide as the writer needs it.
   *
   * @param objectId the slide's object id
   * @param tags the tags in its speaker notes, as written, duplicates kept
   * @param elementIds every page element id on the slide, the children of groups included, in
   *     document order
   * @param shapes the text shapes, the children of groups included
   * @param notesObjectId the speaker notes shape, or empty when the slide has none
   * @param notesHaveText whether that notes shape holds any text other than white space
   * @param tables each table's cells, by table, row and position in the row (Changed 2026-12-25,
   *     u4-service-builder code-generation, Step 20 demo fix)
   */
  record SlideView(
      String objectId,
      List<String> tags,
      List<String> elementIds,
      List<Shape> shapes,
      Optional<String> notesObjectId,
      boolean notesHaveText,
      List<List<List<TableCellText>>> tables) {

    /** The first shape whose text holds the placeholder. */
    Optional<Shape> shapeWith(String placeholder) {
      return shapes.stream().filter(s -> s.text().contains(placeholder)).findFirst();
    }

    /**
     * The first table cell, by table, row and column, whose text holds the placeholder (Changed
     * 2026-12-25, u4-service-builder code-generation, Step 20 demo fix).
     */
    Optional<TableCellText> cellWith(String placeholder) {
      return tables.stream()
          .flatMap(List::stream)
          .flatMap(List::stream)
          .filter(c -> c.text().contains(placeholder))
          .findFirst();
    }
  }

  static List<SlideView> slides(Presentation presentation) {
    List<SlideView> views = new ArrayList<>();
    for (Page slide : orEmpty(presentation.getSlides())) {
      List<String> elementIds = new ArrayList<>();
      List<Shape> shapes = new ArrayList<>();
      List<List<List<TableCellText>>> tables = new ArrayList<>();
      collect(orEmpty(slide.getPageElements()), elementIds, shapes, tables);
      Optional<String> notesId = notesObjectId(slide);
      String notes = notesId.map(id -> notesText(slide, id)).orElse("");
      views.add(
          new SlideView(
              slide.getObjectId(),
              tags(notes),
              elementIds,
              shapes,
              notesId,
              !notes.isBlank(),
              tables));
    }
    return views;
  }

  static TemplateInfo templateInfo(String templateId, Presentation presentation) {
    List<SlideView> views = slides(presentation);
    Map<String, PageElement> parents = parentPlaceholders(presentation);
    List<TemplateSlide> slides = new ArrayList<>();
    List<ScheduleRole> roles = new ArrayList<>();
    List<HymnBackground> backgrounds = new ArrayList<>();
    for (SlideView view : views) {
      List<Placeholder> placeholders = new ArrayList<>();
      Set<String> fonts = new LinkedHashSet<>();
      for (Shape shape : view.shapes()) {
        Matcher matcher = PLACEHOLDER.matcher(shape.text());
        boolean any = false;
        while (matcher.find()) {
          any = true;
          placeholders.add(placeholder(shape, matcher.group(), matcher.start(), parents));
        }
        if (any) {
          shape
              .runs()
              .forEach(r -> effective(shape, r, parents).fontFamily().ifPresent(fonts::add));
        }
      }
      slides.add(
          new TemplateSlide(
              view.objectId(), view.tags(), placeholders, fonts, cellPlaceholders(view)));
      if (view.tags().contains(HYMN_BACKGROUND)) {
        backgrounds.add(new HymnBackground(backgrounds.size(), view.objectId()));
      }
      if (view.tags().contains(SCHEDULE)) {
        roles.addAll(scheduleRoles(view));
      }
    }
    String id =
        presentation.getPresentationId() == null ? templateId : presentation.getPresentationId();
    return new TemplateInfo(id, slides, roles, backgrounds);
  }

  /** The source slide of a planned slide: the first with the tag, or the n-th hymn background. */
  static Optional<SlideView> sourceFor(List<SlideView> slides, String tag, int backgroundIndex) {
    if (HYMN_BACKGROUND.equals(tag)) {
      List<SlideView> pool = slides.stream().filter(s -> s.tags().contains(tag)).toList();
      return backgroundIndex >= 0 && backgroundIndex < pool.size()
          ? Optional.of(pool.get(backgroundIndex))
          : Optional.empty();
    }
    return slides.stream().filter(s -> s.tags().contains(tag)).findFirst();
  }

  private static Placeholder placeholder(
      Shape shape, String name, int at, Map<String, PageElement> parents) {
    Optional<Run> run =
        shape.runs().stream()
            .filter(r -> at >= r.start() && at < r.start() + r.length())
            .findFirst();
    Look look = run.map(r -> effective(shape, r, parents)).orElse(Look.NONE);
    Optional<Double> fontSize = look.fontSizePt();
    Optional<BoxSize> box = Optional.empty();
    if (shape.width().isPresent()
        && shape.height().isPresent()
        && fontSize.isPresent()
        && shape.width().getAsDouble() > 0
        && shape.height().getAsDouble() > 0
        && fontSize.get() > 0) {
      box =
          Optional.of(
              new BoxSize(
                  shape.width().getAsDouble(), shape.height().getAsDouble(), fontSize.get()));
    }
    return new Placeholder(
        name,
        box,
        look.fontFamily(),
        look.bold().orElse(false),
        look.lineSpacingPercent().orElse(Placeholder.SINGLE_SPACING),
        anchor(shape, parents));
  }

  /** The placeholders written in the slide's table cells. Their fonts are not read. */
  private static Set<String> cellPlaceholders(SlideView view) {
    Set<String> found = new LinkedHashSet<>();
    view.tables().stream()
        .flatMap(List::stream)
        .flatMap(List::stream)
        .forEach(
            cell -> PLACEHOLDER.matcher(cell.text()).results().forEach(r -> found.add(r.group())));
    return found;
  }

  /**
   * The shape's own anchoring, else the first one said up the parent chain (the layout's, then the
   * master's); empty when none says. The chain ends as it does for {@link #effective}.
   */
  private static Optional<Anchor> anchor(Shape shape, Map<String, PageElement> parents) {
    Optional<Anchor> anchor = shape.anchor();
    Set<String> visited = new HashSet<>();
    Optional<String> next = shape.parentObjectId();
    while (anchor.isEmpty() && next.isPresent() && visited.add(next.get())) {
      PageElement parent = parents.get(next.get());
      if (parent == null) {
        break;
      }
      anchor = ownAnchor(parent);
      next = parentObjectId(parent);
    }
    return anchor;
  }

  /**
   * The element's {@code contentAlignment}; empty when it is unset or {@code
   * CONTENT_ALIGNMENT_UNSPECIFIED}.
   */
  private static Optional<Anchor> ownAnchor(PageElement element) {
    if (element.getShape() == null || element.getShape().getShapeProperties() == null) {
      return Optional.empty();
    }
    String alignment = element.getShape().getShapeProperties().getContentAlignment();
    if (alignment == null) {
      return Optional.empty();
    }
    return switch (alignment) {
      case "TOP" -> Optional.of(Anchor.TOP);
      case "MIDDLE" -> Optional.of(Anchor.MIDDLE);
      case "BOTTOM" -> Optional.of(Anchor.BOTTOM);
      case "CONTENT_ALIGNMENT_UNSUPPORTED" -> Optional.of(Anchor.UNSUPPORTED);
      default -> Optional.empty();
    };
  }

  /**
   * The run's style as Slides shows it: the run's own fields first, then each parent placeholder up
   * the chain (the layout's, then the master's), each at the run's list level. The chain ends at a
   * shape with no parent, a parent not in the presentation, or a parent already visited.
   */
  static Look effective(Shape shape, Run run, Map<String, PageElement> parents) {
    Look look = run.look();
    Set<String> visited = new java.util.HashSet<>();
    Optional<String> next = shape.parentObjectId();
    while (!look.complete() && next.isPresent() && visited.add(next.get())) {
      PageElement parent = parents.get(next.get());
      // A parent with no text gives no text style, and the style chain ends there.
      if (parent == null || parent.getShape().getText() == null) {
        break;
      }
      look = look.over(levelLook(parent, run.level()));
      next = parentObjectId(parent);
    }
    return look;
  }

  /**
   * The style a parent placeholder gives text at the list level: the style of the newline run that
   * follows its paragraph marker of that level, with that marker's line spacing (Slides keeps one
   * pair per level, eight in all). Level 0 is used when the parent has no pair for a deeper level.
   */
  private static Look levelLook(PageElement parent, int level) {
    int paragraph = -1;
    Optional<Double> spacing = Optional.empty();
    Look first = null;
    for (TextElement part : orEmpty(parent.getShape().getText().getTextElements())) {
      if (part.getParagraphMarker() != null) {
        paragraph++;
        spacing = lineSpacing(part.getParagraphMarker());
      } else if (part.getTextRun() != null) {
        Look look = look(part.getTextRun().getStyle()).withLineSpacing(spacing);
        int at = Math.max(paragraph, 0);
        if (at == level) {
          return look;
        }
        if (first == null && at == 0) {
          first = look;
        }
      }
    }
    return first == null ? Look.NONE : first;
  }

  /**
   * The shapes of every layout and master, by object id, the children of groups included. A shape
   * with no text is kept, since it can still give the anchoring.
   */
  private static Map<String, PageElement> parentPlaceholders(Presentation presentation) {
    Map<String, PageElement> parents = new java.util.HashMap<>();
    List<Page> pages = new ArrayList<>(orEmpty(presentation.getLayouts()));
    pages.addAll(orEmpty(presentation.getMasters()));
    for (Page page : pages) {
      addShapes(orEmpty(page.getPageElements()), parents);
    }
    return parents;
  }

  private static void addShapes(List<PageElement> elements, Map<String, PageElement> into) {
    for (PageElement element : elements) {
      if (element.getObjectId() != null && element.getShape() != null) {
        into.put(element.getObjectId(), element);
      }
      if (element.getElementGroup() != null) {
        addShapes(orEmpty(element.getElementGroup().getChildren()), into);
      }
    }
  }

  private static Optional<String> parentObjectId(PageElement element) {
    if (element.getShape() == null || element.getShape().getPlaceholder() == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(element.getShape().getPlaceholder().getParentObjectId());
  }

  private static List<ScheduleRole> scheduleRoles(SlideView view) {
    List<ScheduleRole> roles = new ArrayList<>();
    for (List<List<TableCellText>> table : view.tables()) {
      for (List<TableCellText> row : table) {
        if (row.size() < 2) {
          continue;
        }
        Matcher key = PLACEHOLDER.matcher(row.get(1).text());
        String label = row.get(0).text().strip();
        if (key.find() && !label.isEmpty()) {
          roles.add(new ScheduleRole(label, key.group()));
        }
      }
    }
    return roles;
  }

  private static void collect(
      List<PageElement> elements,
      List<String> ids,
      List<Shape> shapes,
      List<List<List<TableCellText>>> tables) {
    for (PageElement element : elements) {
      if (element.getObjectId() != null) {
        ids.add(element.getObjectId());
      }
      if (element.getShape() != null && element.getShape().getText() != null) {
        shapes.add(shape(element));
      }
      if (element.getTable() != null) {
        tables.add(table(element));
      }
      if (element.getElementGroup() != null) {
        collect(orEmpty(element.getElementGroup().getChildren()), ids, shapes, tables);
      }
    }
  }

  private static Shape shape(PageElement element) {
    StringBuilder text = new StringBuilder();
    List<Run> runs = new ArrayList<>();
    int level = 0;
    Optional<Double> spacing = Optional.empty();
    for (TextElement part : orEmpty(element.getShape().getText().getTextElements())) {
      String content = null;
      TextStyle style = null;
      if (part.getParagraphMarker() != null) {
        level = nestingLevel(part.getParagraphMarker());
        spacing = lineSpacing(part.getParagraphMarker());
      } else if (part.getTextRun() != null) {
        content = part.getTextRun().getContent();
        style = part.getTextRun().getStyle();
      } else if (part.getAutoText() != null) {
        content = part.getAutoText().getContent();
        style = part.getAutoText().getStyle();
      }
      if (content == null) {
        continue;
      }
      runs.add(
          new Run(text.length(), content.length(), look(style).withLineSpacing(spacing), level));
      text.append(content);
    }
    return new Shape(
        element.getObjectId(),
        text.toString(),
        runs,
        points(element, true),
        points(element, false),
        parentObjectId(element),
        Optional.ofNullable(element.getSize()),
        Optional.ofNullable(element.getTransform()),
        ownAnchor(element));
  }

  /**
   * The paragraph's own line spacing in percent, or empty when it is unset (inherited) or not a
   * positive number.
   */
  private static Optional<Double> lineSpacing(ParagraphMarker marker) {
    ParagraphStyle style = marker.getStyle();
    if (style == null || style.getLineSpacing() == null) {
      return Optional.empty();
    }
    double percent = style.getLineSpacing().doubleValue();
    return percent > 0 && !Double.isInfinite(percent) ? Optional.of(percent) : Optional.empty();
  }

  /** The paragraph's list nesting level; 0 when it is not in a list. */
  private static int nestingLevel(ParagraphMarker marker) {
    if (marker.getBullet() == null || marker.getBullet().getNestingLevel() == null) {
      return 0;
    }
    return marker.getBullet().getNestingLevel();
  }

  /** The weight from which a weighted font family is bold (TextStyle.weightedFontFamily). */
  static final int BOLD_WEIGHT = 700;

  /**
   * One level's style. A {@code weightedFontFamily} gives the family and the weight together, so
   * they are inherited as one: its weight sets bold (700 and above), and then the same level's
   * {@code bold}, which Slides applies after the weight, overrides that (review RB-01; source:
   * https://developers.google.com/workspace/slides/api/reference/rest/v1/presentations.pages/text#TextStyle).
   */
  private static Look look(TextStyle style) {
    if (style == null) {
      return Look.NONE;
    }
    Optional<Boolean> bold = Optional.ofNullable(style.getBold());
    WeightedFontFamily weighted = style.getWeightedFontFamily();
    if (weighted != null && weighted.getFontFamily() != null) {
      Optional<Boolean> byWeight =
          Optional.ofNullable(weighted.getWeight()).map(w -> w >= BOLD_WEIGHT);
      return new Look(
          fontSize(style),
          Optional.of(weighted.getFontFamily()),
          bold.or(() -> byWeight),
          Optional.empty());
    }
    return new Look(fontSize(style), fontFamily(style), bold, Optional.empty());
  }

  /**
   * The table's cells by row. A cell's place is its location, where an index of 0 may be left out,
   * or its position in the rows when it has no location (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 demo fix).
   */
  private static List<List<TableCellText>> table(PageElement element) {
    List<List<TableCellText>> rows = new ArrayList<>();
    for (TableRow row : orEmpty(element.getTable().getTableRows())) {
      List<TableCellText> cells = new ArrayList<>();
      for (TableCell cell : orEmpty(row.getTableCells())) {
        TableCellLocation location = cell.getLocation();
        cells.add(
            new TableCellText(
                element.getObjectId(),
                location == null ? rows.size() : index(location.getRowIndex()),
                location == null ? cells.size() : index(location.getColumnIndex()),
                cellText(cell.getText())));
      }
      rows.add(cells);
    }
    return rows;
  }

  private static int index(Integer value) {
    return value == null ? 0 : value;
  }

  /**
   * A cell's text, its characters counted as {@link #shape} counts them (text runs and auto text),
   * so a style's offsets land on the same characters (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 demo fix).
   */
  private static String cellText(TextContent content) {
    if (content == null) {
      return "";
    }
    StringBuilder text = new StringBuilder();
    for (TextElement part : orEmpty(content.getTextElements())) {
      if (part.getTextRun() != null && part.getTextRun().getContent() != null) {
        text.append(part.getTextRun().getContent());
      } else if (part.getAutoText() != null && part.getAutoText().getContent() != null) {
        text.append(part.getAutoText().getContent());
      }
    }
    return text.toString();
  }

  private static String text(TextContent content) {
    if (content == null) {
      return "";
    }
    StringBuilder text = new StringBuilder();
    for (TextElement part : orEmpty(content.getTextElements())) {
      if (part.getTextRun() != null && part.getTextRun().getContent() != null) {
        text.append(part.getTextRun().getContent());
      }
    }
    return text.toString();
  }

  /** The element's width or height in points: its size times the scale of its transform. */
  private static OptionalDouble points(PageElement element, boolean width) {
    if (element.getSize() == null) {
      return OptionalDouble.empty();
    }
    Dimension size = width ? element.getSize().getWidth() : element.getSize().getHeight();
    OptionalDouble base = toPoints(size);
    if (base.isEmpty()) {
      return base;
    }
    AffineTransform transform = element.getTransform();
    Double scale = transform == null ? null : width ? transform.getScaleX() : transform.getScaleY();
    double factor = scale == null ? 1 : Math.abs(scale);
    return OptionalDouble.of(base.getAsDouble() * factor);
  }

  private static OptionalDouble toPoints(Dimension dimension) {
    if (dimension == null || dimension.getMagnitude() == null) {
      return OptionalDouble.empty();
    }
    double magnitude = dimension.getMagnitude();
    return "PT".equals(dimension.getUnit())
        ? OptionalDouble.of(magnitude)
        : OptionalDouble.of(magnitude / EMU_PER_POINT);
  }

  private static Optional<Double> fontSize(TextStyle style) {
    if (style == null) {
      return Optional.empty();
    }
    OptionalDouble points = toPoints(style.getFontSize());
    return points.isPresent() ? Optional.of(points.getAsDouble()) : Optional.empty();
  }

  private static Optional<String> fontFamily(TextStyle style) {
    if (style == null) {
      return Optional.empty();
    }
    if (style.getFontFamily() != null) {
      return Optional.of(style.getFontFamily());
    }
    if (style.getWeightedFontFamily() != null) {
      return Optional.ofNullable(style.getWeightedFontFamily().getFontFamily());
    }
    return Optional.empty();
  }

  /** The slide's speaker notes shape, or empty when the slide has none. */
  static Optional<String> notesObjectId(Page slide) {
    if (slide.getSlideProperties() == null || slide.getSlideProperties().getNotesPage() == null) {
      return Optional.empty();
    }
    Page notes = slide.getSlideProperties().getNotesPage();
    if (notes.getNotesProperties() == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(notes.getNotesProperties().getSpeakerNotesObjectId());
  }

  /** The text of the slide's speaker notes shape; empty when the shape holds none. */
  static String notesText(Page slide, String notesObjectId) {
    Page notes = slide.getSlideProperties().getNotesPage();
    for (PageElement element : orEmpty(notes.getPageElements())) {
      if (notesObjectId.equals(element.getObjectId()) && element.getShape() != null) {
        return text(element.getShape().getText());
      }
    }
    return "";
  }

  /** The tags of a notes text: each line that starts with {@code autoppt:}, stripped. */
  static List<String> tags(String notes) {
    List<String> tags = new ArrayList<>();
    for (String line : notes.split("\\R")) {
      String stripped = line.strip();
      if (stripped.startsWith(TAG_PREFIX)) {
        tags.add(stripped);
      }
    }
    return tags;
  }

  /**
   * Where a placeholder's replacement text starts in the shape after every placeholder in it has
   * been replaced, so styles can name characters of the new text.
   */
  static int offsetAfterReplacement(
      String shapeText, String placeholder, Map<String, String> values) {
    Matcher matcher = PLACEHOLDER.matcher(shapeText);
    int shift = 0;
    while (matcher.find()) {
      if (matcher.group().equals(placeholder)) {
        return matcher.start() + shift;
      }
      String value = values.get(matcher.group());
      if (value != null) {
        shift += value.length() - matcher.group().length();
      }
    }
    return -1;
  }

  private static <T> List<T> orEmpty(List<T> list) {
    return list == null ? List.of() : list;
  }
}
