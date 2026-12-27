package autoppt.core.run;

import autoppt.core.Messages;
import autoppt.core.config.AppConfig;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.config.LayoutKind;
import autoppt.core.config.SettingsCheck;
import autoppt.core.config.SlideType;
import autoppt.core.dates.ServiceDate;
import autoppt.core.layout.HymnLayout;
import autoppt.core.layout.LayoutException;
import autoppt.core.layout.PassageLayout;
import autoppt.core.layout.SimpleSlideLayout;
import autoppt.core.layout.TextBlockLayout;
import autoppt.core.log.LogRef;
import autoppt.core.log.SafeThrowableFormatter;
import autoppt.core.model.DriveFile;
import autoppt.core.model.Passage;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.RowId;
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.SlideRef;
import autoppt.core.model.SlidesFile;
import autoppt.core.model.TemplateInfo;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.ports.SlidesCleanerPort;
import autoppt.core.ports.TemplateCopyPort;
import autoppt.core.ports.TemplateReaderPort;
import autoppt.core.run.RunRequest.Row;
import autoppt.core.time.MonotonicClock;
import autoppt.core.time.RetryOnce;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * The Make slides run over every row of the service (functional-spec SM4, W6, R16, R17; U3 plan
 * Step 11). The order is:
 *
 * <ol>
 *   <li>check access and read the template;
 *   <li>make a Problem of every row that can't be made: its slide type is gone or has no name, no
 *       hymn is chosen, or the passage field of a passage row is empty (R22; Changed 2026-12-25,
 *       u4-service-builder code-generation, Step 3: a type that is gone was a stop of the whole
 *       run). A sermon row with an empty passage is no Problem: it makes its header slide only
 *       (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). A catechism
 *       with no body, a quote with no text, a sermon with no title or speaker and a schedule with
 *       no name under the template's roles are Problems too ({@link MissingContent}; Changed
 *       2026-12-25, u4-service-builder code-generation, Step 20 feedback 9 and Step 20 review
 *       fixes). A text-blocks row with no item that has text is not: it makes no slides, needs no
 *       template slide, layout or write, and ends Done (Changed 2026-12-25, u4-service-builder
 *       code-generation, Step 20 feedback 10-11);
 *   <li>the settings check of the other rows and of app.yaml's pptName, once, before any passage is
 *       fetched: a missing setting or a layout kind that is not known ends the run with "A setting
 *       is missing from the shared library. Ask the developer." (pptName added 2026-12-26,
 *       u4-service-builder code-generation, Step 20 feedback 26-27);
 *   <li>check every row in list order: fetch its passage if it has one and lay it out with the
 *       layout of its kind. A row that cannot be made is a Problem; when any row is, the rows that
 *       checked out fine are Skipped and no PPT is made (all or nothing, U3 Q11). When every row
 *       checks out and none has anything to make, the run ends here: no PPT, no Trash, every row
 *       Done (R37; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12);
 *   <li>copy the template, named by app.yaml's pptName with the service date, clear the copy's
 *       speaker notes, write each row (it is In progress while written), finish and mark finished;
 *       then every row is Done. (Changed 2026-12-26, u4-service-builder code-generation, Step 20
 *       feedback 26-27.)
 * </ol>
 *
 * <p>Nothing is written in Drive before every row has a plan. The copy is never retried; clearing
 * the notes and each row write are retried once by {@link RetryOnce}. Any failure after the copy
 * stops the run, moves the copy to the Trash and says "Couldn't make the slides. Try again. ..."
 * with Try again. Three keep their own message: a lost connection leaves the copy marked in
 * progress, and an expired sign-in and a full Drive still trash it. A failed Trash adds nothing to
 * the message. "Ask the developer for a new setup file." also offers Try again.
 */
public final class MakeSlidesRun {

  private static final Logger LOG = LoggerFactory.getLogger(MakeSlidesRun.class);
  private static final Set<Kind> STOPS_THE_RUN =
      Set.of(Kind.ConnectionLost, Kind.SignInExpired, Kind.DriveFull);

  /**
   * What stops the run when a Google call fails: the kinds above plus {@code KeyRejected}, the
   * Google client refused (contract C2). An ESV {@code KeyRejected} stays a row Problem.
   */
  private static final Set<Kind> STOPS_A_GOOGLE_CALL =
      Set.of(Kind.ConnectionLost, Kind.SignInExpired, Kind.DriveFull, Kind.KeyRejected);

  private static final SafeThrowableFormatter SAFE_TEXT = new SafeThrowableFormatter();

  private static final String TITLE = "{Title}";

  private final TemplateReaderPort reader;
  private final TemplateCopyPort copier;
  private final SlideWriterPort writer;
  private final BibleSource bible;
  private final RetryOnce retry;
  private final ConfigurationSnapshot config;
  private final PassageLayout passageLayout;
  private final HymnLayout hymnLayout;
  private final TextBlockLayout textBlockLayout;
  private final SimpleSlideLayout simpleSlideLayout;

  /** The clean-up after a finished run (W7, R24). */
  private final SlidesCleanerPort cleaner;

  /** Times the run for its end line (D6). */
  private final MonotonicClock clock;

  /** Where each log line goes: the class logger, or a test's list. */
  private final BiConsumer<Level, String> log;

