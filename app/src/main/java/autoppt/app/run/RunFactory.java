package autoppt.app.run;

import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.run.MakeSlidesRun;

/**
 * Builds the Make slides run for the configuration in use, whose layout.yaml and fonts.yaml the
 * layouts use. Called inside the run's background task. Moved 2026-12-25 from {@code
 * autoppt.app.slice}, u4-service-builder code-generation, Step 14; unchanged.
 */
@FunctionalInterface
public interface RunFactory {
  MakeSlidesRun create(ConfigurationSnapshot configuration);
}
