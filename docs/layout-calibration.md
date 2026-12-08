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
- Only the Gradle `run` task passes the folder to the app, as the JVM property `autoppt.dev.configDir`. The packaged app never sets it.

When the values look right on real slides, commit the files in `AutoPPTData`, and copy `layout.yaml` and `fonts.yaml` to `core/src/test/resources/autopptdata/config/` in this project so the two copies stay byte-identical (`AutoPptDataFilesTest` reads the test copy).

A good way to check a value: make a PPT with a long passage, such as Psalm 119:1-24, open it in Google Slides, and look at the last line of each slide. A line that runs past the box or a large empty space at the bottom both tell you which value to change.

## layout.yaml

All values are in points (1 pt is 1/72 inch).

| Value | What it does |
|---|---|
| `verseGap` | The space between two paragraphs on a slide, for example between two verses. The paginator counts it, and the app writes it as the space above each paragraph after the first on a slide, so the slide shows exactly the gap that was measured. Tuned: 12. |
| `safetyMargin` | Taken off the height of the `{Text}` box before lines are counted, as a reserve for any difference between the measured and the rendered text. The `{Text}` box padding, measured in Google Slides (Format options, Text fitting, Padding) on every v3 template, is 0.05 in (3.6 pt) at the top and bottom and 0.1 in (7.2 pt) on the left and right; the left and right padding is `sideInset`. The top and bottom padding is already covered by the measuring (the `lineHeight` factor), so the tuned value is 0 and passage slides fit with a little room to spare. To fit more lines on a slide, tune `lineHeight`, not this value. Raise this value only when the last line runs past the box. Tuned: 0. |
| `sideInset` | Optional. Taken off each side of the box width before text is wrapped, for the box's left and right padding. 7.2 (0.1 inch, Google Slides' usual padding) when left out. |
| `referenceRightIndent` | Optional. The reference line's distance from the right edge of the box, so it does not sit flush against it. The app writes it as the reference paragraph's end indent (`indentEnd`), with the paragraph aligned to the right, and wraps the reference at the box width less this indent. An indent is used rather than trailing spaces because Google Slides may trim trailing spaces. 18 when left out. Tuned: 36. |
| `sourceIndent` | The indent of a quote's source line. Used by later slide types, not by passages. |
| `emptyRoleText` | The text shown for an empty role on the schedule slide. Used by later slide types. |

The paragraph line spacing (for example 105% in the v3 template) is not in `layout.yaml`: the app reads it from the template and multiplies each line's height by it.

## fonts.yaml

The app cannot measure text with the template's own font (Century Gothic is not bundled), so it measures with a bundled stand-in and corrects the result with these values.

| Value | What it does |
|---|---|
| `fonts` | For each font used in a placeholder box, the bundled measurement font: `"Century Gothic": "TeX Gyre Adventor"` and `"Century Gothic Bold": "TeX Gyre Adventor Bold"`. Bold text uses the `... Bold` entry. Every font in a placeholder box needs an entry. |
| `metrics` | Optional. For a font listed under `fonts`, how it renders in Google Slides compared with its measurement font. A font with no entry uses the measurement font as it is. |
| `metrics.<font>.lineHeight` | The height of one line as a multiple of the font size, before the paragraph line spacing. When set, it replaces the measurement font's own line height. TeX Gyre Adventor measures 0.92 (a 30 pt line is 27.7 pt); Century Gothic is about 1.23. Raise it when slides hold fewer lines than counted. Must be above 0 and at most 5. Tuned: 1.23 for regular and bold. |
| `metrics.<font>.widthScale` | Multiplies the measured width of the text, so the app wraps lines where Google Slides does. Raise it above 1.0 when Slides wraps a line earlier than the app expected (a line on the slide breaks into two). Must be above 0 and at most 5. 1.0 when left out. Tuned: 1.0. |

How the numbers combine for one line of the v3 passage slide (30 pt bold, 105% line spacing, `lineHeight` 1.23): 30 × 1.23 × 1.05 = 38.7 pt per line. The box is 306.3 pt high, so with `safetyMargin` 0 all of it is counted: 7 lines, or fewer when the gaps between verses are counted.

Spike S1 is meant to measure these values against what Slides renders; until then they are provisional.