  /**
   * Whether a run is going in this app. A run object is made for each run, so the guard is shared
   * by all of them: a second run while one goes is refused (R23; Changed 2026-12-25,
   * u4-service-builder code-generation, Step 4).
   */
  private static final AtomicBoolean RUNNING = new AtomicBoolean();

  /** A run over these ports; the notes clear and the row writes go through {@code retry}. */
  public MakeSlidesRun(
      TemplateReaderPort reader,
      TemplateCopyPort copier,
      SlideWriterPort writer,
      BibleSource bible,
      RetryOnce retry,
      ConfigurationSnapshot config,
      PassageLayout passageLayout,
      HymnLayout hymnLayout,
      TextBlockLayout textBlockLayout,
      SimpleSlideLayout simpleSlideLayout,
      SlidesCleanerPort cleaner,
      MonotonicClock clock) {
    this(
        reader,
        copier,
        writer,
        bible,
        retry,
        config,
        passageLayout,
        hymnLayout,
        textBlockLayout,
        simpleSlideLayout,
        cleaner,
        clock,
        (level, line) -> LOG.atLevel(level).log("{}", line));
  }

  /** A run whose log lines go to {@code log}; for tests, since core tests have no log provider. */
  MakeSlidesRun(
      TemplateReaderPort reader,
      TemplateCopyPort copier,
      SlideWriterPort writer,
      BibleSource bible,
      RetryOnce retry,
      ConfigurationSnapshot config,
      PassageLayout passageLayout,
      HymnLayout hymnLayout,
      TextBlockLayout textBlockLayout,
      SimpleSlideLayout simpleSlideLayout,
      SlidesCleanerPort cleaner,
      MonotonicClock clock,
      BiConsumer<Level, String> log) {
    this.cleaner = cleaner;
    this.clock = clock;
    this.log = log;
    this.reader = reader;
    this.copier = copier;
    this.writer = writer;
    this.bible = bible;
    this.retry = retry;
    this.config = config;
    this.passageLayout = passageLayout;
    this.hymnLayout = hymnLayout;
    this.textBlockLayout = textBlockLayout;
    this.simpleSlideLayout = simpleSlideLayout;
  }

  /**
   * A stop: the kind, the plain notices for the status area, whether to offer Try again, and the
   * code and exception class for the support facts (R26).
   */
  private static final class Stop extends Exception {
    private static final long serialVersionUID = 1L;
    final Kind kind;
    final List<String> notices;
    final boolean tryAgain;
    String code = "";
    String exceptionClass = "";

    Stop(Kind kind, List<String> notices) {
      this(kind, notices, notices.contains(Messages.get("run.newSetupFile")));
    }

    Stop(Kind kind, List<String> notices, boolean tryAgain) {
      super(kind.name(), null, false, false);
      this.kind = kind;
      this.notices = notices;
      this.tryAgain = tryAgain;
    }

    /** The stop of a port failure: its code and its class name, never its message. */
    Stop because(PortFailure failure) {
      code = failure.code();
      exceptionClass = failure.getClass().getName();
      return this;
    }

    /** The stop of any other exception: the UNEXPECTED code and its class name. */
    Stop because(RuntimeException e) {
      code = SupportFacts.UNEXPECTED;
      exceptionClass = e.getClass().getName();
      return this;
    }

    /** A stop by the run's own rule, with no exception. */
    Stop coded(String ownCode) {
      code = ownCode;
      return this;
    }
  }

  /**
   * A row that checked out fine: its plan, and the reference ESV returned for its passage, if it
   * has one (a sermon row with an empty passage has none). (Changed 2026-12-26, u4-service-builder
   * code-generation, Step 20 feedback 26-27.)
   */
  private record Prepared(Row row, PlannedRow plan, Optional<String> reference) {}

  /** What one run has done so far. */
  private static final class Attempt {
    final Set<RowId> rowsEnded = new HashSet<>();
    final List<Prepared> prepared = new ArrayList<>();
    int rows;
    long startNanos;
    int slidesMade;
    SlidesFile copy;
    URI link;
    boolean finished;

    /**
     * Whether the clean-up has started, so it never runs twice, and the notices it has made so far.
     * (Changed 2026-12-26, u4-service-builder code-generation, review-02 answers.)
     */
    boolean cleanUpStarted;

    final List<String> cleanUpNotices = new ArrayList<>();
    boolean ended;
    boolean tryAgain;

    /** The row being checked or written, and its fetched reference, for the support facts. */
    RowId atRow;

    String atReference;

    void at(RowId row, String reference) {
      atRow = row;
      atReference = reference;
    }
  }

  /**
   * Runs the service and reports every event to the listener. It never throws: an unexpected error
   * from an adapter or a layout ends the run STOPPED with {@code Unexpected} (after the copy, as
   * any failure after the copy does), unless the copy was already marked finished, in which case
   * the run ends FINISHED with its link and the clean-up's notices: the clean-up still runs, unless
   * it had already started (Changed 2026-12-26, u4-service-builder code-generation, review-02
   * answers). Each row gets exactly one final event and {@code runEnded} is sent exactly once.
   */
  public void run(RunRequest request, RunListener listener) {
    if (!RUNNING.compareAndSet(false, true)) {
      refused(listener);
      return;
    }
    try {
      runAlone(request, listener);
    } finally {
      RUNNING.set(false);
    }
  }

