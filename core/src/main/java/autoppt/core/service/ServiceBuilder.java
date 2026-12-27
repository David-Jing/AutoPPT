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
import autoppt.core.layout.TextBlockLayout;
import autoppt.core.log.LogRef;
import autoppt.core.model.Hymn;
import autoppt.core.model.RowId;
import autoppt.core.model.ScheduleRole;
import autoppt.core.run.MissingContent;
import autoppt.core.run.RunRequest;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * The one service being built: its date and its rows in list order (functional-spec R1 to R3, W2,
 * W3, R10, R11). Added 2026-12-25, u4-service-builder code-generation, Step 9. Step 10 added the
 * saved service, the row warnings (R6 to R9), the passage check results (R8), the hymn rows (R12)
 * and the past date (R7). Step 11 added what the rows hand the run (R14, R15).
 *
 * <p>Used on the Swing thread only, and only by the main window's view model; it has no locks and
 * no listeners (performance-design D2, D5). A save or a run gets a {@link #snapshot()}, and undo
 * goes back to one with {@link #restore} (Changed 2026-12-25, u4-service-builder code-generation,
 * Step 20 feedback).
 */
public final class ServiceBuilder {

  private static final Logger LOG = LoggerFactory.getLogger(ServiceBuilder.class);

  /**
   * The editors whose rows have a Title field (R10); the Opening Passage is the one exception.
   * Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: the sermon takes
   * the Sermon Header's place.
   */
  private static final Set<EditorKind> TITLED =
      Set.of(
          EditorKind.PASSAGE,
          EditorKind.TEXT_BLOCKS,
          EditorKind.CATECHISM,
          EditorKind.QUOTE,
          EditorKind.HEADER,
          EditorKind.SERMON,
          EditorKind.TITLE_ONLY);

  /** A passage check: the row and the field text it was made for (R8). */
  private record Checked(RowId row, String text) {}

  /**
   * A number typed at the start of an item's line: any digits, then "." or ")", then a space, a tab
   * or the end of the line. Added 2026-12-26, u4-service-builder code-generation, Step 20 review
   * answers.
   */
  private static final Pattern TYPED_NUMBER = Pattern.compile("^[ \\t]*[0-9]+[.)](?:[ \\t]+|$)");

  private ConfigurationSnapshot config;
  private final Clock clock;
  private final ServiceDates dates;
  private final BiConsumer<Level, String> log;

  private LocalDate serviceDate;
  private final List<RowSnapshot> rows = new ArrayList<>();
  private Map<String, Object> unknownKeys = Map.of();

  /**
   * Every passage check's result, in memory for the session only (FR5.11). Each counts only for its
   * row while the field holds the text checked, so undoing New service or a passage change brings
   * the warning back with no new check. Changed 2026-12-25, u4-service-builder code-generation,
   * Step 20 review fixes.
   */
  private final Map<Checked, Optional<PassageProblem>> checks = new HashMap<>();

  /** The shared library's hymns as last read, by id (R12). */
  private final Map<String, Hymn> library = new HashMap<>();

  /**
   * The template's schedule roles by placeholder key, once read; until then every saved name
   * counts. Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  private Optional<Set<String>> roleKeys = Optional.empty();

  /** An empty service on the coming Sunday; {@link #newService()} fills it. */
  public ServiceBuilder(ConfigurationSnapshot config, Clock clock) {
    this(config, clock, (level, line) -> LOG.atLevel(level).log("{}", line));
  }

  /** For tests: the log lines go to {@code log}. */
  ServiceBuilder(ConfigurationSnapshot config, Clock clock, BiConsumer<Level, String> log) {
    this.config = config;
    this.clock = clock;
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
    // The new rows have new ids, so no earlier check applies to them; undo can still use it.
    for (PresetRow presetRow : config.normalPreset().rows()) {
      // Configuration has already left out a preset row whose type is not known.
      SlideType type = config.slideType(presetRow.type()).orElseThrow();
      rows.add(newRow(type, presetRow.title()));
    }
  }

  /**
   * The saved service, as it was left (W1, AC3.4.1): its date, its rows and the keys this app does
   * not know. A row whose type is no longer in slide-types.yaml stays with its settings (R6).
   */
  public void open(ServiceSnapshot saved) {
    restore(saved);
    checks.clear();
  }

  /**
   * Goes back to an earlier copy of this service, for undo and redo: its date, its rows and the
   * keys this app does not know. The passage check results are kept; each counts only for the text
   * it was made for. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
   */
  public void restore(ServiceSnapshot earlier) {
    serviceDate = earlier.serviceDate().serviceDate();
    unknownKeys = earlier.unknownKeys();
    rows.clear();
    rows.addAll(earlier.rows());
  }

  /**
   * The configuration read again after Check for updates (W8 step 4). The rows stay as they are;
   * their names and warnings follow the new configuration.
   */
  public void configurationChanged(ConfigurationSnapshot newConfig) {
    config = newConfig;
  }

  public LocalDate serviceDate() {
    return serviceDate;
  }

  /** The date picker sets the service date (W3). */
  public void setDate(LocalDate date) {
    serviceDate = date;
  }

  /** Whether the date is before today in the computer's time zone, for the past-date line (R7). */
  public boolean dateHasPassed() {
    return serviceDate.isBefore(LocalDate.now(clock));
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
   * now in its place, else the one before it, else none. The row's passage checks are kept, so that
   * undo brings its warning back with it. Changed 2026-12-25, u4-service-builder code-generation,
   * Step 20 feedback.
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

  /** Sets the passage field; a check made for other text does not count for it (R8). */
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

  /**
   * Sets a schedule row's name for the role with this placeholder key. A blank name takes the key
   * out, so a name typed and then deleted leaves the row as it was, with no undo step that changes
   * nothing on screen (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review
   * fixes).
   */
  public void setRoleName(RowId id, String placeholderKey, String name) {
    change(
        id,
        row -> {
          Map<String, String> names = new LinkedHashMap<>(row.names());
          if (name.isBlank()) {
            names.remove(placeholderKey);
          } else {
            names.put(placeholderKey, name);
          }
          return row.withNames(names);
        });
  }

  public void setSpeaker(RowId id, String speaker) {
    change(id, row -> row.withSpeaker(speaker));
  }

  // Passage checks (W4, R8).

  /**
   * Keeps the result of a passage check made for {@code checkedText}, and returns true. A result
   * for text the field no longer holds comes too late: it is ignored, and false is returned.
   */
  public boolean applyCheck(RowId id, String checkedText, Optional<PassageProblem> problem) {
    if (!rows.get(indexOf(id)).passage().equals(checkedText)) {
      return false;
    }
    checks.put(new Checked(id, checkedText), problem);
    return true;
  }

  // The schedule's roles (Added 2026-12-25, u4-service-builder code-generation, Step 20 review
  // fixes).

  /**
   * The template's schedule roles, as read from it. The schedule's warning then counts only the
   * names saved under these roles, as the run does.
   */
  public void templateRolesRead(List<ScheduleRole> roles) {
    roleKeys =
        Optional.of(roles.stream().map(ScheduleRole::placeholderKey).collect(Collectors.toSet()));
  }

  // Hymn rows (R12).

  /** The hymn chosen in the picker: the row keeps its id and a copy of its title and blocks. */
  public void chooseHymn(RowId id, Hymn hymn) {
    library.put(hymn.hymnId(), hymn);
    change(id, row -> row.withHymn(hymn.hymnId(), copyOf(hymn)));
  }

  /**
   * The library as just read (opening the main window, after Check for updates): each hymn row
   * found by id has its copy refreshed to the shared version; a row whose hymn is gone keeps its
   * copy.
   */
  public void matchHymns(List<Hymn> hymns) {
    library.clear();
    hymns.forEach(hymn -> library.put(hymn.hymnId(), hymn));
    for (int i = 0; i < rows.size(); i++) {
      RowSnapshot row = rows.get(i);
      Optional<Hymn> shared = row.hymnId().map(library::get);
      if (shared.isPresent()) {
        rows.set(i, row.withHymn(shared.get().hymnId(), copyOf(shared.get())));
      }
    }
  }

  /** Whether the row's hymn is no longer in the shared library, so its copy is used (R12). */
  public boolean isHymnGone(RowSnapshot row) {
    return row.hymnId().isPresent() && !library.containsKey(row.hymnId().get());
  }

  // Row warnings (R9).

  /**
   * The row's warning, the first that applies: the type is gone (R6); the type lacks a setting the
   * editor reads; no hymn is chosen; the passage field is empty; the last check of the field as it
   * is now found a problem; the row still needs something typed for its editor ({@link
   * MissingContent}, the run's rule too). Empty when none applies. A sermon row's passage may be
   * empty, so only the check of a filled field warns (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 3 and Step 20 feedback 9). A text-blocks row with no item
   * that has text is no warning: it makes no slides (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 10-11).
   */
  public Optional<String> warning(RowSnapshot row) {
    Optional<SlideType> found = config.slideType(row.type());
    if (found.isEmpty()) {
      return Optional.of(Messages.get("run.typeGone"));
    }
    SlideType type = found.get();
    if (lacksASetting(type)) {
      return Optional.of(Messages.get("run.settingMissing"));
    }
    Optional<EditorKind> editor = type.editorKind();
    if (editor.equals(Optional.of(EditorKind.HYMN)) && row.hymnId().isEmpty()) {
      return Optional.of(Messages.get("run.chooseHymn"));
    }
    boolean passage =
        editor.equals(Optional.of(EditorKind.PASSAGE))
            || editor.equals(Optional.of(EditorKind.REFERENCE_PASSAGE));
    boolean emptyField = row.passage().replace(";", "").isBlank();
    if (passage && emptyField) {
      return Optional.of(Messages.get("run.choosePassage"));
    }
    if ((passage || editor.equals(Optional.of(EditorKind.SERMON))) && !emptyField) {
      Optional<String> checked = checkReason(row);
      if (checked.isPresent()) {
        return checked;
      }
    }
    // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9.
    return editor
        .flatMap(kind -> MissingContent.of(kind, runRow(row), roleKeys))
        .map(MissingContent::reason);
  }

  /**
   * Whether the row has nothing to make, by the run's own rule ({@link
   * RunRequest.Row#makesNoSlides}, which counts only items with visible text); a row whose type is
   * gone is warned instead, so it is not one. While every row is one, Make slides is off (R16).
   * Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12.
   */
  public boolean makesNoSlides(RowSnapshot row) {
    return config.slideType(row.type()).map(runRow(row)::makesNoSlides).orElse(false);
  }

  /** The problem a check found in the passage field as it is now, if any (R8). */
  private Optional<String> checkReason(RowSnapshot row) {
    return checks
        .getOrDefault(new Checked(row.id(), row.passage()), Optional.empty())
        .map(ServiceBuilder::reason);
  }

  // What the rows hand the run (R14, R15; added 2026-12-25, Step 11).

  /**
   * The run's request from a snapshot: one row per row in list order, the template id, the service
   * date and the delete-last-week option. A row whose type is gone is handed as it is, so the run
   * makes it a Problem (R22).
   */
  public RunRequest toRunRequest(
      ServiceSnapshot service, String templateId, boolean deleteLastWeeks) {
    List<RunRequest.Row> runRows = new ArrayList<>();
    for (RowSnapshot row : service.rows()) {
      runRows.add(runRow(row));
    }
    return new RunRequest(templateId, service.serviceDate(), runRows, deleteLastWeeks);
  }

  /**
   * One row for the run: the title only for a type with a Title field (none for a reference-titled
   * passage), for a text-blocks type the items one by one and no text, and the hymn (R14). Changed
   * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5. Only the items that have
   * text are handed, numbered or not (Changed 2026-12-25, u4-service-builder code-generation, Step
   * 20 feedback 12); with none, the run makes no slides for the row (Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 10-11). The items are no longer joined
   * into the text too, since nothing read it (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes).
   */
  private RunRequest.Row runRow(RowSnapshot row) {
    Optional<SlideType> type = config.slideType(row.type());
    boolean titled = type.map(ServiceBuilder::hasTitleField).orElse(true);
    Optional<SlideType> textBlocks = type.filter(SlideType::hasTextBlocksEditor);
    List<String> items =
        textBlocks
            .map(t -> itemTexts(row.items(), t.numberedItems().orElse(false)))
            .orElse(List.of());
    String text = textBlocks.isPresent() ? "" : row.text();
    return new RunRequest.Row(
        row.id(),
        row.type(),
        titled ? row.title() : "",
        row.passage(),
        hymnOf(row),
        text,
        row.source(),
        row.names(),
        row.speaker(),
        items);
  }

  /** The shared version of the row's hymn, else its copy when the hymn is gone (R12). */
  private Optional<Hymn> hymnOf(RowSnapshot row) {
    if (row.hymnId().isEmpty()) {
      return Optional.empty();
    }
    String id = row.hymnId().get();
    Hymn shared = library.get(id);
    if (shared != null) {
      return Optional.of(shared);
    }
    return row.hymnCopy()
        .map(
            copy ->
                new Hymn(
                    id,
                    copy.title(),
                    "",
                    List.of(),
                    copy.blocks(),
                    Optional.empty(),
                    Optional.empty(),
                    ""));
  }

  /**
   * The text of each item that has text, in order (R15). Numbered, each is one item of a numbered
   * list, starting with its number ("1.", "2."), and every later line of an item is indented by its
   * marker's width so it stays under that item's number; an empty line stays empty. Changed
   * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5. An item with no text is
   * left out before the numbering, so the numbers start at 1 with no gaps (Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 12). "Has text" is {@link
   * TextBlockLayout#hasVisibleText} (Changed 2026-12-25, u4-service-builder code-generation, Step
   * 20 review fixes).
   */
  private static List<String> itemTexts(List<String> items, boolean numbered) {
    List<String> written = items.stream().filter(TextBlockLayout::hasVisibleText).toList();
    if (!numbered) {
      return written;
    }
    List<String> parts = new ArrayList<>();
    for (int i = 0; i < written.size(); i++) {
      parts.add(numberedItem(i + 1, written.get(i)));
    }
    return parts;
  }

  /**
   * The item as item {@code number} of a numbered list. Blank lines before its first line are left
   * out, since they would end the list item before its text (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes). A number typed at the start of the first line ({@link
   * #TYPED_NUMBER}) is left out, so the item shows the app's number only; a line that held nothing
   * else is left out too, with the blank lines after it (Changed 2026-12-26, u4-service-builder
   * code-generation, Step 20 review answers).
   */
  private static String numberedItem(int number, String item) {
    String marker = number + ". ";
    String indent = " ".repeat(marker.length());
    String[] lines = item.split("\n", -1);
    int first = firstLineWithText(lines, 0);
    String head = lines[first];
    Matcher typed = TYPED_NUMBER.matcher(head);
    if (typed.find()) {
      head = head.substring(typed.end());
      if (isBlankLine(head) && first < lines.length - 1) {
        first = firstLineWithText(lines, first + 1);
        head = lines[first].stripLeading();
      }
    }
    StringBuilder text = new StringBuilder(marker).append(head);
    for (int i = first + 1; i < lines.length; i++) {
      text.append('\n');
      if (!lines[i].isEmpty()) {
        text.append(indent).append(lines[i]);
      }
    }
    return text.toString();
  }

  /** The first line from {@code from} on that is not blank, else the last line. */
  private static int firstLineWithText(String[] lines, int from) {
    int at = from;
    while (at < lines.length - 1 && isBlankLine(lines[at])) {
      at++;
    }
    return at;
  }

  /** Whether the line holds only spaces, no-break and other Unicode spaces too. */
  private static boolean isBlankLine(String line) {
    return line.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c));
  }

  // What the slide list and "+ Add slide" show (frontend-components SlideList, R11).

  /**
   * The row's name in the slide list and at the head of its editor: its type's name, never its
   * title; "Unnamed slide" for a type with no name and "Slide no longer available" for a type that
   * is gone. Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3.
   */
  public String listName(RowSnapshot row) {
    Optional<SlideType> type = config.slideType(row.type());
    if (type.isEmpty()) {
      return Messages.get("service.typeGone");
    }
    return type.get().name().orElseGet(() -> Messages.get("service.unnamed"));
  }

  /**
   * Whether the row's editor shows a Title field (R10): a type whose editor has one, except the
   * Opening Passage; never a row whose type is gone. Added 2026-12-25, u4-service-builder
   * code-generation, Step 16, so the editors follow the same rule as the run.
   */
  public boolean hasTitleField(RowSnapshot row) {
    return config.slideType(row.type()).map(ServiceBuilder::hasTitleField).orElse(false);
  }

  /**
   * The row's main setting, at the right in the slide list: the passage field as typed; the chosen
   * hymn's title (the shared one, else its copy's); the number of items with text in brackets; the
   * first line with visible text of a Catechism's body, without its Markdown marks; the typed title
   * of a header or sermon row; a quote's source as typed; "✎" for Chinese Monthly Scripture; the
   * saved title of a row whose type is gone; nothing for the others. The progress dialog and the
   * support text use {@link #progressSummary}. Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 5, and 2026-12-26, u4-service-builder code-generation, Step
   * 20 feedback 15-20.
   */
  public String rowSummary(RowSnapshot row) {
    Optional<SlideType> type = config.slideType(row.type());
    if (type.isEmpty()) {
      return row.title().strip();
    }
    Optional<EditorKind> editor = type.get().editorKind();
    if (editor.isEmpty()) {
      return "";
    }
    return switch (editor.get()) {
      case PASSAGE, REFERENCE_PASSAGE -> row.passage().strip();
      case HYMN -> hymnOf(row).map(Hymn::title).orElse("");
      // Only the items that have text (Changed 2026-12-25, u4-service-builder code-generation,
      // Step 20 review fixes).
      case TEXT_BLOCKS ->
          Messages.get(
              "service.itemCount",
              row.items().stream().filter(TextBlockLayout::hasVisibleText).count());
      // Its body's first line, not its title (Changed 2026-12-26, u4-service-builder
      // code-generation, Step 20 feedback 15-20).
      case CATECHISM -> TextBlockLayout.firstVisibleLine(row.text());
      case HEADER, SERMON -> row.title().strip();
      case TITLE_ONLY -> Messages.get("service.toDoMark");
      case QUOTE -> row.source().strip();
      case SCHEDULE, STATIC -> "";
    };
  }

  /**
   * The setting beside the row's name in the progress dialog and the support text: {@link
   * #rowSummary}, but nothing for a title-only row, whose "✎" is the slide list's mark of work to
   * do before a run. Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5.
   * Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: a run has no to
   * do state.
   */
  public String progressSummary(RowSnapshot row) {
    boolean titleOnly =
        config
            .slideType(row.type())
            .flatMap(SlideType::editorKind)
            .filter(EditorKind.TITLE_ONLY::equals)
            .isPresent();
    return titleOnly ? "" : rowSummary(row);
  }

  /**
   * The name of every slide type that has one, in file order, the static types too; the slide list
   * is made wide enough for the longest. Added 2026-12-26, u4-service-builder code-generation, Step
   * 20 feedback 15-20.
   */
  public List<String> typeNames() {
    return config.slideTypes().stream().flatMap(type -> type.name().stream()).toList();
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

  /**
   * R9 item 1: the type has no name, a type with a Title field has no titleMaxLength, or a type
   * whose editor is text-blocks has no numberedItems.
   */
  private static boolean lacksASetting(SlideType type) {
    return type.name().isEmpty()
        || (hasTitleField(type) && type.titleMaxLength().isEmpty())
        || (type.hasTextBlocksEditor() && type.numberedItems().isEmpty());
  }

  private static String reason(PassageProblem problem) {
    return switch (problem.kind()) {
      case NOT_FOUND -> Messages.get("run.notFound", problem.piece());
      case TOO_LARGE -> Messages.get("run.tooLarge");
    };
  }

  private static HymnCopy copyOf(Hymn hymn) {
    return new HymnCopy(hymn.title(), hymn.blocks());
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
