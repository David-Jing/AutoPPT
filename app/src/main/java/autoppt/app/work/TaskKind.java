package autoppt.app.work;

/**
 * The kinds of background task (performance-design D1). At most one task of each kind runs at once;
 * a second request of the same kind is refused.
 */
public enum TaskKind {
  /** Start-up: the connection check, the update check, the refresh or download, the reading. */
  STARTUP,
  /** The 5-second wait before the no-connection screen checks again by itself. */
  NO_CONNECTION_RECHECK,
  /** Wizard step 1: the checks of a setup file and saving its keys. */
  SETUP_CHECK,
  /** A small local write: the name, or deleting the setup file. */
  SAVE,
  /** A small local read: the saved data, the name, or the configuration from the cache. */
  LOAD,
  /** The wait for the browser sign-in (at most 5 minutes). */
  SIGN_IN,
  /** Ending a waiting sign-in. */
  CANCEL_SIGN_IN,
  /** Sign-out, which waits for any token refresh in flight (up to 30 s). */
  SIGN_OUT,
  /** The full library download (wizard step 4). */
  DOWNLOAD,
  /** A Make slides run. */
  RUN,
  /** One connection check at once (the cover's Try again). */
  PROBE,
  /** The long-lived connection monitor loop. */
  CONNECTION_MONITOR,
  // The main window (U4 performance-design D1; added 2026-12-25, u4-service-builder Step 13).
  /** Writing service.json; one at a time, a change during a save queues one more (D3). */
  SERVICE_SAVE,
  /** Writing settings.json from the main window and Settings (D3). */
  SETTINGS_SAVE,
  /** Reading service.json, the name and the hymns when the main window opens. */
  SERVICE_LOAD,
  /** One passage check of one field; the rest wait (D4). */
  PASSAGE_CHECK,
  /** Check for updates, with the full download when it is needed (W8). */
  CHECK_FOR_UPDATES,
  /** Reading the schedule roles from the template, once per session. */
  SCHEDULE_ROLES,
  // The hymn actions (U5 performance-design D1; added 2026-12-30, u5-hymns-and-sharing Step 14).
  /** One Save for everyone, Add or Delete for everyone; one at a time (D3). */
  HYMN_SHARE,
  /** Reload all hymns: the full download and swap (D5). */
  HYMN_RELOAD
}
