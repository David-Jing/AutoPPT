# AutoPPT configuration

These files tell the AutoPPT app which template to use and how to build each service's PPT. The app downloads them with the shared library and only reads them; it never changes them. The developer edits them here and commits the change, and every operator's app picks it up at its next start.

Every YAML file starts with `schemaVersion: 1`. Keep it at 1 when you add an optional field. Raise it only when a field is removed, renamed or changes meaning, and only together with an app release that reads the new version: an app that finds a version higher than it knows refuses the file and asks for an update.

| File | What it holds | Who edits it |
|---|---|---|
| `app.yaml` | The template list: the Google Slides id of each template and its language. Today one English template (v3). When a new template version is made, check the copy is in the shared templates folder before putting its id here. Also `pptName`, the name of each PPT made, where `{date}` is the service date as 2026-12-27. | The developer |
| `slide-types.yaml` | One entry for each slide type the app offers under "+ Add slide": the key (the identity of the type), the template tag or the ordered list of tags, the layout kind, the editor and the default title. The tags must match the `autoppt:` tags in the template's speaker notes. Provisional: the title-text layout of each type and the static tag names are corrected after the first real run. | The developer |
| `presets/normal.yaml` | The default slide list every new service starts from, row by row, by slide-type key, with a title for the Bible passage and catechism rows. It is the only preset. Provisional: taken from the 27 September and 4 October 2026 PPTs. | The developer |
| `layout.yaml` | The layout numbers in points: the gaps between verses, hymn blocks and paragraphs, the safety margin taken off the box height, the side inset, the reference indent, the verse number spacing, where a long lyric line and a title are split, and the text for an empty schedule role. Each is required by the slide types that use it. See docs/layout-calibration.md in the AutoPPT project. | The developer, from the measurements |
| `fonts.yaml` | The measurement font for each font used in a template placeholder box: Century Gothic regular and bold are measured with the bundled TeX Gyre Adventor regular and bold. A new font in a placeholder box needs an entry here. The optional `metrics` give each font's line height (a multiple of the font size) and width scale, so the measurement matches what Google Slides renders. Provisional until measured on real slides. | The developer |

To try new `layout.yaml` or `fonts.yaml` values before committing them, run the app from the AutoPPT project with `./gradlew :app:run -PdevConfigDir=../AutoPPTData/config`; it then reads this folder on every start. The AutoPPT project's `docs/layout-calibration.md` explains each value.

## Keep this repository small

This repository holds only the `hymns/` and `config/` folders. Do not add images, archives, PDFs or other documents. The app's full download fetches the whole repository as one archive, with a 5-minute time limit and no size limit, and keeps only `hymns/` and `config/`. Anything else makes every first start slower and, on a weak connection, can push the download past the time limit, which stops the app from starting.
