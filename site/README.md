# The PixelPaper page

One table where sheets are picked up, gathered, put in order, adjusted and handed
over. English, dark, one fixed banner, no navigation and no footer. It is published at
<https://krishnapilato.github.io/pixelpaper/>; the guide of the app that is on Google Play today is beside it, in `/guide/`.

## Run

    npm ci
    npm run dev        # http://localhost:4321
    npm run build      # checks types, then writes dist/
    npm run ci         # types, lint, format, unused code, build, size budgets, browser tests

On GitHub Pages the site lives in a folder: `SITE_BASE=/pixelpaper npm run build`.

## What is real, and what is not

| Real                                                                     | Drawn                                                                                             |
| ------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------- |
| The PDF: the JPEG bytes are copied in, a rotation is only an instruction | The sheets: a program draws them (`scripts/sheets.html`), none is a photograph of a real document |
| The folder: PDF, originals, index.csv, SHA-256 checksums                 | The camera scene: your camera is never used                                                       |
| The order, the recipe of each page, the time shown                       | The camera values: the app locks exposure and white balance, it does not show numbers             |

## Where things are

| File                    | Does one thing                                                                       |
| ----------------------- | ------------------------------------------------------------------------------------ |
| `src/pages/index.astro` | The words, scene by scene                                                            |
| `src/styles/app.css`    | Material 3 dark scheme from the app's seed (#4C8DFF), Roboto Flex, expressive shapes |
| `src/table/main.ts`     | What the hands do; scrolling chooses the scene                                       |
| `src/table/layout.ts`   | Where each sheet belongs (numbers only)                                              |
| `src/table/sheet.ts`    | A sheet of paper: bending, springs, its shadow                                       |
| `src/table/stage.ts`    | The table, the lamp, the band; draws only while something moves                      |
| `src/table/pdf.ts`      | Writes the PDF and the ZIP                                                           |
| `src/table/sound.ts`    | Paper sounds, computed                                                               |

Reduced motion, keyboard and screen readers are supported; without WebGL the words stand on their own.

## Before publishing

Validate every promise under "What you can hold me to" against the app, and write the app's own privacy policy.
