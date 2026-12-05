package autoppt.app;

import autoppt.core.model.Version;

/** The app's own version, shown on the start-up screen and sent to the update check. */
public final class AppInfo {

  /** Matches the build's {@code version}; the release tag is {@code v} and this (team.md). */
  public static final Version VERSION = new Version(0, 1, 0);

  private AppInfo() {}
}
