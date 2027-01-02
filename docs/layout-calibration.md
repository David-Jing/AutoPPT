# Calibrating the layout

This page is for the developer. It explains how to try layout values on your own computer before you commit them to `AutoPPTData`, and what each value in `layout.yaml` and `fonts.yaml` does.

## Try values without a commit

The app normally reads its configuration files from the library it downloads from `AutoPPTData`. For calibration you can point it at a local folder instead:

```sh
cd /Users/david/Documents/AutoPPT
./gradlew --no-daemon :app:run -PdevConfigDir=../AutoPPTData/config
```

- `-PdevConfigDir` names a folder laid out like `AutoPPTData/config`: `app.yaml`, `slide-types.yaml`, `presets/normal.yaml`, `layout.yaml` and `fonts.yaml`. A relative path is resolved against the AutoPPT project folder.
- The app reads the five files from that folder on every start, so an edit takes effect the next time you start the app. Quit the app, edit the file, run the command again.
- Everything else is unchanged: the first start, sign-in, the library download, the update check and the hymns still come from the library.
- At start-up the log has one WARN line, `app dev config folder="..." reads the configuration files from this folder, not the library`, so a log shows when a run used local values.
- If the folder or one of the five files is missing, cannot be read or is not valid, the app shows a message naming the folder and the file, and exits. For a file that is not valid the message ends with the reason code, for example `(CONFIG_FIELD_MISSING)` or `(CONFIG_BAD_FONTS)`.
- Only the Gradle `run` and `checkTemplate` tasks pass the folder to the app, as the JVM property `autoppt.dev.configDir`. The packaged app never sets it.

When the values look right on real slides, commit the files in `AutoPPTData`, and copy `layout.yaml` and `fonts.yaml` to `core/src/test/resources/autopptdata/config/` in this project so the two copies stay byte-identical (`AutoPptDataFilesTest` reads the test copy).

A good way to check a value: make a PPT with a long passage, such as Psalm 119:1-24, open it in Google Slides, and look at the last line of each slide. A line that runs past the box or a large empty space at the bottom both tell you which value to change.

## layout.yaml

All lengths are in points (1 pt is 1/72 inch). No value has a default in the code. A value is needed only by the slide types that use it. When one is missing, Make slides stops with "A setting is missing from the shared library. Ask the developer.", and the log names the file, the slide type and the key. A value that is present but out of range stops the app at start-up instead, with the update-required screen. The paragraph line spacing (for example 105% in the v3 template) is not here: the app reads it from the template.

| Value | Used by | What it does |
|---|---|---|
| `verseGap` | Passages | The space above each verse after the first, and above the reference line when no blank line goes there. Tuned: 12. |
| `blockGap` | Hymns | The space between hymn blocks that share a slide. Tuned: 12. |
| `paragraphGap` | Announcements, supplications, catechism, quotes | The space between paragraphs and list items, and above a quote's source line when no blank line goes there. Tuned: 12. |
| `safetyMargin` | Every slide type whose text is paged | Taken off the box height before lines are counted, as a reserve for any difference between the measured and the rendered text. The Slides API doesn't expose a box's insets; the 3.6 pt top and bottom padding is already covered by `lineHeight`, so the tuned value is 0. Raise it only when the last line runs past the box; to fit more lines, tune `lineHeight`. |
| `sideInset` | Every slide type whose text is paged or whose title is measured | Taken off each side of the box width before text is wrapped, for the box's left and right padding (0.1 in on the v3 templates). Tuned: 7.2. |
| `referenceRightIndent` | Passages, quotes | The end indent of the passage reference line and the quote's source line. The app writes it as the paragraph's `indentEnd`, right-aligned, and wraps that line at the box width less this indent. An indent is used because Google Slides may trim trailing spaces. Tuned: 36. |
| `verseTextStart` | Passages | The distance from the inside of the box padding to each verse's first word. The app uses this or the widest raised verse number plus the `verseNumberGap` spaces, whichever is larger; 0 uses the measured number alone. Tuned: 0. |
| `verseNumberScale` | Passages | The width of a raised verse number as a fraction of its width at the body size, because Slides draws a superscript smaller. Above 0 and at most 1. Tuned: 0.65. |
| `verseNumberGap` | Passages | The number of spaces between a verse number and its first word when every verse number in the row has 1 or 2 digits. Tuned: 2. |
| `wideVerseNumberGap` | Passages | The same when any verse number in the row has 3 digits (for example Psalm 119:100). Tuned: 1. |
| `hymnSplitFrom`, `hymnSplitTo` | Hymns | A lyric line too wide for the box is split at punctuation between these fractions of its length, otherwise at the space nearest the middle. 0 to 1, `hymnSplitTo` not below `hymnSplitFrom`. Tuned: 0.4 and 0.8. |
| `emptyRoleText` | Schedule | The text shown for an empty role. Tuned: "N/A". |

`sourceIndent` is still in the file but the app doesn't read it. It stays because older app versions fail to start without it.

## fonts.yaml

The app can't measure text with the template's own font (Century Gothic isn't bundled), so it measures with a bundled stand-in and corrects the result with these values.

| Value | What it does |
|---|---|
| `fonts` | For each font used in a placeholder box, the bundled measurement font: `"Century Gothic": "TeX Gyre Adventor"` and `"Century Gothic Bold": "TeX Gyre Adventor Bold"`. Bold text uses the `... Bold` entry. Every font in a placeholder box needs an entry. |
| `metrics.<font>.lineHeight` | Required for every font under `fonts`. The height of one line as a multiple of the font size, before the paragraph line spacing; it replaces the measurement font's own line height. TeX Gyre Adventor measures 0.92 (a 30 pt line is 27.7 pt); Century Gothic is about 1.23. Raise it when slides hold fewer lines than counted. Above 0 and at most 5. Tuned: 1.23 for regular and bold. |
| `metrics.<font>.widthScale` | Required for every font under `fonts`. Multiplies the measured width of the text, so the app wraps lines where Google Slides does. Raise it above 1.0 when Slides wraps a line earlier than the app expected. Above 0 and at most 5. Tuned: 1.0. |

How the numbers combine for one line of the v3 passage slide (30 pt bold, 105% line spacing, `lineHeight` 1.23): 30 × 1.23 × 1.05 = 38.7 pt per line. The box is 306.3 pt high, so with `safetyMargin` 0 all of it is counted: 7 lines, or fewer when the gaps between verses are counted.