  /**
   * A second run while one goes ends at once, STOPPED, with no row event. The app never asks for
   * one: Make slides is off while a run goes (R16, R23).
   */
  private void refused(RunListener listener) {
    log.accept(Level.WARN, "run refused another run is going");
    SupportFacts support =
        new SupportFacts("RUN_ALREADY_GOING", "", Optional.empty(), Optional.empty());
    safely(
        () ->
            listener.runEnded(
                new RunOutcome(
                    RunOutcome.Kind.STOPPED,
                    Optional.empty(),
                    Optional.of(Kind.Unexpected),
                    List.of(Messages.get("run.unexpected")),
                    false,
                    Optional.of(support))));
  }

  private void runAlone(RunRequest request, RunListener listener) {
    Attempt attempt = new Attempt();
    attempt.rows = request.rows().size();
    attempt.startNanos = clock.nanoTime();
    log.accept(Level.INFO, startLog(request));
    try {
      TemplateInfo template = readTemplate(request.templateId(), attempt);
      List<Row> others = markRowsThatCannotBeMade(request.rows(), template, listener, attempt);
      checkSettings(others);
      boolean anyProblem = others.size() < request.rows().size();
      for (Row row : others) {
        Optional<Prepared> prepared =
            prepare(row, request.serviceDate(), template, listener, attempt);
        if (prepared.isPresent()) {
          attempt.prepared.add(prepared.get());
        } else {
          anyProblem = true;
        }
      }
      if (anyProblem) {
        // All or nothing: no PPT, and the rows that checked out fine are Skipped (Q11).
        for (Prepared prepared : attempt.prepared) {
          rowSkipped(listener, prepared.row(), "another row is a Problem", attempt);
        }
        end(listener, attempt, finished(attempt), "nothing made");
        return;
      }
      if (attempt.prepared.stream().allMatch(prepared -> prepared.plan().slides().isEmpty())) {
        endWithNothingToMake(listener, attempt);
        return;
      }
      writeAndFinish(request, listener, attempt);
    } catch (Stop stop) {
      stopped(listener, request, attempt, stop);
    } catch (RuntimeException e) {
      log.accept(Level.ERROR, "run unexpected\n" + SAFE_TEXT.format(e));
      if (attempt.finished) {
        // The copy is already marked finished: the PPT is complete, so the run is not a stop.
        // (Changed 2026-12-26, u4-service-builder code-generation, review-02 answers.)
        endFinished(request, listener, attempt);
        return;
      }
      Stop stop =
          attempt.copy != null
              ? afterCopy(Kind.Unexpected, attempt)
              : new Stop(Kind.Unexpected, List.of(Messages.get("run.unexpected")));
      stopped(listener, request, attempt, stop.because(e));
    }
  }

  private void stopped(RunListener listener, RunRequest request, Attempt attempt, Stop stop) {
    for (Row row : request.rows()) {
      rowSkipped(listener, row, "kind=" + stop.kind, attempt);
    }
    SupportFacts support =
        new SupportFacts(
            stop.code,
            stop.exceptionClass,
            Optional.ofNullable(attempt.atRow),
            Optional.ofNullable(attempt.atReference));
    end(
        listener,
        attempt,
        new RunOutcome(
            RunOutcome.Kind.STOPPED,
            Optional.empty(),
            Optional.of(stop.kind),
            stop.notices,
            stop.tryAgain,
            Optional.of(support)),
        "stopped " + stop.kind);
  }

  private TemplateInfo readTemplate(String templateId, Attempt attempt) throws Stop {
    try {
      reader.checkAccess(templateId);
      return reader.read(templateId);
    } catch (PortFailure failure) {
      log.accept(Level.WARN, "run template" + codeKind(failure));
      if (STOPS_A_GOOGLE_CALL.contains(failure.kind())) {
        throw stop(failure.kind(), attempt).because(failure);
      }
      if (failure.kind() == Kind.TimedOut) {
        // Not a template that is not shared: the generic message, with Try again (item 21).
        throw new Stop(Kind.TimedOut, List.of(Messages.get("run.couldNotMake")), true)
            .because(failure);
      }
      throw new Stop(failure.kind(), List.of(Messages.get("run.shareTemplate"))).because(failure);
    }
  }

  /**
   * Why a row can't be made, found before the settings check: a code for the log and the reason.
   */
  private record EarlyProblem(String code, String reason) {}

  /**
   * Makes a Problem of every row that can't be made, in list order, before the settings check (R22,
   * Q7 A; Changed 2026-12-25, u4-service-builder code-generation, Step 3), and returns the other
   * rows. So every such row shows at once, and a slide type that is gone no longer stops the whole
   * run.
   */
  private List<Row> markRowsThatCannotBeMade(
      List<Row> rows, TemplateInfo template, RunListener listener, Attempt attempt) {
    // A schedule's names count only under the template's roles (Changed 2026-12-25,
    // u4-service-builder code-generation, Step 20 review fixes).
    Set<String> roleKeys =
        template.scheduleRoles().stream()
            .map(ScheduleRole::placeholderKey)
            .collect(Collectors.toSet());
    List<Row> others = new ArrayList<>();
    for (Row row : rows) {
      Optional<EarlyProblem> early = earlyProblem(row, roleKeys);
      if (early.isPresent()) {
        problem(listener, row, "Row", early.get().code(), early.get().reason(), attempt);
      } else {
        others.add(row);
      }
    }
    return others;
  }

