package autoppt.app.slice;

import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.run.MakeSlidesRun;

/**
 * Builds the thin Make slides run for the configuration read at start-up, whose layout.yaml and
 * fonts.yaml the passage layout uses. Called inside the run's background task.
 */
@FunctionalInterface
public interface RunFactory {
  MakeSlidesRun create(ConfigurationSnapshot configuration);
}
