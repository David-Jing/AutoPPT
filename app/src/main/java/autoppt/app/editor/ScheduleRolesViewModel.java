package autoppt.app.editor;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.UiText;
import autoppt.app.work.BackgroundWork;
import autoppt.app.work.BackgroundWork.TaskListener;
import autoppt.app.work.TaskKind;
import autoppt.core.model.ScheduleRole;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.TemplateReaderPort;
import autoppt.core.settings.UserSettings;
import jakarta.inject.Inject;
import java.util.List;
import java.util.Objects;

/**
 * The schedule editor's roles and name suggestions (frontend-components ScheduleEditor M3j,
 * functional-spec R27, FR10.2, performance-design D1), with no Swing in it. Added 2026-12-25,
 * u4-service-builder code-generation, Step 15.
 *
 * <p>The roles come from {@link TemplateReaderPort#read} the first time a schedule row is shown,
 * off the Swing thread on {@code SCHEDULE_ROLES}, and are kept for the rest of the session. While
 * they are read the editor says so; a failure offers Try again, and a lost connection also shows
 * the cover. The suggestions are read again each time a schedule row is shown, so names from a run
 * just finished are offered. Every method runs on the Swing thread.
 */
public final class ScheduleRolesViewModel {

  /**
   * What the schedule editor shows.
   *
   * @param roles the template's roles in template order; empty until they are read
   * @param line "Getting the roles…" while they are read, the failure line after a failure; empty
   *     otherwise
   * @param tryAgain the roles could not be read
   * @param suggestions the names used before, newest first (R27)
   */
  public record State(
      List<ScheduleRole> roles, String line, boolean tryAgain, List<String> suggestions) {
    public State {
      roles = List.copyOf(roles);
      suggestions = List.copyOf(suggestions);
    }
  }

  /** The editor, told on the Swing thread. */
  public interface Listener {
    void changed(State state);
  }

  /** What the reading task found, off the Swing thread. */
  private record Read(List<ScheduleRole> roles, List<String> suggestions) {}

  private final BackgroundWork work;
  private final TemplateReaderPort reader;
  private final UserSettings settings;
  private final ConnectionMonitor monitor;
  private final UiText text;

  private Listener listener;
  private String templateId = "";
  private List<ScheduleRole> roles;
  private List<String> suggestions = List.of();
  private String line = "";
  private boolean failed;

  @Inject
  public ScheduleRolesViewModel(
      BackgroundWork work,
      TemplateReaderPort reader,
      UserSettings settings,
      ConnectionMonitor monitor,
      UiText text) {
    this.work = work;
    this.reader = reader;
    this.settings = settings;
    this.monitor = monitor;
    this.text = text;
  }

  /**
   * A schedule row is shown: the roles are read the first time, and the suggestions every time.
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
    return new State(roles == null ? List.of() : roles, line, failed, suggestions);
  }

  private void read() {
    if (roles == null) {
      failed = false;
      line = text.get("schedule.loading");
    }
    changed();
    String template = templateId;
    List<ScheduleRole> known = roles;
    work.run(
        TaskKind.SCHEDULE_ROLES,
        context ->
            new Read(
                known != null ? known : reader.read(template).scheduleRoles(),
                settings.nameSuggestions()),
        new TaskListener<Read>() {
          @Override
          public void succeeded(Read read) {
            roles = read.roles();
            suggestions = read.suggestions();
            line = "";
            failed = false;
            changed();
          }

          @Override
          public void failed(PortFailure failure) {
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