  /**
   * The first of R22's reasons that applies: the type is gone, the type has no name (logged with
   * the file, the type and the key), no hymn is chosen, the passage field is empty, or the row
   * still needs something typed for its editor ({@link MissingContent}; Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 9).
   */
  private Optional<EarlyProblem> earlyProblem(Row row, Set<String> roleKeys) {
    Optional<SlideType> type = config.slideType(row.slideType());
    if (type.isEmpty()) {
      return Optional.of(new EarlyProblem("TYPE_GONE", Messages.get("run.typeGone")));
    }
    if (type.get().name().isEmpty()) {
      log.accept(Level.WARN, missingLog(Configuration.SLIDE_TYPES, row.slideType(), "name"));
      return Optional.of(new EarlyProblem("NAME_MISSING", Messages.get("run.settingMissing")));
    }
    LayoutKind kind = LayoutKind.of(type.get().layoutKind()).orElse(null);
    if (kind == LayoutKind.HYMN && row.hymn().isEmpty()) {
      return Optional.of(new EarlyProblem("HYMN_NOT_CHOSEN", Messages.get("run.chooseHymn")));
    }
    boolean passage = kind == LayoutKind.PASSAGE || kind == LayoutKind.REFERENCE_PASSAGE;
    if (passage && pieces(row.passage()).isEmpty()) {
      return Optional.of(new EarlyProblem("PASSAGE_EMPTY", Messages.get("run.choosePassage")));
    }
    // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9.
    return type.get()
        .editorKind()
        .flatMap(editor -> MissingContent.of(editor, row, Optional.of(roleKeys)))
        .map(missing -> new EarlyProblem(missing.name(), missing.reason()));
  }

  /**
   * The settings check of BR8.4, once for the rows not already a Problem (S4, R22): app.yaml's
   * pptName, every setting their slide types need and every layout kind. One WARN line per item;
   * anything missing stops the run before any passage is fetched. (pptName added 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 26-27.)
   */
  private void checkSettings(List<Row> rows) throws Stop {
    // markRowsThatCannotBeMade has left only rows whose type is in the shared library.
    List<SlideType> types =
        rows.stream().map(row -> config.slideType(row.slideType()).orElseThrow()).toList();
    List<SettingsCheck.Missing> missing = SettingsCheck.missing(config, types);
    for (SettingsCheck.Missing item : missing) {
      log.accept(Level.WARN, missingLog(item.file(), item.slideTypeKey(), item.key()));
    }
    if (!missing.isEmpty()) {
      throw new Stop(Kind.Malformed, List.of(Messages.get("run.settingMissing")))
          .coded("SETTING_MISSING");
    }
  }

  /** The row's plan by its layout kind, or empty when the row is a Problem. */
  private Optional<Prepared> prepare(
      Row row, ServiceDate date, TemplateInfo template, RunListener listener, Attempt attempt)
      throws Stop {
    // Work on the row begins: the progress view shows it from here (Q14).
    log.accept(Level.INFO, "run row start " + rowRef(row));
    safely(() -> listener.rowStarted(row.id()));
    attempt.at(row.id(), null);
    Optional<Prepared> prepared = prepareRow(row, date, template, listener, attempt);
    // The row is no longer being checked; a stop out of it keeps it for the support facts.
    attempt.at(null, null);
    return prepared;
  }

  private Optional<Prepared> prepareRow(
      Row row, ServiceDate date, TemplateInfo template, RunListener listener, Attempt attempt)
      throws Stop {
    // The settings check has already found the type and its kind.
    SlideType type = config.slideType(row.slideType()).orElseThrow();
    LayoutKind kind = LayoutKind.of(type.layoutKind()).orElseThrow();
    // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11 and feedback
    // 12: the rule is the row's own, shared with Make slides' state.
    if (row.makesNoSlides(type)) {
      PlannedRow none = new PlannedRow(row.id(), List.of());
      log.accept(Level.INFO, layoutLog(row, type.key(), none));
      return Optional.of(new Prepared(row, none, Optional.empty()));
    }
    String tag = type.tags().getFirst();
    OptionalDouble scale = type.titleSmallScale();
    List<Passage> pieces = List.of();
    Optional<String> reference = Optional.empty();
    // A sermon row fetches only when its passage field is not blank (Changed 2026-12-25,
    // u4-service-builder code-generation, Step 20 feedback 3).
    boolean sermonPassage = kind == LayoutKind.SERMON && !pieces(row.passage()).isEmpty();
    if (kind == LayoutKind.PASSAGE || kind == LayoutKind.REFERENCE_PASSAGE || sermonPassage) {
      Optional<List<Passage>> fetched = fetch(row, listener, attempt);
      if (fetched.isEmpty()) {
        return Optional.empty();
      }
      pieces = fetched.get();
      reference =
          Optional.of(String.join("; ", pieces.stream().map(Passage::canonicalReference).toList()));
      attempt.at(row.id(), reference.get());
    }
    try {
      PlannedRow plan =
          switch (kind) {
            case PASSAGE, REFERENCE_PASSAGE ->
                passageLayout.layout(
                    row.id(), kind, tag, titleOf(row, tag, template), scale, pieces, template);
            case HYMN ->
                hymnLayout.layout(row.id(), tag, scale, row.hymn().orElseThrow(), template);
            // A row with items puts each on its own slide (Changed 2026-12-25,
            // u4-service-builder code-generation, Step 20 feedback 5).
            case TEXT_BLOCKS, QUOTE ->
                row.items().isEmpty()
                    ? textBlockLayout.layout(
                        row.id(),
                        kind,
                        tag,
                        row.title(),
                        scale,
                        row.text(),
                        sourceOf(row),
                        template)
                    : textBlockLayout.layoutItems(
                        row.id(), tag, row.title(), scale, row.items(), template);
            case HEADER, SCHEDULE, TITLE_ONLY, STATIC -> simple(row, kind, type, date, template);
            case SERMON -> sermon(row, type, pieces, date, template);
          };
      log.accept(Level.INFO, layoutLog(row, type.key(), plan));
      return Optional.of(new Prepared(row, plan, reference));
    } catch (LayoutException e) {
      log.accept(Level.WARN, layoutFailedLog(row, e));
      problem(listener, row, "Layout", e.reason().name(), e.getMessage(), attempt);
      return Optional.empty();
    }
  }

