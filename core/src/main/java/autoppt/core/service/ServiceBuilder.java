package autoppt.core.service;

import autoppt.core.Messages;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.config.EditorKind;
import autoppt.core.config.LayoutKind;
import autoppt.core.config.PresetRow;
import autoppt.core.config.SettingsCheck;
import autoppt.core.config.SlideType;
import autoppt.core.dates.ServiceDate;
import autoppt.core.dates.ServiceDates;
import autoppt.core.log.LogRef;
import autoppt.core.model.RowId;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * The one service being built: its date and its rows in list order (functional-spec R1 to R3, W2,
 * W3, R10, R11). Added 2026-12-25, u4-service-builder code-generation, Step 9.
 *
 * <p>Used on the Swing thread only, and only by the main window's view model; it has no locks and
 * no listeners (performance-design D2, D5). A save or a run gets a {@link #snapshot()}.
 */
public final class ServiceBuilder {

  private static final Logger LOG = LoggerFactory.getLogger(ServiceBuilder.class);

  /** The editors whose rows have a Title field (R10); the Opening Passage is the one exception. */
  private static final Set<EditorKind> TITLED =
      Set.of(
          EditorKind.PASSAGE,
          EditorKind.TEXT_BLOCKS,
          EditorKind.CATECHISM,
          EditorKind.QUOTE,
          EditorKind.HEADER,
          EditorKind.SERMON_HEADER,
          EditorKind.TITLE_ONLY);

  private final ConfigurationSnapshot config;
  private final ServiceDates dates;
  private final BiConsumer<Level, String> log;

  private LocalDate serviceDate;
  private final List<RowSnapshot> rows = new ArrayList<>();
  private Map<String, Object> unknownKeys = Map.of();

  /** An empty service on the coming Sunday; {@link #newService()} fills it. */
  public ServiceBuilder(ConfigurationSnapshot config, Clock clock) {
    this(config, clock, (level, line) -> LOG.atLevel(level).log("{}", line));
  }

  /** For tests: the log lines go to {@code log}. */
  ServiceBuilder(ConfigurationSnapshot config, Clock clock, BiConsumer<Level, String> log) {
    this.config = config;
    this.dates = new ServiceDates(clock);
    this.log = log;
    this.serviceDate = dates.today().serviceDate();
  }

  // The service.

  /**
   * A new service (W2 steps 2 to 4): the rows of presets/normal.yaml in order, each with a new id
   * and empty settings except its title, on the coming Sunday. Nothing of the earlier service is
   * kept (AC3.1.3).
   */
  public void newService() {
    for (String skipped : config.normalPreset().skippedKeys()) {
      log.accept(
          Level.WARN,
          "service preset row skipped file="
              + Configuration.NORMAL_PRESET
              + " type="
              + LogRef.quoted(skipped));
    }
    serviceDate = dates.today().serviceDate();
    unknownKeys = Map.of();
    rows.clear();
    for (PresetRow presetRow : config.normalPreset().rows()) {
      // Configuration has already left out a preset row whose type is not known.
      SlideType type = config.slideType(presetRow.type()).orElseThrow();
      rows.add(newRow(type, presetRow.title()));
    }
  }

  public LocalDate serviceDate() {
    return serviceDate;
  }

  /** The date picker sets the service date (W3). */
  public void setDate(LocalDate date) {
    serviceDate = date;
  }

  /** The rows in list order. */
  public List<RowSnapshot> rows() {
    return List.copyOf(rows);
  }

  /** An unchangeable copy of the service for a save or a run (D2). */
  public ServiceSnapshot snapshot() {
    ServiceDate date =
        new ServiceDate(serviceDate, serviceDate.plusWeeks(1), ServiceDates.text(serviceDate));
    return new ServiceSnapshot(date, rows, unknownKeys);
  }

  // Adding, removing and moving rows (W3).

  /**
   * Adds a row of this type after the selected row, or at the end when none is selected, and
   * returns its id. Any type can be added more than once (AC3.2.3).
   */
  public RowId add(String typeKey, Optional<RowId> afterRow) {
    SlideType type =
        config
            .slideType(typeKey)
            .orElseThrow(() -> new IllegalArgumentException("no slide type " + typeKey));
    RowSnapshot row = newRow(type, Optional.empty());
    int at = afterRow.map(id -> indexOf(id) + 1).orElse(rows.size());
    rows.add(at, row);
    return row.id();
  }

  /**
   * Takes the row out at once, with no question (R3), and returns the row to select next: the one
   * now in its place, else the one before it, else none.
   */
  public Optional<RowId> remove(RowId id) {
    int at = indexOf(id);
    rows.remove(at);
    if (rows.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(rows.get(Math.min(at, rows.size() - 1)).id());
  }

  /** Moves the row one place up; the first row stays where it is. */
  public void moveUp(RowId id) {
    int at = indexOf(id);
    if (at > 0) {
      rows.add(at - 1, rows.remove(at));
    }
  }

  /** Moves the row one place down; the last row stays where it is. */
  public void moveDown(RowId id) {
    int at = indexOf(id);
    if (at < rows.size() - 1) {
      rows.add(at + 1, rows.remove(at));
    }
  }

  // Typing in an editor (W3). Each change replaces the row with its changed copy.

  /** Sets the title, cut at the type's titleMaxLength counted as code points (R10). */
  public void setTitle(RowId id, String title) {
    change(id, row -> row.withTitle(cut(config.slideType(row.type()), title)));
  }

  public void setPassage(RowId id, String passage) {
    change(id, row -> row.withPassage(passage));
  }

  public void setItems(RowId id, List<String> items) {
    change(id, row -> row.withItems(items));
  }

  public void setText(RowId id, String text) {
    change(id, row -> row.withText(text));
  }

  public void setSource(RowId id, String source) {
    change(id, row -> row.withSource(source));
  }

  /** Sets a schedule row's name for the role with this placeholder key. */
  public void setRoleName(RowId id, String placeholderKey, String name) {
    change(
        id,
        row -> {
          Map<String, String> names = new LinkedHashMap<>(row.names());
          names.put(placeholderKey, name);
          return row.withNames(names);
        });
  }

  public void setSpeaker(RowId id, String speaker) {
    change(id, row -> row.withSpeaker(speaker));
  }

  // What the slide list and "+ Add slide" show (frontend-components SlideList, R11).

  /**
   * The row's name in the slide list: its title for a row with a Title field, "Hymn: [title]" or
   * "Hymn: (none chosen)" for a hymn row, otherwise its type's name. A row whose type has no name,
   * or is gone, shows its saved title, else "Unnamed slide" or "Slide no longer available".
   */
  public String rowName(RowSnapshot row) {
    Optional<SlideType> type = config.slideType(row.type());
    if (type.isEmpty()) {
      return titleOr(row, "service.typeGone");
    }
    if (type.get().name().isEmpty()) {
      return titleOr(row, "service.unnamed");
    }
    if (type.get().editorKind().equals(Optional.of(EditorKind.HYMN))) {
      return row.hymnCopy()
          .map(copy -> Messages.get("service.hymnName", copy.title()))
          .orElse(Messages.get("service.hymnNone"));
    }
    if (hasTitleField(type.get()) && !row.title().isBlank()) {
      return row.title();
    }
    return type.get().name().get();
  }

  /**
   * The row's short summary in the slide list: the passage field as typed, the number of items in
   * brackets, "✎" for Chinese Monthly Scripture, and nothing for the others.
   */
  public String rowSummary(RowSnapshot row) {
    Optional<EditorKind> editor = config.slideType(row.type()).flatMap(SlideType::editorKind);
    if (editor.isEmpty()) {
      return "";
    }
    return switch (editor.get()) {
      case PASSAGE, REFERENCE_PASSAGE -> row.passage().strip();
      case TEXT_BLOCKS -> Messages.get("service.itemCount", row.items().size());
      case TITLE_ONLY -> Messages.get("service.toDoMark");
      case HYMN, CATECHISM, QUOTE, SCHEDULE, HEADER, SERMON_HEADER, STATIC -> "";
    };
  }

  /**
   * The "+ Add slide" menu: every type that has a name, in file order, the static types apart. A
   * type with no name is left out and logged with the file, the type and the key (R11).
   */
  public AddSlideMenu addSlideMenu() {
    List<AddSlideMenu.Choice> slides = new ArrayList<>();
    List<AddSlideMenu.Choice> statics = new ArrayList<>();
    for (SlideType type : config.slideTypes()) {
      if (type.name().isEmpty()) {
        log.accept(
            Level.WARN,
            "service type has no name file="
                + Configuration.SLIDE_TYPES
                + " type="
                + LogRef.quoted(type.key())
                + " key="
                + LogRef.quoted("name"));
        continue;
      }
      AddSlideMenu.Choice choice = new AddSlideMenu.Choice(type.key(), type.name().get());
      if (LayoutKind.of(type.layoutKind()).equals(Optional.of(LayoutKind.STATIC))) {
        statics.add(choice);
      } else {
        slides.add(choice);
      }
    }
    return new AddSlideMenu(slides, statics);
  }

  // Helpers.

  /** A new row with a new id: the preset row's title, else the type's defaultTitle, else empty. */
  private static RowSnapshot newRow(SlideType type, Optional<String> presetTitle) {
    String title = presetTitle.or(type::defaultTitle).orElse("");
    RowId id = new RowId(UUID.randomUUID().toString());
    return RowSnapshot.empty(id, type.key(), cut(Optional.of(type), title));
  }

  /** The title cut at the type's titleMaxLength code points; not cut when the type has none. */
  private static String cut(Optional<SlideType> type, String title) {
    if (type.isEmpty() || type.get().titleMaxLength().isEmpty()) {
      return title;
    }
    int most = type.get().titleMaxLength().getAsInt();
    if (title.codePointCount(0, title.length()) <= most) {
      return title;
    }
    return title.substring(0, title.offsetByCodePoints(0, most));
  }

  /** R10: a Title field for these editors, except the Opening Passage, known by its tag. */
  private static boolean hasTitleField(SlideType type) {
    boolean titled = type.editorKind().map(TITLED::contains).orElse(false);
    return titled && !type.tags().contains(SettingsCheck.OPENING_PASSAGE_TAG);
  }

  private static String titleOr(RowSnapshot row, String key) {
    return row.title().isBlank() ? Messages.get(key) : row.title();
  }

  private void change(RowId id, UnaryOperator<RowSnapshot> change) {
    int at = indexOf(id);
    rows.set(at, change.apply(rows.get(at)));
  }

  private int indexOf(RowId id) {
    for (int i = 0; i < rows.size(); i++) {
      if (rows.get(i).id().equals(id)) {
        return i;
      }
    }
    throw new IllegalArgumentException("no row " + id.value() + " in the service");
  }
}
