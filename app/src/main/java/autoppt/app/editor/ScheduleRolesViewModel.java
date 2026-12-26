package autoppt.app.editor;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.UiText;
import autoppt.app.work.BackgroundWork;
import autoppt.app.work.BackgroundWork.TaskListener;
import autoppt.app.work.TaskKind;
import autoppt.core.model.ScheduleRole;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.TemplateReaderPort;
import jakarta.inject.Inject;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The schedule editor's roles (frontend-components ScheduleEditor M3j, FR10.2, performance-design
 * D1), with no Swing in it. Added 2026-12-25, u4-service-builder code-generation, Step 15.
 *
 * <p>The roles come from {@link TemplateReaderPort#read} off the Swing thread on {@code
 * SCHEDULE_ROLES} and are kept for the rest of the session. They are read ahead as the main window
 * opens ({@link #preload}), and again when a schedule row is shown and they are not kept. While a
 * shown row waits, the editor says so; a failure offers Try again, and a lost connection also shows
 * the cover. A preload that fails with no row waiting shows nothing. Every method runs on the Swing
 * thread. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: the name
 * suggestions (R27) are removed. Changed 2026-12-26, u4-service-builder code-generation, Step 20
 * feedback 22: the preload.
 */
public final class ScheduleRolesViewModel {

  /**
   * What the schedule editor shows.
   *
   * @param roles the template's roles in template order; empty until they are read
   * @param line "Getting the roles…" while they are read, the failure line after a failure; empty
   *     otherwise
   * @param tryAgain the roles could not be read
   */
  public record State(List<ScheduleRole> roles, String line, boolean tryAgain) {
    public State {
      roles = List.copyOf(roles);
    }
  }

  /** The editor, told on the Swing thread. */
  public interface Listener {
    void changed(State state);
  }

  private static final Logger LOG = LoggerFactory.getLogger(ScheduleRolesViewModel.class);

  private final BackgroundWork work;
  private final TemplateReaderPort reader;
  private final ConnectionMonitor monitor;
  private final UiText text;

  private Listener listener;
  private String templateId = "";
  private List<ScheduleRole> roles;
  private String line = "";
  private boolean failed;

  /**
   * A read is running: its end has not reached the Swing thread yet. Added 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 22.
   */
  private boolean reading;

  /**
   * The running read is a preload that no schedule row waits on. Added 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 22.
   */
  private boolean quiet;

  @Inject
  public ScheduleRolesViewModel(
      BackgroundWork work, TemplateReaderPort reader, ConnectionMonitor monitor, UiText text) {
    this.work = work;
    this.reader = reader;
    this.monitor = monitor;
    this.text = text;
  }

  /**
   * Reads the roles ahead of the first schedule row. The editor is told nothing while it runs, and
   * a failure that no row waits on is only logged, so the next {@link #show} reads again. Does
   * nothing with no template, once the roles are kept, or while they are being read. Added
   * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 22.
   *
   * @param templateId the presentation id of the template in use; empty when there is none
   */
  public void preload(String templateId) {
    Objects.requireNonNull(templateId, "templateId");
    if (templateId.isEmpty() || roles != null || reading) {
      return;
    }
    this.templateId = templateId;
    quiet = true;
    start();
  }

  /**
   * A schedule row is shown: the roles are read unless they are kept or being read. Changed
   * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 22.
   *
   * @param templateId the presentation id of the template in use
   */
  public void show(Listener viewListener, String templateId) {
    listener = Objects.requireNonNull(viewListener, "listener");
    this.templateId = Objects.requireNonNull(templateId, "templateId");
    read();
  }

  /** Try again after a failure. */
  public void tryAgain() {
    if (failed) {
      read();
    }
  }

  public State state() {
    return new State(roles == null ? List.of() : roles, line, failed);
  }

  /**
   * Tells the editor where it stands, and reads the roles unless they are kept or being read.
   * Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 22.
   */
  private void read() {
    if (roles != null) {
      changed();
      return;
    }
    failed = false;
    line = text.get("schedule.loading");
    // A row waits now, so a running preload's failure is shown like any other.
    quiet = false;
    changed();
    if (!reading) {
      start();
    }
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 22. */
  private void start() {
    reading = true;
    String template = templateId;
    work.run(
        TaskKind.SCHEDULE_ROLES,
        context -> reader.read(template).scheduleRoles(),
        new TaskListener<List<ScheduleRole>>() {
          @Override
          public void succeeded(List<ScheduleRole> read) {
            reading = false;
            roles = read;
            line = "";
            failed = false;
            changed();
          }

          @Override
          public void failed(PortFailure failure) {
            reading = false;
            if (quiet) {
              LOG.info("schedule roles preload failed code={}", failure.code());
              return;
            }
            if (failure.kind() == PortFailure.Kind.ConnectionLost) {
              monitor.reportLost();
            }
            if (roles == null) {
              line = text.get("schedule.failed");
              failed = true;
            }
            changed();
          }
        });
  }

  private void changed() {
    if (listener != null) {
      listener.changed(state());
    }
  }
}