  /** The slides of a header, schedule, title-only, static or Sermon Header slide. */
  private PlannedRow simple(
      Row row, LayoutKind kind, SlideType type, ServiceDate date, TemplateInfo template)
      throws LayoutException {
    return simpleSlideLayout.layout(
        row.id(),
        kind,
        type.tags(),
        row.title(),
        type.titleSmallScale(),
        row.speaker(),
        row.roles(),
        date,
        template);
  }

  /**
   * The sermon row's slides: the Sermon Header on the type's tag, then, when the passage was
   * fetched, its reference-titled passage slides on the type's passageTag, all in the one row's
   * plan. Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3.
   */
  private PlannedRow sermon(
      Row row, SlideType type, List<Passage> pieces, ServiceDate date, TemplateInfo template)
      throws LayoutException {
    PlannedRow header = simple(row, LayoutKind.SERMON, type, date, template);
    if (pieces.isEmpty()) {
      return header;
    }
    // The settings check has already found the passageTag.
    PlannedRow passage =
        passageLayout.layout(
            row.id(),
            LayoutKind.REFERENCE_PASSAGE,
            type.passageTag().orElseThrow(),
            Optional.empty(),
            type.titleSmallScale(),
            pieces,
            template);
    List<PlannedSlide> slides = new ArrayList<>(header.slides());
    slides.addAll(passage.slides());
    return new PlannedRow(row.id(), slides);
  }

  /** The row's passage pieces, or empty when one cannot be fetched (the row is then a Problem). */
  private Optional<List<Passage>> fetch(Row row, RunListener listener, Attempt attempt)
      throws Stop {
    List<Passage> pieces = new ArrayList<>();
    for (String piece : pieces(row.passage())) {
      try {
        pieces.add(bible.passage(piece));
        log.accept(Level.INFO, passageLog(row.id(), piece) + " ok");
      } catch (PortFailure failure) {
        log.accept(Level.INFO, passageLog(row.id(), piece) + codeKind(failure));
        if (STOPS_THE_RUN.contains(failure.kind())) {
          throw stop(failure.kind(), attempt).because(failure);
        }
        String reason = passageReason(failure.kind(), piece);
        attempt.tryAgain |= reason.equals(Messages.get("run.newSetupFile"));
        problem(listener, row, failure.kind().name(), failure.code(), reason, attempt);
        return Optional.empty();
      }
    }
    return Optional.of(pieces);
  }

  /** The row's title, written only when the template slide has a {Title} (not the Opening). */
  private static Optional<String> titleOf(Row row, String tag, TemplateInfo template) {
    boolean titled =
        template.slideWithTag(tag).flatMap(slide -> slide.placeholder(TITLE)).isPresent();
    return titled ? Optional.of(row.title()) : Optional.empty();
  }

  private static Optional<String> sourceOf(Row row) {
    return row.source().isBlank() ? Optional.empty() : Optional.of(row.source());
  }

  /** Sends the row's Problem once, with its log line: kind, code and the plain reason. */
  private void problem(
      RunListener listener, Row row, String kind, String code, String reason, Attempt attempt) {
    rowEnd(
        attempt,
        row.id(),
        Level.WARN,
        problemLog(row, kind, code, reason),
        () -> listener.rowProblem(row.id(), reason));
  }

  /**
   * Every row checked out and none has anything to make (R37): the run ends here, FINISHED with no
   * link and no notices. No template is copied, nothing is written or moved to the Trash, last
   * week's PPT included, and every row is Done. The run end line says "nothing to make". Added
   * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12.
   */
  private void endWithNothingToMake(RunListener listener, Attempt attempt) {
    endFinishedRows(listener, attempt);
    end(listener, attempt, finished(attempt), "nothing to make");
  }

