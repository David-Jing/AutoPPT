package autoppt.core.startup;

import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.model.ReleaseInfo;
import autoppt.core.ports.PortFailure;
import java.util.List;
import java.util.Objects;

/** The screen start-up opens next (functional-spec SM1). */
public sealed interface StartupResult {

  /** NC: not connected; re-check every 5 seconds. */
  record NoConnection() implements StartupResult {}

  /** W: the wizard, at its first step whose data is missing (1 to 4). */
  record Wizard(int firstStep) implements StartupResult {
    public Wizard {
      if (firstStep < 1 || firstStep > 4) {
        throw new IllegalArgumentException("wizard step " + firstStep);
      }
    }
  }

  /** UR: the app cannot read the shared library configuration. */
  record UpdateRequired() implements StartupResult {}

  /** LNA: the full download failed and no complete cache exists. */
  record LibraryNotAvailable(PortFailure.Kind kind) implements StartupResult {
    public LibraryNotAvailable {
      Objects.requireNonNull(kind, "kind");
    }
  }

  /**
   * A newer release is published: the new-version screen, with Download and Continue (FR16.4).
   * Added 2026-12-31, u7-packaging code-generation, Step 5.
   */
  record NewVersion(ReleaseInfo release) implements StartupResult {
    public NewVersion {
      Objects.requireNonNull(release, "release");
    }
  }

  /** S2 done: open the main window with the configuration and any notes. */
  record Ready(ConfigurationSnapshot configuration, List<StartupNote> notes)
      implements StartupResult {
    public Ready {
      Objects.requireNonNull(configuration, "configuration");
      notes = List.copyOf(notes);
    }
  }
}
