package autoppt.app.run;

import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.run.MakeSlidesRun;

/**
 * Builds the Make slides run for the configuration in use, whose layout.yaml and fonts.yaml the
 * layouts use. Called inside the run's background task.
 */
@FunctionalInterface
public interface RunFactory {
  MakeSlidesRun create(ConfigurationSnapshot configuration);
}