  private void writeAndFinish(RunRequest request, RunListener listener, Attempt attempt)
      throws Stop {
    SlidesFile copy;
    try {
      // The settings check has already found the pptName (Changed 2026-12-26, u4-service-builder
      // code-generation, Step 20 feedback 26-27).
      String name =
          AppConfig.pptName(
              config.app().pptName().orElseThrow(), request.serviceDate().serviceDate());
      copy = copier.copyTemplate(request.templateId(), name);
      attempt.copy = copy;
    } catch (PortFailure failure) {
      log.accept(Level.WARN, "run copy" + codeKind(failure));
      boolean share = failure.kind() == Kind.AccessDenied || failure.kind() == Kind.NotFound;
      throw new Stop(
              failure.kind(),
              List.of(share ? Messages.get("run.shareTemplate") : stopNotice(failure.kind())))
          .because(failure);
    }
    try {
      attempt.link = writer.link(copy);
      clearNotes(copy);
      List<SlideRef> written = new ArrayList<>();
      for (Prepared prepared : attempt.prepared) {
        // A row with no slides has nothing to write (Changed 2026-12-25, u4-service-builder
        // code-generation, Step 20 feedback 10-11).
        if (prepared.plan().slides().isEmpty()) {
          continue;
        }
        attempt.at(prepared.row().id(), prepared.reference().orElse(null));
        written.addAll(write(prepared, copy));
        attempt.at(null, null);
      }
      writer.finish(copy, written);
      writer.markFinished(copy);
      attempt.finished = true;
      attempt.slidesMade = written.size();
    } catch (PortFailure failure) {
      throw afterCopy(failure.kind(), attempt).because(failure);
    }
    endFinished(request, listener, attempt);
  }

  /**
   * The ending of a run whose copy is marked finished: every row not yet ended is Done, the
   * clean-up runs unless it has already started, and the run ends FINISHED with its link and the
   * clean-up's notices. The run's own catch comes here too after an unexpected error. (Changed
   * 2026-12-26, u4-service-builder code-generation, review-02 answers.)
   */
  private void endFinished(RunRequest request, RunListener listener, Attempt attempt) {
    endFinishedRows(listener, attempt);
    if (!attempt.cleanUpStarted) {
      attempt.cleanUpStarted = true;
      cleanUp(attempt.copy, request.deleteLastWeeks(), attempt.cleanUpNotices);
    }
    List<String> notices = List.copyOf(attempt.cleanUpNotices);
    end(listener, attempt, finished(Optional.of(attempt.link), notices), "finished");
  }

  /**
   * The clean-up of W7, only after a run that finished with a PPT: after {@code markFinished} and
   * before {@code runEnded}, so its lines are in the outcome's notices (R24, D7; Changed
   * 2026-12-25, u4-service-builder code-generation, Step 7). Last week's slides go to the Trash
   * when the option is on, then every leftover marked in progress. A failure is a line, never a
   * change to the outcome, and nothing is retried. No file name is logged. Each line is added to
   * {@code notices} as it happens, so an error that escapes leaves the ones already made (Changed
   * 2026-12-26, u4-service-builder code-generation, review-02 answers).
   */
  private void cleanUp(SlidesFile justMade, boolean deleteLastWeeks, List<String> notices) {
    if (deleteLastWeeks) {
      try {
        Optional<DriveFile> lastWeek = cleaner.mostRecentEarlier(justMade);
        if (lastWeek.isPresent()) {
          cleaner.moveToTrash(lastWeek.get().fileId());
          log.accept(Level.INFO, "run clean last-week trashed");
          notices.add(Messages.get("run.lastWeekTrashed", lastWeek.get().name()));
        } else {
          log.accept(Level.INFO, "run clean last-week none");
        }
      } catch (PortFailure failure) {
        log.accept(Level.WARN, "run clean last-week failed" + codeKind(failure));
        notices.add(Messages.get("run.lastWeekFailed"));
      } catch (RuntimeException e) {
        log.accept(Level.ERROR, "run clean last-week failed\n" + SAFE_TEXT.format(e));
        notices.add(Messages.get("run.lastWeekFailed"));
      }
    }
    boolean leftoverFailed = false;
    try {
      List<DriveFile> leftovers = cleaner.leftoversInProgress(justMade);
      int moved = 0;
      for (DriveFile leftover : leftovers) {
        try {
          cleaner.moveToTrash(leftover.fileId());
          moved++;
        } catch (PortFailure failure) {
          log.accept(Level.WARN, "run clean leftover failed" + codeKind(failure));
          leftoverFailed = true;
        }
      }
      log.accept(Level.INFO, "run clean leftovers=" + leftovers.size() + " trashed=" + moved);
    } catch (PortFailure failure) {
      log.accept(Level.WARN, "run clean leftovers failed" + codeKind(failure));
      leftoverFailed = true;
    } catch (RuntimeException e) {
      log.accept(Level.ERROR, "run clean leftovers failed\n" + SAFE_TEXT.format(e));
      leftoverFailed = true;
    }
    if (leftoverFailed) {
      notices.add(Messages.get("run.leftoverFailed"));
    }
  }

