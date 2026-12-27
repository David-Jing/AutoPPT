package autoppt.core.testing;

import autoppt.core.config.Configuration;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.model.LibraryFile;

/** A small valid configuration (contract C7) for tests that need one in the library cache. */
public final class ConfigFiles {

  // Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: pptName.
  public static final String APP =
      "schemaVersion: 1\ntemplates:\n  - id: \"t1\"\n    language: en\n    presentationId: \"t1\"\n"
          + "pptName: \"Sunday Worship {date}\"\n";
  public static final String TYPES =
      "schemaVersion: 1\ntypes:\n  - key: bible-passage\n    name: \"Bible Passage\"\n"
          + "    tag: \"autoppt:title-text 2\"\n"
          + "    layoutKind: passage\n    editor: passage\n    titleMaxLength: 40\n"
          + "    titleSmallScale: 0.8\n";
  public static final String NORMAL = "schemaVersion: 1\nrows:\n  - type: bible-passage\n";

  /**
   * The values a passage row needs; no value has a fallback (changed in U3 plan Step 3). (Changed
   * 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33: the verse number
   * gaps.)
   */
  public static final String LAYOUT =
      "schemaVersion: 1\nverseGap: 0\nsafetyMargin: 0\nsideInset: 0\nreferenceRightIndent: 18\n"
          + "verseTextStart: 0\nverseNumberScale: 0.65\nsourceIndent: 0\nemptyRoleText: \"N/A\"\n"
          + "verseNumberGap: 2\nwideVerseNumberGap: 1\n";

  /** Century Gothic with its metrics, which no longer fall back to the measurement font's own. */
  public static final String FONTS =
      "schemaVersion: 1\nfonts:\n  \"Century Gothic\": \"TeX Gyre Adventor\"\n"
          + "metrics:\n  \"Century Gothic\":\n    lineHeight: 1.23\n    widthScale: 1.0\n";

  private ConfigFiles() {}

  /** The library with the five configuration files in its cache. */
  public static FakeLibrarySync libraryWithConfig(FakeLibrarySync library) {
    return library
        .withFile(new LibraryFile(Configuration.APP, "a", 1, APP))
        .withFile(new LibraryFile(Configuration.SLIDE_TYPES, "b", 1, TYPES))
        .withFile(new LibraryFile(Configuration.NORMAL_PRESET, "c", 1, NORMAL))
        .withFile(new LibraryFile(Configuration.LAYOUT, "d", 1, LAYOUT))
        .withFile(new LibraryFile(Configuration.FONTS, "e", 1, FONTS));
  }
}
