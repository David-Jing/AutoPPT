# NFR Requirements Questions: u3-layout

Unit U3 (kind `library`) is pure layout logic in the `core` module: the paginator, the passage, hymn, text-block and simple-slide layouts, the dates, and the settings check that `MakeSlidesRun` calls before the template copy (unit-of-work.md U3; functional-design rules BR1.1 to BR8.4). It has no screen and calls no network service. Q1 lists what your documents already settle; Q2 to Q6 ask what they do not.

## Q1. What your documents already answer

1. **Testing (NFR13, team.md).** All of U3 is pure logic in `core`, so every U3 layout rule is written test-first, and the `core` module's 80% line-coverage floor, enforced in the build, covers U3's code. The U2 model change U3 needs (each `Verse` carries its chapter, `Passage` carries ESV's parsed ranges; functional design Q28) is in `core` too; the reading of the ESV verse ids is in the ESV adapter, which has no coverage floor and is tested against a fake. Source: requirements.md NFR13; team.md Testing Posture; unit-of-work.md U3 implementation notes.
2. **Code style (NFR14).** Java 21, Spotless with google-java-format enforced in the build, Guice 7 constructor injection only, `core` uses only `jakarta.inject` annotations, no Checkstyle. Source: requirements.md NFR14; U2 tech-stack-decisions.md.
3. **No network (NFR10).** U3 makes no network call; it reads the configuration snapshot, the template info and the row content it is given, and returns a plan (functional design BR8.3). Source: requirements.md NFR10; unit-of-work.md U3 Boundaries.
4. **No secrets (NFR9).** U3 never handles a key or token. Passage text is never logged and the typed reference may be (FR15.4). The settings check logs the file, the slide type and the missing key, never a value (BR8.4). Source: requirements.md NFR9, FR15.4; functional design BR8.4.
5. **Fonts (NFR15).** U3 measures only with the bundled TeX Gyre Adventor through `TextMeasurer`, with the font chosen from `fonts.yaml`; it bundles no new font. Source: requirements.md NFR15; U2 tech-stack-decisions.md.
6. **Free libraries only (NFR16).** U3 adds no service. Its libraries are commonmark-java (already pinned in the version catalog, 0.33.0) and the JDK: `java.text.BreakIterator` for English sentence boundaries (functional design Q13 B) and upper case with `Locale.ROOT` for titles (BR6.1). Source: requirements.md NFR16; gradle/libs.versions.toml; U2 tech-stack-decisions.md.
7. **Wording (NFR18).** Nothing U3 writes into a slide or a message says "deck"; its one new user message is "A setting is missing from the shared library. Ask the developer." (Q39), and "The ESV leaves out '…'. Choose another verse." (Q36). Source: requirements.md NFR18; project.md.
8. **Speed is not a pass or fail target (NFR1, NFR3a).** The time to make a 60- or 100-slide PPT is a recorded reference value; U3's layout runs inside the Make slides run, off the Swing thread, as U2 already does. Source: requirements.md NFR1, NFR3.
9. **Slide quality is checked after launch (NFR6).** "No touch-up on 4 consecutive Sundays" is an outcome measured after launch; U3's part is its layout rules (BR3.1, BR3.2, BR4.2), checked by its tests and the manual check of one real PPT before each release. Source: requirements.md NFR6, NFR13.
10. **The rest do not apply to U3.** Start-up (NFR2), operating systems (NFR4, U3 is plain Java with no platform code), ease of use and legacy retirement (NFR5, NFR7), keyboard and contrast (NFR8, U3 has no screen), typed-work reliability (NFR11, U3 writes no file) and release safety (NFR17) belong to the Units with screens, files and releases. Source: unit-of-work.md U3, U4, U7.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]:

## Q2. [Developer] Older AutoPPTData files and the required settings (NFR12)