  /**
   * Every row of the finished PPT is Done. Chinese Monthly Scripture too: its reminder is in its
   * slide's speaker notes (FR11.2; Changed 2026-12-26, u4-service-builder code-generation, Step 20
   * feedback 26-27). Every row of a run with nothing to make is Done too (Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 12).
   */
  private void endFinishedRows(RunListener listener, Attempt attempt) {
    for (Prepared prepared : attempt.prepared) {
      RowId id = prepared.row().id();
      rowEnd(
          attempt,
          id,
          Level.INFO,
          "run row done " + rowRef(prepared.row()),
          () -> listener.rowDone(id));
    }
  }

  /**
   * Clears the copy's speaker notes before the row writes (W6 step 5a), retried once like a row
   * write.
   */
  private void clearNotes(SlidesFile copy) throws PortFailure {
    try {
      retry.run(
          () -> {
            copier.clearNotes(copy);
            return null;
          });
    } catch (PortFailure failure) {
      log.accept(Level.WARN, "run notes" + codeKind(failure));
      throw failure;
    }
  }

  private List<SlideRef> write(Prepared prepared, SlidesFile copy) throws PortFailure {
    String ref = rowRef(prepared.row());
    try {
      List<SlideRef> written = retry.run(() -> writer.writeRow(copy, prepared.plan()));
      log.accept(Level.INFO, "run write " + ref + " slides=" + written.size());
      return written;
    } catch (PortFailure failure) {
      log.accept(Level.WARN, "run write " + ref + codeKind(failure));
      throw failure;
    }
  }

  private Stop stop(Kind kind, Attempt attempt) {
    return new Stop(kind, List.of(stopNotice(kind)));
  }

  /**
   * The stop for any failure after the copy (all or nothing, changed 2026-12-06). A lost connection
   * keeps its message and leaves the copy marked in progress; an expired sign-in and a full Drive
   * keep their messages; every other failure gives the generic message with Try again. Except for a
   * lost connection the copy is moved to the Trash: when that worked, "The unfinished PPT was moved
   * to the Trash." follows the stop's message (R19; Changed 2026-12-25, u4-service-builder
   * code-generation, Step 4). A failed Trash adds nothing: the copy stays marked in progress.
   */
  private Stop afterCopy(Kind kind, Attempt attempt) {
    if (kind == Kind.ConnectionLost) {
      return stop(kind, attempt);
    }
    boolean trashed = false;
    try {
      copier.trashCopy(attempt.copy);
      trashed = true;
      log.accept(Level.INFO, "run copy trashed");
    } catch (PortFailure failure) {
      log.accept(Level.WARN, "run copy trash failed" + codeKind(failure));
    } catch (RuntimeException e) {
      log.accept(Level.ERROR, "run copy trash failed\n" + SAFE_TEXT.format(e));
    }
    boolean ownMessage = kind == Kind.SignInExpired || kind == Kind.DriveFull;
    String message = ownMessage ? stopNotice(kind) : Messages.get("run.couldNotMake");
    List<String> notices =
        trashed ? List.of(message, Messages.get("run.copyTrashed")) : List.of(message);
    return new Stop(kind, notices, !ownMessage);
  }

  private void rowSkipped(RunListener listener, Row row, String why, Attempt attempt) {
    rowEnd(
        attempt,
        row.id(),
        Level.INFO,
        "run row skipped " + rowRef(row) + " " + why,
        () -> listener.rowSkipped(row.id()));
  }

  /**
   * Sends the row's final event once, done, problem or skipped, and logs its line just before. An
   * error inside the listener is logged, never thrown, so it cannot turn a finished run into a
   * stopped one.
   */
  private void rowEnd(Attempt attempt, RowId row, Level level, String line, Runnable event) {
    if (!attempt.rowsEnded.add(row)) {
      return;
    }
    log.accept(level, line);
    safely(event);
  }

  private void safely(Runnable event) {
    try {
      event.run();
    } catch (RuntimeException e) {
      log.accept(Level.ERROR, "run listener failed\n" + SAFE_TEXT.format(e));
    }
  }

  private static String stopNotice(Kind kind) {
    return switch (kind) {
      case ConnectionLost -> Messages.get("run.connectionLost");
      case SignInExpired -> Messages.get("run.signInAgain");
      case DriveFull -> Messages.get("run.driveFull");
      case KeyRejected -> Messages.get("run.newSetupFile");
      default -> Messages.get("run.copyFailed");
    };
  }

  private static String passageReason(Kind kind, String piece) {
    return switch (kind) {
      case NotFound -> Messages.get("run.notFound", piece);
      case TooLarge -> Messages.get("run.tooLarge");
      case RateLimited -> Messages.get("run.rateLimited");
      case KeyRejected -> Messages.get("run.newSetupFile");
      case TimedOut, ServerBusy -> Messages.get("run.passageFailed");
      default -> Messages.get("run.plainProblem");
    };
  }

  // The log lines (functional-spec R3, FR15.4 as changed 2026-12-05; U3 NFR9.2). A row line holds
  // the row id and, for a passage row, the field as typed, both through LogRef; a fetch line holds
  // the piece. No line holds a title, verse, lyric, announcement or quote text, and none holds a
  // secret: LogRef runs the redactor.

  /** {@code run start rows=<n> template=<id>}. */
  static String startLog(RunRequest request) {
    return "run start rows="
        + request.rows().size()
        + " template="
        + LogRef.clean(request.templateId());
  }

