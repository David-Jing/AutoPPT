package autoppt.core.startup;

/** A note shown in the window after a refresh fell back to the cache (functional-spec SM1). */
public enum StartupNote {
  /** "Couldn't check for hymn updates". */
  COULD_NOT_CHECK_UPDATES,
  /** "Ask the developer for a new setup file." */
  NEW_SETUP_FILE_NEEDED,
  /** "A newer version of AutoPPT is needed for some of the shared library." */
  NEWER_VERSION_NEEDED
}
