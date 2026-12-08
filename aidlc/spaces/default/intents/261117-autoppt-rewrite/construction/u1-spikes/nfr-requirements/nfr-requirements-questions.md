# NFR Requirements Questions: u1-spikes

Unit U1 (kind `spec`) has no app code and ships nothing; it is the record of spikes S1 to S3. Only five of the eighteen non-functional requirements apply to it, and your documents already settle all five. Confirm them, or say which need changing.

## Q1. What your documents already answer

1. **No secrets in the record (NFR9).** The spike record and its evidence hold no key, token or other setup-file secret; evidence names a checklist line, a commit or your answer, never a value from `secrets.json` or the setup file. Source: requirements.md NFR9, and project.md "NEVER write keys, tokens or other setup-file secrets to logs or support details".
2. **Only Google receives data (NFR10).** S1 and S3 ran through the U2 app against the real Google Slides, Drive and sign-in services with your own account; no other service received data, and S2 (run later in U3) follows the same rule. Source: requirements.md NFR10. (Corrected by Q2 below.)
3. **One template font (NFR15).** S1 keeps Century Gothic, measured with the bundled TeX Gyre Adventor; the Google Fonts fallback is not used. Source: requirements.md NFR15, and the U1 functional spec, S1.
4. **Free services only (NFR16).** The spikes needed only a personal Google account, Slides, Drive and the free OAuth client; S3 passed without branding links, so no paid domain is needed. Source: requirements.md NFR16, and the U1 functional spec, S3.
5. **"PPT" or "slides", never "deck" (NFR18).** Source: requirements.md NFR18, and project.md "ALWAYS call the generated output PPT or slides, never deck".
6. **The other thirteen do not apply to U1.** Speed, start-up and size (NFR1 to NFR3), operating systems (NFR4), ease of use, slide quality and legacy retirement (NFR5 to NFR7), keyboard and contrast (NFR8), reliability of typed work (NFR11), data compatibility (NFR12), testing and code style (NFR13, NFR14) and release safety (NFR17) are properties of the app's code or release, and U1 has no code and is not released. Source: unit-of-work.md U1, "No app code" and "Deployment model: none".
7. **How the spikes were run (tech stack).** S1 and S3 ran in the U2 app (`./gradlew :app:run`), S1's values were tuned with `-PdevConfigDir=../AutoPPTData/config` and committed in AutoPPTData, and the padding was measured in Google Slides' Format options. U1 adds no language, library or tool. Source: `docs/layout-calibration.md`, and your answer on the padding.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- No secrets in the spike record or its evidence (NFR9.1).
- The spikes sent data only to the services the U2 app is allowed to use: Google, the shared library on GitHub, the ESV service and the update check, and to no other service (NFR10.1, as corrected in Q2). The check is that S1 and S3 ran in the U2 app unchanged, whose network use U2's own NFR10.1 already bounds. S2's network use falls under U3's own coverage of NFR10.
- One template font: `fonts.yaml` maps only Century Gothic and Century Gothic Bold, each to its TeX Gyre Adventor measurement font, and the Google Fonts fallback is not used (NFR15.1).
- Free services only: a personal Google account with Slides, Drive and the OAuth client, the shared library on GitHub and the ESV service, all free, and no paid domain, because S3 passed without branding links. The check is that every service the spikes used is free (NFR16.1).
- "PPT" or "slides", never "deck": the check searches the spike results (`functional-spec.md`, `rules.md`, `entities.md`) and ignores lines that quote the rule itself, as inception NFR18 does (NFR18.1).
- The other thirteen (NFR1 to NFR8, NFR11 to NFR14, NFR17) do not apply, because U1 has no code and is not released; each is recorded as N/A with its reason.
- Tech stack: the spikes ran in the U2 app, S1's values were tuned with `-PdevConfigDir` and committed in AutoPPTData, the padding was measured in Google Slides, and U1 adds no language, library or tool.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct

## Q2. [Developer] Correction to Q1 item 2: which services the spikes sent data to

The review found that Q1 item 2 is wrong. S1 and S3 ran in the U2 app, which also uses the shared library on GitHub, the ESV service (the passage text on S1's slides comes from it) and the update check, all of which inception NFR10 allows. Which statement should U1 record?

A. The spikes sent data only to the services the U2 app is allowed to use: Google, the shared library on GitHub, the ESV service and the update check, and to no other service
B. Keep Q1 item 2 as it is: only Google received data
X. Other (please specify)

[Answer]: A