  /** {@code row="<id>"}, and {@code ref="<field as typed>"} for a passage row. */
  static String rowRef(Row row) {
    String id = rowId(row.id());
    return row.passage().isBlank() ? id : id + " " + LogRef.of(row.passage());
  }

  /** {@code run passage row="<id>" ref="<piece>"}; the caller adds {@code ok} or the failure. */
  static String passageLog(RowId row, String piece) {
    return "run passage " + rowId(row) + " " + LogRef.of(piece);
  }

  /**
   * {@code row="<id>"}: the row id cleaned and quoted like a typed reference (changed 2026-12-05),
   * so a line break in it cannot start a new log line.
   */
  private static String rowId(RowId row) {
    return "row=" + LogRef.quoted(row.value());
  }

  /**
   * The INFO line of a laid-out row: {@code run layout row="<id>" [ref="..."] type=<key>
   * slides=<n>}, then the title rule events: {@code title=small} for a 2-line title and {@code
   * title=cut} for a title cut with "…".
   */
  static String layoutLog(Row row, String type, PlannedRow plan) {
    StringBuilder line =
        new StringBuilder("run layout ")
            .append(rowRef(row))
            .append(" type=")
            .append(LogRef.clean(type))
            .append(" slides=")
            .append(plan.slides().size());
    if (plan.slides().stream().anyMatch(slide -> slide.titleSize().isPresent())) {
      line.append(" title=small");
    }
    if (plan.slides().stream().anyMatch(MakeSlidesRun::titleCut)) {
      line.append(" title=cut");
    }
    return line.toString();
  }

  private static boolean titleCut(PlannedSlide slide) {
    return slide.replacements().getOrDefault(TITLE, "").contains("\u2026");
  }

  /** The WARN line for a missing setting, a slide type with no name or an unknown layout kind. */
  static String missingLog(String file, String type, String key) {
    return "run setting missing file="
        + LogRef.clean(file)
        + " type="
        + LogRef.quoted(type)
        + " key="
        + LogRef.quoted(key);
  }

  /**
   * The WARN line for a row Problem: {@code run problem row="<id>" [ref="..."] kind=<kind>
   * code=<code> reason="<the plain reason>"}. A layout Problem has {@code kind=Layout} and the
   * layout reason code.
   */
  static String problemLog(Row row, String kind, String code, String reason) {
    return "run problem "
        + rowRef(row)
        + " kind="
        + kind
        + " code="
        + code
        + " reason="
        + LogRef.quoted(reason);
  }

  /**
   * The WARN line for a layout failure: {@code run layout esv-omits row="<id>" ref="..."} when
   * every verse of a piece is one the ESV leaves out (BR2.8), {@code run layout crosses-books
   * row="<id>" ref="..."} when a piece runs from one book into the next (BR2.9), otherwise {@code
   * run layout cannot-measure row="<id>" ... reason=<CODE>} and the template detail, if any. The
   * plain row message is on the Problem line.
   */
  static String layoutFailedLog(Row row, LayoutException e) {
    if (e.reason() == LayoutException.Reason.ESV_OMITS) {
      return "run layout esv-omits " + rowRef(row);
    }
    if (e.reason() == LayoutException.Reason.CROSSES_BOOKS) {
      return "run layout crosses-books " + rowRef(row);
    }
    String line = "run layout cannot-measure " + rowRef(row) + " reason=" + e.reason().name();
    return e.detail().isEmpty() ? line : line + " " + e.detail();
  }

  private static String codeKind(PortFailure failure) {
    return " code=" + failure.code() + " kind=" + failure.kind();
  }

  /** The pieces of the field, split on a semicolon only (frontend-components form validation). */
  static List<String> pieces(String field) {
    List<String> pieces = new ArrayList<>();
    for (String piece : field.split(";")) {
      if (!piece.isBlank()) {
        pieces.add(piece.strip());
      }
    }
    return pieces;
  }

  private static RunOutcome finished(Optional<URI> link, List<String> notices) {
    return new RunOutcome(RunOutcome.Kind.FINISHED, link, Optional.empty(), notices);
  }

  private static RunOutcome finished(Attempt attempt) {
    return new RunOutcome(
        RunOutcome.Kind.FINISHED, Optional.empty(), Optional.empty(), List.of(), attempt.tryAgain);
  }

  /**
   * Sends runEnded once; an error inside the listener is logged, never thrown. It is sent even when
   * the run end line throws (Changed 2026-12-26, u4-service-builder code-generation, review-02
   * answers).
   */
  private void end(RunListener listener, Attempt attempt, RunOutcome outcome, String how) {
    if (attempt.ended) {
      return;
    }
    attempt.ended = true;
    // D6: the rows, the slides made and the run's time in whole seconds; nothing is shown.
    long seconds = (clock.nanoTime() - attempt.startNanos) / 1_000_000_000L;
    try {
      log.accept(
          Level.INFO,
          "run end outcome="
              + outcome.kind()
              + " how="
              + how
              + " rows="
              + attempt.rows
              + " slides="
              + attempt.slidesMade
              + " seconds="
              + seconds);
    } finally {
      safely(() -> listener.runEnded(outcome));
    }
  }
}
