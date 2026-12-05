package autoppt.google;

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
import com.google.api.services.slides.v1.model.Presentation;
import com.google.api.services.slides.v1.model.TableCell;
import com.google.api.services.slides.v1.model.TableRow;
import com.google.api.services.slides.v1.model.TextContent;
import com.google.api.services.slides.v1.model.TextElement;
import com.google.api.services.slides.v1.model.TextStyle;
import java.util.ArrayList;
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
 * speaker notes, the placeholders with their box size and font, the schedule roles, the
 * hymn-background pool, and, for the writer, every element id and the notes shape of each slide.
 */
final class PresentationReading {

  static final String TAG_PREFIX = "autoppt:";
  static final String HYMN_BACKGROUND = "autoppt:hymn-background";
  static final String SCHEDULE = "autoppt:schedule";

  /** A placeholder as written in the template, for example {@code {Text}}. */
  static final Pattern PLACEHOLDER = Pattern.compile("\\{[A-Za-z][A-Za-z0-9 _-]*\\}");

  private static final double EMU_PER_POINT = 12_700;

  private PresentationReading() {}

  /** One text shape of a slide, with the text runs it was read from. */
  record Shape(
      String objectId, String text, List<Run> runs, OptionalDouble width, OptionalDouble height) {}

  /** One text run: where it starts in the shape's text, its length, and its style. */
  record Run(int start, int length, Optional<Double> fontSizePt, Optional<String> fontFamily) {}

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
   * @param tables the text of each table cell, by table, row and column
   */
  record SlideView(
      String objectId,
      List<String> tags,
      List<String> elementIds,
      List<Shape> shapes,
      Optional<String> notesObjectId,
      boolean notesHaveText,
      List<List<List<String>>> tables) {

    /** The first shape whose text holds the placeholder. */
    Optional<Shape> shapeWith(String placeholder) {
      return shapes.stream().filter(s -> s.text().contains(placeholder)).findFirst();
    }
  }

  static List<SlideView> slides(Presentation presentation) {
    List<SlideView> views = new ArrayList<>();
    for (Page slide : orEmpty(presentation.getSlides())) {
      List<String> elementIds = new ArrayList<>();
      List<Shape> shapes = new ArrayList<>();
      List<List<List<String>>> tables = new ArrayList<>();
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
          placeholders.add(placeholder(shape, matcher.group(), matcher.start()));
        }
        if (any) {
          shape.runs().forEach(r -> r.fontFamily().ifPresent(fonts::add));
        }
      }
      slides.add(new TemplateSlide(view.objectId(), view.tags(), placeholders, fonts));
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

  private static Placeholder placeholder(Shape shape, String name, int at) {
    Optional<Run> run =
        shape.runs().stream()
            .filter(r -> at >= r.start() && at < r.start() + r.length())
            .findFirst();
    Optional<Double> fontSize = run.flatMap(Run::fontSizePt);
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
    return new Placeholder(name, box, run.flatMap(Run::fontFamily));
  }

  private static List<ScheduleRole> scheduleRoles(SlideView view) {
    List<ScheduleRole> roles = new ArrayList<>();
    for (List<List<String>> table : view.tables()) {
      for (List<String> row : table) {
        if (row.size() < 2) {
          continue;
        }
        Matcher key = PLACEHOLDER.matcher(row.get(1));
        String label = row.get(0).strip();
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
      List<List<List<String>>> tables) {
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
    for (TextElement part : orEmpty(element.getShape().getText().getTextElements())) {
      String content = null;
      TextStyle style = null;
      if (part.getTextRun() != null) {
        content = part.getTextRun().getContent();
        style = part.getTextRun().getStyle();
      } else if (part.getAutoText() != null) {
        content = part.getAutoText().getContent();
        style = part.getAutoText().getStyle();
      }
      if (content == null) {
        continue;
      }
      runs.add(new Run(text.length(), content.length(), fontSize(style), fontFamily(style)));
      text.append(content);
    }
    return new Shape(
        element.getObjectId(),
        text.toString(),
        runs,
        points(element, true),
        points(element, false));
  }

  private static List<List<String>> table(PageElement element) {
    List<List<String>> rows = new ArrayList<>();
    for (TableRow row : orEmpty(element.getTable().getTableRows())) {
      List<String> cells = new ArrayList<>();
      for (TableCell cell : orEmpty(row.getTableCells())) {
        cells.add(text(cell.getText()));
      }
      rows.add(cells);
    }
    return rows;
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

  private static Optional<String> notesObjectId(Page slide) {
    if (slide.getSlideProperties() == null || slide.getSlideProperties().getNotesPage() == null) {
      return Optional.empty();
    }
    Page notes = slide.getSlideProperties().getNotesPage();
    if (notes.getNotesProperties() == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(notes.getNotesProperties().getSpeakerNotesObjectId());
  }

  private static String notesText(Page slide, String notesObjectId) {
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