NFR12 says "a newer app reads older ones" (configuration files). Your functional design answers Q37 to Q39 make every setting required, with no fallback, so a U3 build with today's `layout.yaml` (which has no `sideInset`, `verseTextStart`, `titleSmallSize`, `blockGap`, `paragraphGap`, `hymnSplitFrom` or `hymnSplitTo`) loads it, but Make slides makes no slides until they are added. These two statements conflict. Which should U3 record?

A. Change NFR12 (archive and mark first): a newer app still loads older configuration files, but Make slides needs every setting the service's slide types use, and the developer adds the new settings to AutoPPTData before the first U3 build is used (the AutoPPTData notes in the functional design). No `schemaVersion` change, because the new keys are additive and older builds ignore them. (Recommended: it matches your no-hidden-settings rule and keeps today's builds working.)
B. Raise `layout.yaml`'s `schemaVersion` to 2 when the new settings are added, so an older build refuses the new file with its update message, and NFR12 stays as it is
X. Other (please specify)

[Answer]:

## Q3. [Developer] How thorough U3's tests are (NFR13)

NFR13 keeps "thorough tests" for passage layout, pagination, text measurement and chapter references, and a compact suite elsewhere. It was written before U3's design, so it does not name hymn layout, text-block layout and numbering, titles (capitals, 2 lines, the "…" cut), the dates, or the settings check. Which should U3 use?

A. Thorough tests for every U3 rule (each BR1 to BR8 rule has its own tests, including the corner cases in the functional spec), and NFR13 is archived and changed to name hymn layout, text-block layout and numbering, titles, dates and the settings check beside the four it names. (Recommended: these rules decide what every slide looks like, and they are all pure logic, so the tests are cheap.)
B. Thorough tests only for the four parts NFR13 names; for the other U3 parts, one test for the main case and one for each corner case the functional spec lists
X. Other (please specify)

[Answer]:

## Q4. [Developer] What U3 writes to the log

The documents say passage text is never logged and the typed reference may be (FR15.4), and the settings check logs the file, the slide type and the missing key (BR8.4). They do not say what else U3's layouts may log: hymn titles and lyrics, announcement, catechism and quote text, and the cut titles of Q33 and Q45. Which should U3 use?

A. U3 logs, at INFO, one line per laid-out row: the slide type key, the number of slides, and the rule events (a title cut with "…", a verse split across slides, a 2-line title); at WARN, the settings check and an unmeasurable slide. It never logs verse, lyric, title, announcement, catechism or quote text, only the typed reference, as FR15.4 allows. (Recommended: the log stays useful for "why did this row get 3 slides" without holding service text.)
B. As A, and hymn titles may also be logged, because they come from the shared library and are not private
C. U3 logs nothing itself; `MakeSlidesRun` logs the row results as it does in U2
X. Other (please specify)

[Answer]:

## Q5. [Developer] The random hymn backgrounds in tests

BR4.6 picks each hymn's background at random, with no repeat until the pool is used, and each run picks again (Q16 A). A test cannot check a truly random pick. How should U3 make it testable?

A. The layout takes its random source from outside (a `java.util.random.RandomGenerator` given through Guice); the app gives it a fresh, unseeded generator for each run, and tests give it a fixed seed so the picks can be checked. (Recommended: the app's behaviour stays random, and the no-repeat rule can be tested exactly.)
B. Tests only check the no-repeat rule over many runs, with the real random source
X. Other (please specify)

[Answer]:

## Q6. [Developer] A limit on how long U3's layout of one service may take

NFR1 and NFR3 give no pass or fail time for making slides, and U3's layout is local work with no network. A very long passage or hymn could make the balancing (BR3.2) repeat many moves. Should U3 have its own limit?

A. No time target; instead a test checks that BR3.2's moves always end (each move narrows a difference, so the number of moves is limited by the number of units) and that laying out the largest service NFR3 names (100 slides) finishes in a test run without a timeout. (Recommended: it matches NFR1 and NFR3, which record time but do not fail on it, and still guards against a loop that never ends.)
B. A target: laying out a 100-slide service takes under 2 seconds on the developer's Mac, checked by a test
X. Other (please specify)

[Answer]:
