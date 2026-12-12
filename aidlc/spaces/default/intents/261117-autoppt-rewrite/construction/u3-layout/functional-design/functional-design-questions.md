# Functional Design Questions: u3-layout

Unit U3 (kind `library`) builds the full paginator and the passage, hymn, text-block and simple slide layouts, with the service dates (unit-of-work.md U3). It also runs spike S2 first (moved from U1, 2026-12-07), and it adds the layout setting `verseTextStart` that the developer asked for on 2026-12-08. The questions below confirm what the documents settle and ask what they do not. Q2 to Q8 cover S2 and `verseTextStart`; Q9 to Q16 cover the other layouts.

## Q1. What your documents already answer

1. **Passage rules V1 to V7.** Each verse is one flattened paragraph with a gap between verses; a verse that does not fit starts the next slide and is split only if it alone is taller than a slide, at a line boundary; verse numbers are superscript; each piece of the passage field, and each new chapter within a piece, starts a new slide and ends with its own reference line on its last slide, aligned to the right and kept `referenceRightIndent` from the right edge; the title repeats on each slide. Source: high-level-design.md §7.3 V1 to V7; requirements.md FR5.5 to FR5.9; U2's `PassageLayout` already does all of this except balancing and the hanging indent.
2. **Balanced slides.** Among the valid break points (whole verses, whole hymn blocks, sentence boundaries), the paginator picks the split with the smallest line-count difference, aiming for at most 2 lines; "14 lines with room for 10 gives 7 + 7", so the number of slides stays the smallest that fits. Each chapter of a passage, each hymn and each text item is balanced on its own. Source: requirements.md FR5.7; high-level-design.md §7.2.
3. **Hymn rules H1 to H6.** A gap between blocks; a block that does not fit moves to the next slide and one taller than a slide is split evenly; lines split at a comma, semicolon, exclamation mark or full stop between 40% and 80% of the line, otherwise at the space nearest the middle, and nothing is left to soft-wrap; repeats collapse to "(x2)" and adjacent short blocks merge when they fit; titles read "TITLE (n/N)" on a hymn of two or more slides and the bare title on a one-slide hymn; each hymn gets one random background shared by its slides, with no repeat in a service until the pool is used up; the arrangement sets the block order, otherwise file order; no CCLI, copyright or credits. Source: high-level-design.md §7.3 H1 to H6; FR6.1 to FR6.7.
4. **Text blocks T1 to T3.** A gap between paragraphs; overflow continues on the next slide at a sentence boundary, otherwise at a word, with the title repeated; lists use Google's own bullets and numbering; the Spiritual Wisdom source line comes last on the last slide, starts with "— " and sits toward the right; text is CommonMark (bold, italic, bullet and numbered lists, line breaks, links), and anything else shows as plain text with a warning. Source: §7.3 T1 to T3; F5, F5a; FR9.3 to FR9.6.
5. **Dates.** The service date is today if today is a Sunday, otherwise the next Sunday, in the computer's local time zone; headers read "September 27th, 2026" with the ending raised ("th" for 11 to 13 and any number ending 0 or 4 to 9, otherwise "st", "nd", "rd"); next week's schedule date is the Sunday after the service date. Source: FR3.2, FR4.3, FR10.2.
6. **Simple slides.** The schedule writes each role into its placeholder and "N/A" for an empty one, keeping the cell formatting; Chinese Monthly Scripture has only a title (default 本月金句) and a reminder in its speaker notes; static slides are copied as they are. Source: F7, F12; FR10.1, FR11.
7. **Odd text.** A very long unbroken word, emoji, combining marks and right-to-left text never overflow the box; a word too long for a line is broken inside, at a character boundary, as U2 already does. Source: FR9.7; U2 review C-07.
8. **No network.** U3 is pure layout in `core`; it calls neither Google nor the screens. Source: unit-of-work.md U3, Boundaries.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: B. Changes: (1.1) The title is repeated only across slides of the same chapter: a passage field of Genesis 1-2 gives slides titled Genesis 1:1-31 and slides titled Genesis 2:1-25. (1.2) The at-most-2-lines balance is a heuristic, not a strict requirement. (1.3) Remove the repeat collapse to "(x2)" altogether; the user writes repeats into the hymn themselves. (1.4) The Spiritual Wisdom source line is aligned to the right and padded from the right edge like the passage reference line, using a configurable value (the same layout.yaml value, referenceRightIndent, is fine). Items 4 to 8 otherwise as stated.

## Q2. [Developer] How spike S2 is run

S2 tests whether Google Slides lines up a verse's continuation lines with the text after its superscript number when the paragraph has a hanging indent (`indentStart` and `indentFirstLine`) and a tab follows the number. The design says "one API-built slide" (high-level-design.md §12) but not who builds it or how. How should S2 be run?

A. The AI developer agent writes a small developer-only test in this project that, from your terminal with your own sign-in, writes one test slide (1-, 2- and 3-digit verse numbers, a long verse that wraps, both a tab and spaces after the number) into a copy of the v3 template; you open it and judge the result
B. You build the test slide by hand in a copy of the v3 template in Google Slides, using the paragraph indent and a tab, and tell me what you see
C. U3 builds the real hanging indent first, and S2 is the first real Make slides run with a long passage; you judge that PPT
X. Other (please specify)

[Answer]: C

## Q3. [Developer] What counts as an S2 pass

The design says S2 checks that the indent "renders evenly" (feasibility-assessment.md) but gives no measurable pass condition. Which should U3 record as a pass?

A. On the rendered slide, the first word of every verse (1-, 2- and 3-digit numbers, for example verses 9, 10 and 100) starts at the same place, and every continuation line starts at that place too, judged by your eye in Google Slides
B. As A, and also in the PDF export Google makes of the slide, measured to within 1 pt
X. Other (please specify)

[Answer]: A

## Q4. [Developer] Where `verseTextStart` is measured from

You asked for `verseTextStart` in `layout.yaml`: the distance in points from the left edge of the text box to the first word of each verse. Google Slides measures a paragraph's `indentStart` from the inside of the box's padding (the 7.2 pt `sideInset`), not from the box's outer edge, and the documents do not say which edge you mean. Which should the value mean?

A. From the inside of the padding, the same place Google measures `indentStart` from, so the value is written as the paragraph's indent unchanged
B. From the outer edge of the text box; the app takes the 7.2 pt `sideInset` off before writing the indent
X. Other (please specify)

[Answer]: A

## Q5. [Developer] One `verseTextStart` for every passage slide, or one per slide type

The passage slides do not share one font size: the Opening Passage `{Text}` is 28 pt and the Bible Passage `{Text}` is 30 pt bold (high-level-design.md §2.3 and the U2 manual test), and the Offering box has its own size. A raised 3-digit number at 30 pt bold is wider than at 28 pt. Should `layout.yaml` hold:

A. One `verseTextStart` for every passage slide type, set wide enough for a raised 3-digit number at the largest size
B. One value for each passage slide type (Opening Passage, Bible Passage, Offering), keyed by the slide-type key
C. A value in multiples of the font size (for example 1.6 times the size), so one setting suits every box
X. Other (please specify)

[Answer]: A

## Q6. [Developer] What `verseTextStart` is when layout.yaml leaves it out, and when a number does not fit

Every other optional layout value has a default when it is left out (for example `referenceRightIndent` 18). The documents give none for `verseTextStart`, and do not say what happens when a raised number (such as Psalm 119:176) is wider than `verseTextStart`. What should happen?

A. When left out, no hanging indent is written and verses start at the box edge as in U2 today; when a number is wider than the value, the slide stops with "Couldn't measure the slide. Ask the developer." (the existing layout message) and the log names the verse number and the value
B. When left out, the app uses the width of the widest raised number in the passage plus one space; a number wider than a set value pushes only that verse's first word along
C. When left out, a fixed default that S2 sets (you give it after S2); a number wider than the value stops the slide as in A
X. Other (please specify)

[Answer]: B

## Q7. [Developer] A verse split across two slides

A verse taller than a slide is split at a line boundary (V2), so its second part starts a slide with no verse number. With the hanging indent, should that second part:

A. Keep the same indent, so its lines start at `verseTextStart` like the verse's other continuation lines
B. Start at the box edge, as a new paragraph with no number
X. Other (please specify)

[Answer]: A

## Q8. [Developer] The fallback if S2 fails

If S2 shows Google Slides does not treat the hanging indent as a tab stop, the fallback is measured spacing: the app works out, with the measurement font, how many spaces after the raised number (normal and superscript spaces, as the old Python app counted them) bring the first word to `verseTextStart`. Spaces come in fixed widths, so the first word can land up to about half a space short of or past the continuation lines. Is that acceptable?

A. Yes: get as close as the space widths allow; continuation lines still use the paragraph indent
B. No: if S2 fails, stop and decide again before building the hanging indent
X. Other (please specify)

[Answer]: A, with normal and superscript spaces counted, as the old Python app did.

## Q9. [Developer] When a hymn line is split

H3 says lines are split "so their lengths on a slide stay similar" and "text is never left to soft-wrap". The documents do not say whether a line that fits the box is ever split. Which lines should the line splitter split?

A. Only a line too wide for the box; a line that fits stays whole, even if it is much longer than its neighbours
B. Also a line that fits but is much longer than the other lines on its slide (say, more than 1.5 times the median line), so the lines look even
X. Other (please specify)

[Answer]: A

## Q10. [Developer] Repeats and short blocks in hymns

H4 says repeats collapse to "(x2)" and adjacent short blocks merge when they fit, based on the legacy `HymnMaker`, which D26 allows to be improved. The documents do not define a repeat or a short block. Which rules should U3 use?

A. A repeat is a block whose text is identical (ignoring case, spacing and punctuation) to the block just before it in the sung order; it is dropped and "(x2)" (or "(x3)" and so on) is added to the end of the kept block's last line. A short block is one of at most 2 lines; two adjacent short blocks join into one block when the result fits on the slide
B. Copy the legacy `HymnMaker` rules exactly (I'll read the legacy code and write them into the rules for you to confirm)
X. Other (please specify)

[Answer]: X. Remove the feature: no repeat collapse and no merging of short blocks. Users can now edit the hymn directly.

## Q11. [Developer] Long hymn titles

H5 and §7.2 say a long hymn title "uses a second size, or the body moves down" (the legacy rule), but give neither the second size nor how far the body moves. What should U3 do when the title with its "(n/N)" does not fit on one line of the `{Title}` box?

A. Use a second, smaller size set in `layout.yaml` (a new optional value, for example `hymnTitleSmallSize`); if it still does not fit, let the title wrap to two lines and move the `{Text}` box down by one title line
B. Never shrink: let the title wrap to two lines and move the `{Text}` box down by the extra line
C. Copy the legacy rule (I'll read the legacy code and write it into the rules for you to confirm)
X. Other (please specify)

[Answer]: A

## Q12. [Developer] Numbered supplications that continue onto another slide

Supplications are numbered items on as few slides as possible, using Google's own numbering (T2). Google's numbered list (`createParagraphBullets`) always starts at 1 on each slide's box, and the API has no way to set a start number, so items 4 and 5 on a second slide would show as 1 and 2. What should U3 do?

A. Write the numbers as plain text ("4. ") instead of Google's numbering, with a hanging indent so wrapped lines line up, on every slide
B. Use Google's numbering on the first slide and plain-text numbers on continuation slides
C. Keep Google's numbering and accept that each slide restarts at 1
X. Other (please specify)

[Answer]: A

## Q13. [Developer] What a sentence boundary is

Announcements, catechism and quotes continue onto another slide at a sentence boundary, otherwise at a word (T1). The documents do not define a sentence boundary. Which rule should U3 use?

A. After a full stop, question mark or exclamation mark (optionally followed by a closing quote or bracket) that is followed by a space and then a capital letter or digit, or at the end of a paragraph; common abbreviations ("Mr.", "Dr.", "St.", "e.g.", "i.e.", "vs.") are not boundaries. Chinese full stops (。！？) also count, for the later Chinese template
B. Java's built-in sentence breaker for the English locale (`BreakIterator`), as it is
X. Other (please specify)

[Answer]: B

## Q14. [Developer] How the Spiritual Wisdom source line sits toward the right

T3 says the source line ("— Imitation of Christ by Thomas Kempis") sits toward the right. §7.1 offers two ways: aligned to the right with an end indent (as the reference line does), or a large `indentStart` from `layout.yaml` "for the current look", which the legacy app made with five tabs. `layout.yaml` has `sourceIndent` (6 pt today) for it. Which should U3 use?

A. Aligned to the right, kept `referenceRightIndent` from the right edge, like the passage reference line; `sourceIndent` is not used
B. Left-aligned with a large start indent of `sourceIndent` points, for the current look; you set `sourceIndent` to the value you want (6 pt is far too small for that look)
X. Other (please specify)

[Answer]: A

## Q15. [Developer] Where the header date goes

Headers (Sunday Service, Worship and Sermon) use the `autoppt:title-text 1` slide, which has `{Title}` and `{Text}` (high-level-design.md §2.3). FR4.3 fills in the date, and the Sermon Header adds a speaker, but the documents do not say which placeholder holds the date or the speaker. Where should they go?

A. `{Title}` holds the header title; `{Text}` holds the date, and for the Sermon Header the speaker on the line after the date
B. `{Title}` holds the title and the date on two lines; `{Text}` holds the speaker (empty for the other headers)
X. Other (please specify)

[Answer]: A. {Title} holds the header title (for the Sermon Header, the sermon title); {Text} holds the date, and for the Sermon Header the speaker.

## Q16. [Developer] Hymn backgrounds on Try again

H6 picks each hymn's background at random with no repeat in a service. When the same service is made again (Try again, or Make slides a second time), should the hymns keep the backgrounds they got the first time?

A. No: each run picks again at random
B. Yes: the picks are fixed for a service (a seed stored with the service), so the same service always gives the same backgrounds until its hymns change
X. Other (please specify)

[Answer]: A

## Follow-up questions (2026-12-08)

Some answers above leave a point open, or differ from an approved document. These questions settle them before the summary.

## FQ1. [Developer] Which title a passage slide gets (Q1.1)

Your change 1.1 says a passage field of Genesis 1-2 gives slides titled "Genesis 1:1-31" and slides titled "Genesis 2:1-25". The documents say the title is optional and typed on a Bible Passage row (FR5.2), and that it "repeats on each slide" (V3, FR5.7). The Opening Passage has no title and the Offering has its fixed "OFFERING" heading (FR5.1, FR5.12). Which title should a Bible Passage slide get?

A. When the row's title is empty, each chapter's slides are titled with that chapter's reference; a typed title is used as it is on every slide of every chapter. The Opening Passage and Offering still have no title
B. Every Bible Passage slide is titled with its chapter's reference, in place of a typed title, and the title field is removed from the row
C. A typed title is kept and the chapter's reference is added after it, for example "Call to Worship: Genesis 1:1-31"; with no typed title, only the reference
X. Other (please specify)

[Answer]: A, clarified: static titles are kept as they are. A {Title} field where the Bible reference is expected is filled with that chapter's reference, for example Genesis 1:1-31.

## FQ2. [Developer] How the chapter reference in a title is written (Q1.1)

Your example writes a whole chapter as "Genesis 1:1-31". The reference line (V7, FR5.9) writes a whole chapter as "Genesis 1" and a part of one as "Genesis 1:30–31" with an en dash. Which form should a title use?

A. The same form as that chapter's reference line, without the "—": "Genesis 1", "Genesis 1:30–31", "John 3:16"
B. Always chapter:first-last verse, as in your example: "Genesis 1:1-31", "Genesis 1:30-31", and chapter:verse for one verse
X. Other (please specify)

[Answer]: B

## FQ3. [Developer] What "heuristic" means for balancing (Q1.2)

FR5.7 already calls balancing a soft requirement, but it keeps one testable rule: among the valid break points, with the fewest slides, the paginator picks the split with the smallest line-count difference, and a split within 2 lines is chosen when one exists. Your change 1.2 says the 2-line balance is a heuristic. Which should U3 build and test?

A. Keep FR5.7 as written: the 2 lines is only a target, and tests check that the smallest difference among the valid break points is chosen
B. A simpler rule: fill the slides in order, then move whole verses, blocks or sentences from the fuller slide to the emptier one while that narrows the difference; tests check only the fewest slides, no overflow, and that no single move would narrow the difference further. FR5.7's testable rule is changed to match
X. Other (please specify)

[Answer]: B

## FQ4. [Developer] Removing hymn repeats and short-block merging from the documents (Q1.3, Q10)

Your answers remove both the "(x2)" repeat collapse and the merging of short blocks. Approved documents still require them: requirements.md FR6.3, high-level-design.md H4 and its §7.2 rows (`LyricsCleaner`), and components.md `HymnLayout`. What should happen to those documents?

A. Archive each one first, then remove FR6.3 and H4 and the §7.2 rows, and change the `HymnLayout` behaviour, each marked "(Changed 2026-12-08, u3-layout functional-design)". U3 shows each block as written, in arrangement order (a chorus named three times is shown three times)
B. Leave the inception documents as they are and record the removal only in U3's functional design
X. Other (please specify)

[Answer]: A

## FQ5. [Developer] What happens to `sourceIndent` (Q1.4, Q14)

Q1.4 and Q14 both right-align the Spiritual Wisdom source line, kept from the right edge like the reference line. `sourceIndent` (6 pt) is still in `layout.yaml`, `LayoutSettings` and components.md. Which should U3 do?

A. Use `referenceRightIndent` for both lines, and remove `sourceIndent` from `layout.yaml`, `LayoutSettings` and components.md
B. Add a separate `sourceRightIndent` that uses `referenceRightIndent` when it is left out, and remove `sourceIndent`
C. Use `referenceRightIndent` for both lines, and leave `sourceIndent` where it is, unused
X. Other (please specify)

[Answer]: A

## FQ6. [Developer] When S2 runs (Q2)

Your Q2 answer (C) makes S2 the first real Make slides run with a long passage, after U3 builds the real hanging indent. unit-of-work.md U3 (Changed 2026-12-07) says S2 runs "before the full `PassageLayout` is built", and high-level-design.md §12 calls S2 "one API-built slide". Which order should U3 follow?

A. Change unit-of-work.md and §12 (archive first, mark the change): U3 builds the hanging indent with the tab, then S2 is the first real Make slides run with a long passage; if it fails, the measured-spacing fallback (Q8) replaces the tab and the PPT is made and checked again
B. Keep the order in unit-of-work.md: build only the hanging indent first, and run S2 as a Make slides run with one long passage row before balancing, chapters and the other passage rules are built
X. Other (please specify)

[Answer]: A

## FQ7. [Developer] The `verseTextStart` default and a number that does not fit (Q6)

Your Q6 answer (B) leaves three points open. First, it does not say over how much text the widest raised number is found. Second, it does not say which kind of space is added. Third, with the tab method, a number wider than the indent makes Google Slides move the text to its next tab stop, not to one space after the number. Which rules should U3 use?

A. The widest raised number is found over the whole passage field of the row (all its pieces and chapters), so the first words line up on every slide of that row; the space is one normal space at the body font size. When a set value is too narrow for a verse's number, that verse gets one normal space after the number in place of the tab, and its continuation lines still start at `verseTextStart`
B. As A, but the widest number is found per slide, so slides of one row can start their first words at different places
X. Other (please specify)

[Answer]: X. Scan the whole set of verses in the row first. If verseTextStart is too narrow for the widest raised verse number, use the widest number plus one normal space instead, for every verse in that set. In effect the start is max(minimum required space, verseTextStart), so everything within that set of verses is uniform.

## FQ8. [Developer] The smaller hymn title size and moving the body down (Q11)

Your Q11 answer (A) adds an optional `hymnTitleSmallSize` to `layout.yaml`. It does not say what happens when the value is left out, or whether moving `{Text}` down also makes the box shorter. Which should U3 do?

A. When left out, there is no second size and a long title goes straight to two lines. Moving down means the top of `{Text}` moves down by one title line and its height shrinks by the same amount, so its bottom stays where it is; the paginator measures against the shorter box
B. When left out, the second size is 80% of the title's template size, rounded down to a whole point; moving down works as in A
X. Other (please specify)

[Answer]: A

## FQ9. [Developer] Which numbered lists use plain-text numbers (Q12)

Your Q12 answer (A) writes supplication numbers as plain text with a hanging indent. T2 and the §7.1 numbering row say lists use Google's bullets and numbering. A numbered list written in an announcement, catechism body or quote can also continue onto another slide and restart at 1. Which lists should use plain-text numbers?

A. Supplications only; numbered lists inside announcements, catechism and quotes keep Google's numbering. T2 and §7.1 are archived and changed to say so
B. Every numbered list (supplications, and CommonMark numbered lists in announcements, catechism and quotes); bullets keep Google's bullets. T2 and §7.1 are archived and changed to say so
X. Other (please specify)

[Answer]: B, still respecting the Markdown the user wrote.

## FQ10. [Developer] The Sermon Header's lines (Q15)

Your Q15 answer puts the sermon title in `{Title}`, which matches FR4.3 ("Header and Sermon Header take a title"). It does not say the order of the date and the speaker in `{Text}`. Which order should U3 use?

A. The date on the first line, the speaker on the next line
B. The speaker on the first line, the date on the next line
X. Other (please specify)

[Answer]: X. Sermon Header slides (autoppt:title-text 13) contain no date: {Title} is the sermon title and {Text} is the speaker. Only autoppt:title-text 1 contains a date: {Title} is the title and {Text} is the date.

## Further follow-up questions (2026-12-08)

Three answers above still leave a point open or differ from an approved document.

## FQ11. [Developer] Which Bible Passage titles are replaced by the chapter reference (FQ1)

Your FQ1 answer keeps static titles as they are and fills a `{Title}` "where the Bible reference is expected" with the chapter's reference. Every Bible Passage row in the default list has a default title from its preset (Call to Worship, Monthly Scripture, Bible Verse Memorization, Prayer of Confession, Sermon Passage; U2 functional-spec.md, slide types table), and the user can type over it or clear it. The documents do not say how the app knows a title "expects the reference". Which rule should U3 use?

A. The row's title is used as it is (preset default or typed) on every slide; only when the user leaves the title empty is each chapter's slides titled with that chapter's reference, for example "Genesis 1:1-31"
B. Some presets always take the chapter reference in place of their default title. You name them, and they are set in `slide-types.yaml` (for example a `titleFromReference: true` setting on that row type); every other row keeps its title as in A
X. Other (please specify)

[Answer]: X. Static or default titles are never replaced by the Bible reference. On those slides the passage ends with its reference line, for example "— Ephesians 2:8-9". Only Call to Worship and Sermon Verse (sermon passage) slides put the reference in {Title}, for example "Genesis 1:1-31" (one title per chapter), and they have no reference line at the end. The rule, from the legacy app's SlideInputs.ini (https://github.com/David-Jing/AutoPPTMaker/blob/main/AutoPPTMaker/SlideInputs.ini): a slide type with a verse source but no configurable title (Call to Worship, Sermon Verse) takes the reference as its title; a slide type with a configurable title and a verse (Monthly Scripture, Bible Verse Memorization, Prayer of Confession, Offering) keeps its title and gets the reference line. Unlike the legacy app, the Offering verse is now configurable. Template correction: the Offering slide (autoppt:offering) had a static "Offering" title; it now has a {Title} placeholder, which the app fills with "Offering" through the Slides API. The updated template, exported from Google Slides, is at /Users/david/.kiro/crew/scratch/ddbb4b91/template/v3_Source_Worship_Slide_-_Regular.pptx (slide 15 is autoppt:offering, with {Title} and {Text}).

## FQ12. [Developer] The Sermon Header uses `autoppt:title-text 13` and has no date (FQ10)

Your FQ10 answer puts the Sermon Header on `autoppt:title-text 13`, with `{Title}` the sermon title, `{Text}` the speaker and no date. Approved documents say otherwise. FR4.3 says the date fills in on the Sermon Header too. U2's functional-spec.md maps `sermon-header` to `autoppt:title-text 1`. components.md `SimpleSlideLayout` lists "title, speaker and the automatic date". `autoppt:title-text 13` is also the slide that Title-only and Chinese Monthly Scripture use with an empty body. What should change?

A. Archive first, then change FR4.3, U2's slide types table (and `slide-types.yaml`) and components.md, each marked "(Changed 2026-12-08, u3-layout functional-design)": `sermon-header` uses `autoppt:title-text 13` with the sermon title in `{Title}` and the speaker in `{Text}`, and no date. Header slides (Sunday Service, Worship) keep `autoppt:title-text 1` with the title and the date. Title-only and Chinese Monthly Scripture keep `autoppt:title-text 13` with an empty `{Text}`
B. As A, but the Sermon Header gets its own template slide and tag (you add it to the template), so `autoppt:title-text 13` stays for Title-only and Chinese Monthly Scripture only
X. Other (please specify)

[Answer]: A, with corrections: Chinese Monthly Scripture uses autoppt:title-text 2, not autoppt:title-text 13. There is no Title-only slide type; remove it (slide-types.yaml in AutoPPTData still lists a title-only type on autoppt:title-text 13). After this change only sermon-header uses autoppt:title-text 13.

## FQ13. [Developer] What "respecting the Markdown" means for plain-text numbers (FQ9)

Your FQ9 answer writes every numbered list as plain-text numbers, "still respecting the Markdown the user wrote". CommonMark lets a numbered list start at any number ("3." begins at 3) and lets lists sit inside other lists. Which rules should U3 use?

A. The first number is the one the user wrote (CommonMark's start number), and the items count up from it, carrying on across slides. Bold, italic and links inside an item are kept. A list inside another list is indented one more level and numbered on its own from its own start number. Bullets keep Google's bullets at every level
B. As A, but a list inside another list is shown as plain text with a warning, like other Markdown the app cannot render (FR9.2)
X. Other (please specify)

[Answer]: A, but keep the numbers the user wrote where possible: a list written 3, 5, 7 shows as 3, 5, 7, not 3, 4, 5.

## Third follow-up questions (2026-12-08)

The updated template was read: slide 15 is `autoppt:offering` with `{Title}` and `{Text}`, slide 14 is `autoppt:title-text 13` with `{Title}` and `{Text}`, and slide 3 is `autoppt:title-text 2`. The legacy `SlideInputs.ini` could not be read: GitHub answers "Not Found" for that address (the repository may be private), so the rule below is taken from your FQ11 answer as written. Four points are still open.

## FQ14. [Developer] How the app tells Call to Worship and Sermon Passage rows apart (FQ11)

Your FQ11 answer gives Call to Worship and Sermon Passage (the legacy Sermon Verse) the chapter reference as their title, with no reference line. Today both are ordinary `bible-passage` rows that differ from Monthly Scripture or Prayer of Confession only by the title text in `presets/normal.yaml`. FR5.2 gives every Bible Passage row an optional title and a "show the reference after the passage" toggle. Which should U3 do?

A. Add a new slide type, `reference-titled-passage` (on `autoppt:title-text 2`), with no title field and no reference toggle; its slides are titled with each chapter's reference and have no reference line. `normal.yaml` uses it for the Call to Worship and Sermon Passage rows, with a row label ("Call to Worship", "Sermon Passage") shown only in the app's slide list. `bible-passage` keeps its title field and always ends with the reference line, and the toggle is removed
B. As A, but `bible-passage` keeps its "show the reference after the passage" toggle (on by default)
X. Other (please specify)

[Answer]: A

## FQ15. [Developer] The Offering title (FQ11)

Your FQ11 answer says the Offering keeps its title and the app fills `{Title}` with "Offering". FR5.12 and high-level-design.md §2.3 describe a fixed "OFFERING" heading, and the template used to show it in capitals. Which should U3 do?

A. The Offering row gets a title field with the default "Offering", which the user can change; the text is written as typed, and the template's style decides whether it shows in capitals. FR5.12, §2.3 and the slide types table are archived and changed to say so
B. The app always writes "Offering", with no title field on the row; the documents are changed to say the heading is written by the app, not fixed in the template
X. Other (please specify)

[Answer]: A

## FQ16. [Developer] Removing Title-only and moving Chinese Monthly Scripture (FQ12)

Your FQ12 answer removes the Title-only slide type and moves Chinese Monthly Scripture to `autoppt:title-text 2`. Title-only is still in FR4.1, FR4.2, US4.1 (AC4.1.1), components.md, the mockups, U2's slide types table, `slide-types.yaml` in AutoPPTData and its copy in the test files. `slide-types.yaml` in AutoPPTData is outside this project. What should be done?

A. Archive first, then remove Title-only from the documents in this project and the test copy of `slide-types.yaml`, each marked "(Changed 2026-12-08, u3-layout functional-design)". Chinese Monthly Scripture keeps its title (default 本月金句), an empty `{Text}` and its speaker-notes reminder (FR11). I write the changed `slide-types.yaml` lines for AutoPPTData into the functional design, and you change and commit that file yourself
B. As A, but I also edit `slide-types.yaml` in AutoPPTData (`/Users/david/Documents/AutoPPTData/config/slide-types.yaml`), and you commit it
X. Other (please specify)

[Answer]: A

## FQ17. [Developer] Numbers the user wrote that do not count up (FQ13)

Your FQ13 answer keeps the numbers the user wrote, so 3, 5, 7 shows as 3, 5, 7. Many people type every item as "1." and expect Markdown to count it for them (1, 2, 3). The documents also do not say what the editor's numbered-list button writes. Which should U3 do?

A. Each item shows the number written before it, as written, except that a list whose items are all the same number (for example 1, 1, 1) counts up from that number (1, 2, 3). The numbered-list button writes counting numbers (1., 2., 3.) and renumbers when items are added or moved
B. Each item always shows the number written before it, even 1, 1, 1. The numbered-list button writes counting numbers as in A
X. Other (please specify)

[Answer]: A

## Fourth follow-up question (2026-12-08)

## FQ18. [Developer] "Monthly Scripture (English)" (second summary correction)

Your list of static titles names "Monthly Scripture (English)". The row's title in `presets/normal.yaml` is "Monthly Scripture" today, and the legacy `SlideInputs.ini` has `MonthlyScriptureTitle = MONTHLY SCRIPTURE`. Your other renames (BIBLE VERSE MEMORIZATION, BIBLE VERSE MEMORIZATION (NEXT WEEK), Sermon Verse) are listed as changes, and this one is not. Which should U3 use?

A. "(English)" only tells it apart from Chinese Monthly Scripture; the title stays "Monthly Scripture" and shows as MONTHLY SCRIPTURE
B. The title becomes "Monthly Scripture (English)" in `presets/normal.yaml` and shows as MONTHLY SCRIPTURE (ENGLISH)
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

**Correction to Q1.1 (2026-12-08, summary confirmation, Request changes):** For slide types with a static or typed title (`bible-passage`: Monthly Scripture, Bible Verse Memorization, Prayer of Confession; and the Offering), the title never changes, even when the verse source spans several chapters; it is shown on every slide of the row. The reference line is appended after the verses at the end of each chapter. Only `reference-titled-passage` slides (Call to Worship, Sermon Passage) change their title per chapter ("Genesis 1:1-31", then "Genesis 2:1-25"). This replaces Q1.1's "the title is repeated only across slides of the same chapter" for the titled types.

**Second correction (2026-12-08, summary confirmation, Request changes):** (1) Titles are always all caps on every slide type: whatever goes into `{Title}` (typed or default titles, reference titles such as GENESIS 1:1-31, hymn titles, header and sermon titles, the Offering) is written in capitals by the app. Text without upper case, such as 本月金句, is unchanged. Body text, dates and speakers are not changed. The Slides API has no all-caps text style, so the app converts the text. (2) In `presets/normal.yaml`, "Bible Verse Memorization (this week)" becomes "BIBLE VERSE MEMORIZATION", "Bible Verse Memorization (next week)" becomes "BIBLE VERSE MEMORIZATION (NEXT WEEK)", and the "Sermon Passage" row label becomes "Sermon Verse"; these go into the AutoPPTData changes for you. Reference titles (changing per chapter) are only on Call to Worship and Sermon Verse; static titles, whatever the verse source, are on Monthly Scripture (English), Bible Verse Memorization, Bible Verse Memorization (Next Week), Prayer of Confession and Offering.

**Third correction (2026-12-08, after FQ18):** The row label stays "Sermon Passage"; the rename to "Sermon Verse" in the second correction is withdrawn, and the document changes that were only for the rename (FR4.1, U2's slide types and presets tables, the mockups, the wireframes) are dropped. FQ18 A: the Monthly Scripture title stays "Monthly Scripture" and shows as MONTHLY SCRIPTURE.

The legacy `SlideInputs.ini` (https://github.com/David-Jing/AutoPPTMaker/blob/main/AutoPPTMaker/SlideInputs.ini, a private repository; read from a copy David provided) was read and agrees with FQ11: Monthly Scripture, Bible Verse Memorization and Prayer of Confession have a title and a source; Call to Worship and Sermon Verse (the legacy name for the Sermon Passage row) have only a source.

**Spike S2 and the hanging indent**
- U3 builds the real hanging indent first, with a tab after the superscript verse number; S2 is then the first real Make slides run with a long passage, and you judge that PPT (Q2, FQ6 A). unit-of-work.md U3 and high-level-design.md §12 are archived and changed to say so.
- S2 passes when the first word of every verse (1-, 2- and 3-digit numbers) and every continuation line start at the same place, judged by eye in Google Slides (Q3 A). S2 also checks one numbered list (Q18).
- U3 uses only Google's hanging indent (the paragraph's indentStart and indentFirstLine, with the tab after the number) for verses, numbered lists and bullets; nothing inserts line breaks or padding for continuation lines. The app still measures word widths to estimate where each line wraps, so the paginator knows how many lines each paragraph takes and fills each slide. There is no spacing fallback: if S2 fails, it is recorded as a fail and U3's Code Generation waits for your decision. This replaces Q8 (Q50).

**Settings**
- No layout or font setting has a hidden fallback or default. Each is required only for the slide types it applies to: `verseTextStart` for passage slides; `titleMaxLength` and `titleSmallSize` for types with a `{Title}` (the sermon title never uses the small size); `referenceRightIndent` for types with a reference or source line; `verseGap` for passage types; `blockGap`, `hymnSplitFrom` and `hymnSplitTo` for the hymn type; `paragraphGap` for text-block and quote types; `safetyMargin` and `sideInset` for every type whose text is measured; `emptyRoleText` for the schedule; `lineHeight` and `widthScale` in `fonts.yaml` for every font a measured box uses. U2's fallbacks (`sideInset` 7.2, `referenceRightIndent` 18, `widthScale` 1.0, the measurement font's own line height) are removed too; the U2 code change happens in U3's Code Generation (Q38 C).
- When Make slides is pressed, before anything is made in Drive, the app checks the settings the slide types in this service need. If any is missing, it makes no slides and shows "A setting is missing from the shared library. Ask the developer." No new failure kind is added. The log names the file, the slide type and the missing key (Q38 C, Q39).
- `MakeSlidesRun` calls U3's settings check before the template copy. A missing layout or font value no longer fails the load, and `sourceIndent` is no longer read; U2's spec and contract C2 say so (Q47).
- FR13.3a gets an acceptance criterion, AC13.2.3 under US13.2, owned by U3 and mapped in the story map; the BR8.4 traceability row cites FR13.3a (Q48).
- The hymn split range becomes two settings, `hymnSplitFrom: 0.4` and `hymnSplitTo: 0.8`, required for the hymn type (Q40 A).
- Hymn blocks and text paragraphs get their own gaps: `blockGap` (required for the hymn type) and `paragraphGap` (required for the text-block and quote types, including the gap above the Spiritual Wisdom source line), each added with today's `verseGap` value, 12; `verseGap` stays for passages only (Q41 A).
- The space after a verse number, list number or bullet stays "one normal space" in the rule; it follows each box's font and size, so it is not a hidden number (Q42 A).
- Neither the file order of a hymn with no arrangement (the hymn's own data, FR6.6) nor a paragraph's line spacing from the template (Google's rule) is a setting (Q44).

**`verseTextStart`**
- A new required `layout.yaml` value (Changed 2026-12-12, u3-layout functional-design: was "optional", Q38 C), measured from the inside of the box padding, written as the paragraph indent unchanged (Q4 A), one value for every passage slide type (Q5 A).
- The app first scans all the verses of the row; the text start for every verse of that row is max(widest raised verse number plus one normal space, `verseTextStart`). `verseTextStart` is required for passage slides, with no fallback; 0 gives the measured width alone (Q6 B, FQ7 X, Q38 C).
- The second part of a verse split across slides keeps the same indent (Q7 A).

**Passages**
- V1, V2, V4 to V7 as written; each piece of the passage field and each new chapter starts a new slide (Q1 B).
- Slide types with a static or typed title (`bible-passage` and the Offering) show the same title on every slide of the row, even when the verse source spans several chapters; it is never replaced by the reference. The reference line is appended after the verses at the end of each chapter (Q1.1 as corrected at this summary).
- Only `reference-titled-passage` slides (Call to Worship, Sermon Passage) change their title per chapter ("GENESIS 1:1-31", then "GENESIS 2:1-25") (Q1.1 as corrected, FQ11).
- New slide type `reference-titled-passage` on `autoppt:title-text 2`, used by `normal.yaml` for Call to Worship and Sermon Passage, with a row label shown only in the app's slide list, no title field and no reference toggle. Each chapter's slides are titled with that chapter's reference, chapter:first-last verse with a hyphen for a continuous range ("GENESIS 1:1-31", "GENESIS 1:30-31", chapter:verse for one verse), and have no reference line (FQ1, FQ2 B, FQ11 X, FQ14 A, Q20).
- Every title and reference line gives the full chapter and verses: "Psalm 1" gives "Psalm 1:1-6", with the book name U2 already uses. A piece that is not one continuous range keeps ESV's own reference ("John 3:16, 18"), and its verses can share a slide (Q19, Q21).
- A piece that crosses chapters with a gap in one of them ("Genesis 1:30-2:3, 5") gives each chapter its own slides and reference; the chapter with the gap uses the list form, "Genesis 2:1-3, 5" (Q26).
- Reference lines use an en dash between verse numbers ("—Genesis 1:30–31", "—John 3:16–18"); titles use a hyphen ("GENESIS 1:1-31") (Q27).
- Each verse carries its chapter, taken from the ESV verse id (BBCCCVVV), and `Passage` carries ESV's parsed ranges; a piece is continuous when ESV parsed it as one range, so no verse the ESV omits makes it look gapped; this holds for every omitted verse, not only Matthew 18:11. The developer verified that the ESV omits Matthew 18:11 and that a request for "Matthew 18:11" returns 18:10 and 18:12. This is a change to the U2-owned model, archived and marked.
- A request whose verses the ESV all omits (for example "Matthew 18:11") stops its row with "The ESV leaves out 'Matthew 18:11'. Choose another verse.", and no PPT is made until it is fixed. The app knows because no verse ESV returns lies inside the range it parsed. FR5.10 is changed to say so (Q36 A). "Matthew 18" gives "—Matthew 18:1–35"; "Genesis 1:30-2:3, 5" gives "—Genesis 1:30–31" and "—Genesis 2:1–3, 5" (Q28).
- The row label stays "Sermon Passage" (third correction).
- The Monthly Scripture title stays "Monthly Scripture" and shows as MONTHLY SCRIPTURE (FQ18 A).
- `bible-passage` (Monthly Scripture, Bible Verse Memorization, Prayer of Confession) keeps its title field, and each chapter always ends with its reference line ("—Genesis 1:30–31"); the "show the reference after the passage" toggle is removed (FQ14 A).
- The Offering row gets a title field with the default "Offering", written as typed into the template's new `{Title}` placeholder on the 15th slide, slide 14 counting from 0 (`autoppt:offering`), on every slide of the row, in capitals as every title is (see Titles); each chapter ends with its reference line (FQ11, FQ15 A, second correction).

**Titles**
- Every title is at most 2 lines. This replaces Q17 and Q25 (Q30).
- The limit is `titleMaxLength`, a value per slide type in `slide-types.yaml`, set by the developer so the widest capitals fit on 2 lines at the small size in that type's `{Title}` box; the hymn counter is not counted (Q32 A).
- `titleMaxLength` is required on every slide type that has a `{Title}` (Q37).
- The editors (U4, and the hymn editor and New hymn in U5) stop the user typing past the limit. At layout, a title that still does not fit on 2 lines (a library hymn, a reference title) is cut at the last whole word that fits, with "…", and the row is still made (Q33 A).
- A title that does not fit on one line is written on 2 lines at `titleSmallSize`, one value in points in `layout.yaml` for every `{Title}` box (renamed from `hymnTitleSmallSize`); it is required, with no fallback (Q38 C). Its first value is 80% of the template's `{Title}` font size, rounded down to a whole point, which U3's Code Generation reads from the template and writes into the AutoPPTData notes for you to add (Q43 C). The small size never shows on a 1-line title (Q30, Q34 A).
- Only hymns move `{Text}` for a 2-line title; other slide types never do (Q30).
- When a hymn title is cut with "…", the cut is made in the title text and the counter always follows it ("LONG TITLE… (2/5)"); the measuring includes " (9/9)" (Q45).
- The hymn slide's `{Title}` box must be top-anchored, so a second line grows downward; Check template (U6) confirms it. The developer checked the template: it is anchored top left (Q46).
- The Sermon Header's sermon title has a limit of 120 characters and is written at the template size on as many lines as it needs, never at the small size; nothing else on the slide moves (Q35 A).
- Every title on every slide type is written in capitals by the app: typed and default titles, reference titles, hymn titles with their "(n/N)", header titles, sermon titles and the Offering. The Slides API has no all-caps style, so the app converts the text itself (locale-independent upper case), and the paginator and the long hymn title check measure the converted text. Text without upper case, such as 本月金句, is unchanged. Body text, dates and speakers are not changed. The editor keeps the title as typed (second correction).

**Balancing**
- The 2-line target is a heuristic (Q1.2). Rule: fill the slides in order with the fewest slides, then move whole verses, blocks or sentences from the fuller slide to the emptier one while that narrows the difference. Tests check the fewest slides, no overflow, and that no single move would narrow the difference further. FR5.7's testable rule is changed to match (FQ3 B).

**Hymns**
- H1 to H3, H5, H6 as written; a line is split only when it is too wide for the box, at punctuation between `hymnSplitFrom` and `hymnSplitTo` of its length; blocks on one slide are separated by `blockGap` (Q9 A, Q40 A, Q41 A).
- No repeat collapse and no merging of short blocks; each block is shown as written, in arrangement order (Q1.3, Q10 X). FR6.3, H4, the §7.2 rows (`LyricsCleaner`) and components.md `HymnLayout` are archived and changed (FQ4 A).
- The title's size and lines are decided once, before layout, by measuring it with the counter "(9/9)"; the slides are then laid out once. A title that does not fit on one line is written on 2 lines at `titleSmallSize`, and the top of `{Text}` moves down by one title line, at the size the title is written in, while its bottom stays put. A hymn of 10 or more slides may run slightly wider than measured (Q11 A, FQ8 A, Q22, Q30).
- Each run picks backgrounds again at random (Q16 A).

**Text blocks**
- Overflow continues at a sentence boundary from Java's English `BreakIterator`, otherwise at a word (Q13 B).
- Every numbered list (supplications, and CommonMark numbered lists in announcements, catechism and quotes) is written as plain-text numbers with a hanging indent, carrying on across slides; bold, italic and links are kept; a nested numbered or bulleted list starts its indent at its parent item's text start and is numbered from its own start; a numbered item's hanging indent is the width of the widest number in that list plus one normal space, and the tab stop sits at that point, the same rule as verses; bullets keep Google's bullets, and U3 writes each bullet item's indent itself after the bullets are created: the bullet glyph's width plus one normal space, per nesting level. T2 and §7.1 are archived and changed (Q12 A, FQ9 B, FQ13 A, Q18, Q24, Q29).
- Each item shows the number written before it (3, 5, 7 stays 3, 5, 7), except a list whose items are all the same number counts up from it (1, 1, 1 gives 1, 2, 3). The editor's numbered-list button writes counting numbers and renumbers when items are added or moved (FQ17 A).
- The Spiritual Wisdom source line is aligned to the right, kept `referenceRightIndent` from the right edge (Q1.4, Q14 A). U3 does not read `sourceIndent` and it is removed from components.md (FQ5 A); AutoPPTData's `layout.yaml` keeps it until every user runs a U3 build, because U2's code fails to load `layout.yaml` without it (Q23).

**Simple slides and dates**
- Sunday Service and Worship headers use `autoppt:title-text 1`: `{Title}` the title, `{Text}` the date (Q15, FQ10 X).
- The Sermon Header uses `autoppt:title-text 13`: `{Title}` the sermon title, `{Text}` the speaker, no date. FR4.3, U2's slide types table, `slide-types.yaml` and components.md are archived and changed; it is the only type on `autoppt:title-text 13` (FQ10 X, FQ12 A).
- Chinese Monthly Scripture moves to `autoppt:title-text 2`, keeping its title (default 本月金句), an empty `{Text}` and its speaker-notes reminder (FQ12, FQ16 A).
- Title-only is removed from the documents in this project and the test copy of `slide-types.yaml`, archived first; the changed `slide-types.yaml` lines for AutoPPTData are written into the functional design for you to apply and commit (FQ16 A).
- The AutoPPTData changes written into the functional design for you to apply and commit also cover `presets/normal.yaml`: the titles BIBLE VERSE MEMORIZATION and BIBLE VERSE MEMORIZATION (NEXT WEEK), and the Call to Worship and Sermon Passage rows moved to `reference-titled-passage` with those labels. The test copy of `normal.yaml` in this project is changed to match, archived first (second correction).
- The AutoPPTData notes list every setting now required, with the value to add, to be added before the first U3 build: `sideInset: 7.2` and `verseTextStart: 0` (missing today), `titleSmallSize` (80% of the template's `{Title}` size, rounded down, filled in by U3's Code Generation), `blockGap: 12`, `paragraphGap: 12`, `hymnSplitFrom: 0.4`, `hymnSplitTo: 0.8`, and `titleMaxLength` on every type with a `{Title}` (120 for sermon-header). `verseGap`, `safetyMargin`, `referenceRightIndent` (36), `emptyRoleText` ("N/A") and both fonts' `lineHeight` and `widthScale` are already present (Q38 C).
- Dates, the schedule, static slides, odd text and no network as in Q1 items 5 to 8.
- The other review-02 findings are fixed as the reviewer asked: FR5.3 and AC5.2.1 say the reference line is built from the canonical reference; the story map counts U3 19 and its US5.2 note names AC5.2.1; the spec's change list names the §7.2 row and F6; the design document's F6 line keeps `sourceIndent`, V6 and FR5.9 use the en dash, and the proposed comment says "—Psalm 23:1–6"; the Sources line says the 15th slide, slide 14 counting from 0 (Q31).
- The other review-03 findings are fixed as the reviewer asked: the stale wording in the spec's assumptions and in VerseStart, the PassagePiece `continuous` wording, the spec's rules summary rows, the new settings listed evenly upstream (components.md, AC6.1.2, the design document's F6 line), the spec's change list, and the duplicate Genesis line (Q49).

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct

## Q17. [Developer] A hymn title too long even for two lines (review-01 R-02)

The first version treated a hymn title that does not fit on two lines as a slide that cannot be measured, which would stop the whole PPT. What should happen?

X. Other (please specify)

[Answer]: X. A hymn title too long even for two lines wraps to a third line, and {Text} is shortened from the top by the same amount (top moves down, bottom stays). It never stops the PPT.

## Q18. [Developer] Numbered lists and spike S2 (review-01 R-03)

Numbered lists use the same tab and hanging indent that S2 tests, but S2 and its fallback covered only verses, and the list indents were an assumption. What should U3 do?

X. Other (please specify)

[Answer]: X. S2 also checks one numbered list. If the tab fails, numbered lists use the same measured-spacing fallback as verses (normal and superscript spaces). The nesting rule is accepted: a nested numbered or bulleted list starts its indent at its parent item's text start, and a numbered item's hanging indent is the width of the widest number in that list plus one tab.

## Q19. [Developer] References that are not one continuous range (review-01 R-04)

References were built from the first and last verse, so "John 3:16, 18" would have shown as "John 3:16–18". How should such a piece be referenced?

X. Other (please specify)

[Answer]: X. A piece that is not one continuous range keeps ESV's own reference, for example "John 3:16, 18" stays "John 3:16, 18" (verses 16 and 18 can share a slide). A continuous range is written "John 3:16-18". The "GENESIS 1:1-31" chapter:first-last form applies only to continuous ranges.

## Q20. [Developer] How the reference-titled passage type is stored (review-01, first assumption)

The first version assumed the layout kind and editor `reference-passage`, with the row label in the preset's existing `title` field. Is that right?

X. Other (please specify)

[Answer]: X. Accepted as written. FQ14 stands: Call to Worship and Sermon Passage use reference-titled-passage (layout kind and editor reference-passage), with no editable title, because the title is defined by the verse source. The row label goes in the preset's existing title: field, so the preset format does not change. Offering and the static-title bible-passage rows keep their editable titles as already decided.

## Q21. [Developer] The book name and form of a reference (review-01, third assumption)

The first version assumed the book name is the one U2's reference line already uses. How should titles and reference lines be written?

X. Other (please specify)

[Answer]: X. Every title and reference line always gives the full chapter and verses, as ESV returns them. Entering "Psalm 1" gives "Psalm 1:1-6" (book name as U2 already uses it).

## Q22. [Developer] Measuring the hymn counter (review-01 R-01 and the fifth assumption)

The hymn counter depends on the slide count, which a wrapped title can change. How should the title be measured?

X. Other (please specify)

[Answer]: X. Do not measure twice. Decide the hymn title's size and wrapping first, measuring it with the counter as "(9/9)", then lay out the slides once. A hymn of 10 or more slides may run slightly wider than measured; accepted as a rare edge case.

## Q23. [Developer] When `sourceIndent` leaves AutoPPTData (review-01 R-08)

The U2 build fails to load `layout.yaml` without `sourceIndent`. When should it be removed?

X. Other (please specify)

[Answer]: X. AutoPPTData's layout.yaml keeps sourceIndent until every user runs a U3 build, because U2's code fails to load layout.yaml without it. U3 ignores it. Record this in the AutoPPTData change notes for David.

## Q24. [Developer] How wide a numbered item's hanging indent is (open point after review-01)

Q18 says a numbered item hangs at the width of the widest number in its list plus one tab, but not how many points "one tab" is. How wide is the indent?

X. Other (please specify)

[Answer]: X. Same rule as verses. The indent is the width of the widest number in the list plus one normal space, and the tab stop sits at that point.

## Q25. [Developer] A hymn title longer than three lines (open point after review-01)

Q17 settles a third line. What does a title that needs more than three lines do?

X. Other (please specify)

[Answer]: X. A hymn title longer than three lines keeps wrapping by the same rule ({Text} top moves down one title line per extra line) and never stops the PPT.

## Q26. [Developer] A piece that crosses chapters and has a gap in one of them (open point after review-01)

Q19 settles a piece within one chapter and a continuous run. What is the reference for a piece such as "Genesis 1:30-2:3, 5"?

X. Other (please specify)

[Answer]: X. Each chapter gets its own slides and reference as usual; the chapter with the gap uses the list form, "Genesis 2:1-3, 5".

## Q27. [Developer] En dash or hyphen in reference lines (open point after review-01)

Q19 writes a continuous range "John 3:16-18" with a hyphen, while FR5.9 uses an en dash in reference lines. Which is it?

X. Other (please specify)

[Answer]: X. Reference lines keep the en dash ("—Genesis 1:30–31", "—John 3:16–18"); titles keep the hyphen ("GENESIS 1:1-31"). The hyphen in the R-04 answer was keyboard typing.

## Q28. [Developer] Where chapter numbers and continuity come from (review-02, first Major finding)

BR2.7 needs each chapter's number and whether a piece is continuous, but U2's `Verse` has no chapter and `Passage` does not carry ESV's `parsed` ranges. Where do they come from?

X. Other (please specify)

[Answer]: X. Take the reviewer's fix. Add the chapter to U2's `Verse`, taken from the ESV verse id (BBCCCVVV), and pass ESV's `parsed` ranges on in `Passage`. A piece is continuous when ESV parsed it as one range, so an ESV-omitted verse (for example Matthew 18:11) does not make "Matthew 18" look gapped. Record this as a change to the U2-owned model (archive first, mark it). Add "Matthew 18" and "Genesis 1:30-2:3, 5" to the corner sweep with their expected references.

## Q29. [Developer] Bullet indents (review-02, second Major finding)

Google sets a bulleted paragraph's indent itself, and the design never states the values the paginator and the nesting rule need. What indent does a bullet item get?

X. Other (please specify)

[Answer]: X. U3 writes each bullet paragraph's indents itself (indentStart and indentFirstLine, after createParagraphBullets), by the same rule as numbers: the bullet glyph's width plus one normal space, per nesting level. BR5.3 states what indent a bullet item has.

## Q30. [Developer] The title rule (review-02, findings on BR4.5 and a very long hymn title)

Review-02 found that BR4.5 leaves the line height, the `{Title}` anchoring and a title that leaves no room for a lyric line open. What is the rule for titles?

X. Other (please specify)

[Answer]: X. This replaces Q25 and the Q17 answer that a title "wraps to as many lines as it needs". Every title (anything written into {Title}) is at most 2 lines; there is a character/length limit on titles so they cannot exceed that. Exception: the Sermon Header's sermon title gets a generous limit, and its wrapping does not matter. A smaller font size is used only when the title wraps to 2 lines, so viewers never see the small size on a 1-line title; this applies to all titles, not only hymns. Only hymns have the {Text} shifting: when a hymn title is on 2 lines, the top of {Text} moves down by one title line (at the size the title is written in) and its bottom stays put. Other slide types never move {Text}. Any detail this leaves unsettled is asked as a numbered question with options.

## Q31. [Developer] The other review-02 findings

Review-02 also found wording gaps: FR5.3 and AC5.2.1 (canonical reference), the story-map count and US5.2 note, the spec's change list, the F6 `sourceIndent` line and en dash examples, and the Sources slide number. What should be done?

X. Other (please specify)

[Answer]: X. Fix them as the reviewer asked. U3 does lay out AC5.2.1, so name it in the US5.2 note.

## Q32. [Developer] How the title limit is set

Q30 limits every title to 2 lines with a character/length limit, but not its value or how it is counted. Which should U3 use?

A. A character limit per slide type in `slide-types.yaml` (a new optional `titleMaxLength` on each type), set by the developer so the widest capitals fit on 2 lines at the small size in that type's `{Title}` box; the hymn counter " (n/N)" is not counted. (Recommended: the editors can count characters as the user types, and each title box can have its own value.)
B. One character limit for every title in `layout.yaml` (for example `titleMaxLength: 40`), the hymn counter not counted
C. No character count: the limit is "fits on 2 lines at the small size", measured with the measurement font, and the editor measures as the user types
X. Other (please specify)

[Answer]: A

## Q33. [Developer] Where the title limit is enforced, and what happens to a title that is over it anyway

A typed title can be stopped in the editor, but some titles are not typed in the service: hymn titles come from the shared library (some from the migration), and reference titles come from ESV ("1 CORINTHIANS 11:23-29"). What should happen?

A. The editors (U4, and the hymn editor and New hymn in U5) stop the user typing past the limit. At layout, a title that still does not fit on 2 lines (a library hymn, a reference title) is written on 2 lines and cut at the last whole word that fits, with "…" at the end, and the row is still made. (Recommended: the PPT is never stopped for a title, as Q17 decided.)
B. The editors stop the user typing past the limit. At layout, a title that still does not fit stops the row with a Problem that names it: "The title 'X' is too long for its slide. Shorten it to N characters."
C. The editors only warn ("This title is longer than N characters") and never stop typing; at layout, as A
X. Other (please specify)

[Answer]: A

## Q34. [Developer] The small title size setting

`hymnTitleSmallSize` was a hymn-only value. Q30 uses a small size for every 2-line title. How is it set?

A. Rename it to `titleSmallSize` in `layout.yaml`, one value in points for every `{Title}` box; when it is left out, a 2-line title keeps the template size. (Recommended: one value is simple and the title boxes share one style today.)
B. One value per slide type in `slide-types.yaml` (`titleSmallSize`), so boxes of different template sizes each get their own; left out means the template size
C. A fraction of the template size in `layout.yaml` (for example `titleSmallScale: 0.8`), applied to every `{Title}` box; left out means 1.0
X. Other (please specify)

[Answer]: A

## Q35. [Developer] The Sermon Header's sermon title

Q30 gives the sermon title a generous limit and says its wrapping does not matter. What is the limit, and is the small size used?

A. 120 characters; written at the template size on as many lines as it needs, never at the small size, and nothing else on the slide moves. (Recommended: the slide has only the title and the speaker, so a long title has room.)
B. 120 characters; written at the small size when it wraps to 2 or more lines, as other titles are
C. 200 characters; as A
X. Other (please specify)

[Answer]: A

## Q36. [Developer] A request whose only verse the ESV omits

The developer tested ESV: it omits Matthew 18:11, and a request for "Matthew 18:11" returns Matthew 18:10 and 18:12. Other parts of the Bible have omitted verses too (for example Acts 8:37). The documents cover a reference ESV cannot find (FR5.10), but not a request whose verses are all omitted, where ESV returns the neighbours instead. What should the app do?

A. The row shows a Problem with a plain reason, as FR5.10 does for a reference not found: "The ESV leaves out 'Matthew 18:11'. Choose another verse." No PPT is made until it is fixed (the all-or-nothing rule). The app knows by comparing the verse ids ESV returns with the range it parsed: no returned verse lies inside the parsed range. (Recommended: the operator asked for a verse that is not there, and showing its neighbours would put the wrong text on the slide without saying so.)
B. The app shows the neighbours ESV returned, with their own reference ("—Matthew 18:10, 12"), and the row shows a warning but is still made
C. The app shows the neighbours ESV returned with no warning
X. Other (please specify)

[Answer]: A

## Q37. [Developer] A slide type with no `titleMaxLength`

Q32 A makes `titleMaxLength` an optional value on each slide type in `slide-types.yaml`, but does not say what happens when a type leaves it out. Which should U3 use?

A. No limit in the editor; at layout the title is still kept to 2 lines by the Q33 A rule (cut at the last whole word that fits, with "…"). (Recommended: a new type works before the developer sets a value, and no title can ever take 3 lines.)
B. A default of 40 characters for every type that leaves it out
C. Check template reports a title-bearing slide type with no `titleMaxLength`, and the editor has no limit until it is set
X. Other (please specify)

[Answer]: X. Output an error to the user if there's any missing config value (I will leave the exact message to you to decide), do not generate a slide until every expected config is present. So `titleMaxLength` is required on every slide type that has a {Title}; when it is missing, Make slides makes no slides and shows an error. Reuse the message U2 already shows when a shared-library configuration file is missing a value or is invalid (no new failure kind). The log names the file, slide type and key. The UI shows no technical terms.

## Q38. [Developer] U3's optional layout values

Your Q37 answer asks for an error whenever a config value is missing. `titleMaxLength` is now required. `layout.yaml` also has optional values that fall back when left out. U3 adds two:

- `verseTextStart`: left out, every verse starts at the widest raised verse number in the row plus one normal space (Q6 B, FQ7 X).
- `titleSmallSize`: left out, a 2-line title keeps the template size (Q34 A).

U2 already has three optional values that U3 also reads:

- `referenceRightIndent`: left out, 18 pt (FR5.9).
- `sideInset`: left out, 7.2 pt (S1).
- `emptyRoleText`: left out, "N/A" (FR10.3).

Should these become required (missing gives the same error and no slides), or stay optional with their fallbacks?

A. All five stay optional with their fallbacks; only `titleMaxLength` is required. (Recommended: each fallback is a stated value, so nothing is guessed, and the U2 build and today's AutoPPTData files keep working without changes.)
B. U3's two (`verseTextStart`, `titleSmallSize`) become required; U2's three stay optional
C. All five become required
X. Other (please specify)

[Answer]: C, with the developer's rule: "I want every relevant config for a slide to be exposed and be present (e.g., if a slide doesn't have verses and verseTextStart is not relevant, verseTextStart should not be a required config). I don't want hidden configs." No setting has a hidden fallback or default. A setting is required only for the slide types it applies to (verseTextStart only for passage slide types; titleSmallSize and titleMaxLength only for types with a {Title}; referenceRightIndent for types with a reference or source line; sideInset and emptyRoleText where they are used). At Make slides, before anything is made in Drive, the app checks the settings the slide types in this service need; if any is missing it makes no slides and shows the error of Q39. Every "left out means ..." fallback is removed from the documents, U2's included. The AutoPPTData notes list every setting now required, with the value to add (the old fallback value, for example referenceRightIndent 18, sideInset 7.2, emptyRoleText "N/A"), to be added before the first U3 build. The U2 code change happens in U3's Code Generation.

## Q39. [Developer] The message for a missing setting

Q37 reused U2's update-required message, which sends the developer looking for a new app version. What should the person see?

X. Other (please specify)

[Answer]: X. Use a new message: "A setting is missing from the shared library. Ask the developer." No new failure kind. The log names the file, the slide type and the missing key.

## Q40. [Developer] The hymn line split range (hidden value)

FR6.2 splits a lyric line too wide for the box at punctuation between 40% and 80% of its length. The 40% and 80% are fixed in the rules, not in a setting. Should they be settings?

A. Two settings in `layout.yaml`, `hymnSplitFrom: 0.4` and `hymnSplitTo: 0.8`, required for the hymn slide type, with those values added to AutoPPTData. (Recommended: they decide what every long hymn line looks like, and your rule is that nothing that shapes a slide is hidden.)
B. Keep 40% and 80% as fixed parts of the FR6.2 rule
X. Other (please specify)

[Answer]: A

## Q41. [Developer] The gap between hymn blocks and between text paragraphs (hidden value)

The design uses `verseGap`, the gap between verses, also as the gap between hymn blocks and between paragraphs in announcements, supplications, catechism and quotes. So one setting quietly controls four kinds of slide. Should each have its own?

A. Two new settings in `layout.yaml`: `blockGap` (required for the hymn type) and `paragraphGap` (required for the text-block and quote types), each added to AutoPPTData with today's `verseGap` value, 12; `verseGap` stays for passages only. (Recommended: each gap is exposed for the slides it applies to, and today's look does not change.)
B. Keep one `verseGap` for all four, and say so in its comment
X. Other (please specify)

[Answer]: A

## Q42. [Developer] The space after a verse number, list number or bullet (hidden value)

Q6, Q24 and Q29 set the text start at the widest number or bullet plus "one normal space". The width of that space comes from the font, not from a setting. Should the gap be a setting?

A. Keep "one normal space" as part of the rule; it follows the font and size of each box, so it is not a hidden number. (Recommended: it is your own rule from Q24 and Q29, and `verseTextStart` already lets you widen the verse start.)
B. A setting in `layout.yaml`, `numberGap` in points, required for passage, text-block and quote types, used in place of the normal space
X. Other (please specify)

[Answer]: A

## Q43. [Developer] The value of `titleSmallSize` to add to AutoPPTData

Every other setting now required has its old fallback as the value to add. `titleSmallSize` had none: when it was left out, a 2-line title kept its box's template size, which differs by box. The first U3 build makes no slides until it is set. What value goes in?

A. The template's current `{Title}` font size, which U3's Code Generation reads from the template and writes into the AutoPPTData notes for you to add, so 2-line titles look as they do today until you choose a smaller size. (Recommended: nothing changes on the slides until you decide.)
B. You give the value now
C. 80% of the template's `{Title}` font size, rounded down to a whole point, written into the notes in the same way
X. Other (please specify)

[Answer]: C

## Q44. [Developer] Two behaviours that look like fallbacks

Two things still behave like fallbacks: a hymn with no `arrangement` shows its blocks in file order (FR6.6), and a paragraph's line spacing comes from the template, 100 when unset (Google's rule). Are they settings?

X. Other (please specify)

[Answer]: X. Agreed, neither is a setting: the file order is the hymn's own data (FR6.6), and the line spacing is Google's rule read from the template.

## Q45. [Developer] The hymn counter when a title is cut (review-03)

When a hymn title is cut with "…", where does the counter " (n/N)" go?

X. Other (please specify)

[Answer]: X. The cut is made in the title text, and the hymn counter always follows the "…" ("LONG TITLE… (2/5)"); measuring includes " (9/9)".

## Q46. [Developer] How the hymn slide's title box is anchored (review-03)

The 2-line hymn title moves the top of {Text} down by one line, which assumes the {Title} box grows downward. How is it anchored?

X. Other (please specify)

[Answer]: X. The developer checked the template: the hymn slide's {Title} box is anchored top left. The hymn slide's {Title} must be top-anchored, and Check template (U6) confirms it.

## Q47. [Developer] Who runs the settings check, and U2's loading (review-03)

Contract C2 has no row for the missing-setting message, U2's loading still fails on a missing value, and no component is named for the check. What should be done?

X. Other (please specify)

[Answer]: X. MakeSlidesRun calls U3's settings check before the template copy; add the C2 row; in U2's spec (archive and mark first) say a missing layout or font value no longer fails the load, sourceIndent is no longer read, and MakeSlidesRun runs the check.

## Q48. [Developer] A story for FR13.3a (review-03)

FR13.3a has no acceptance criterion, and the BR8.4 traceability row is out of date. What should be done?

X. Other (please specify)

[Answer]: X. Add an acceptance criterion for FR13.3a under US13, owned by U3, map it in the story map, and fix the BR8.4 traceability row (FR13.3a, not FR13.4a).

## Q49. [Developer] The other review-03 findings

X. Other (please specify)

[Answer]: X. Fix findings 1, 2, 3, 6 and 7 and the duplicate Genesis line as the reviewer asked.

## Q50. [Developer] Google's hanging indent only (changes the Q8 answer)

The developer tested Google Slides' own hanging indent (Format > Indentation > Special > Hanging), and it works. How is the indent made, and what if S2 fails?

X. Other (please specify)

[Answer]: X. U3 uses only Google's hanging indent (paragraph indentStart and indentFirstLine, with the tab after the number as already designed) for verses, numbered lists and bullets. Remove the measured-spacing fallback (normal and superscript spaces) everywhere it appears. If S2 fails, it is recorded as a fail and U3's Code Generation waits for the developer's decision. Nothing inserts manual line breaks or padding for continuation lines. The app still measures word widths to estimate where each line wraps, so the paginator knows how many lines each paragraph takes and fills each slide with the right number of lines (this stays as designed).
