<h1><img src="docs/logo.svg" width="36" alt="" align="top"> PixelPaper</h1>

Every page you photograph, on one table. An Android app for people who photograph pages: no account, no cloud, no
internet permission.

[![Release](https://img.shields.io/github/v/release/krishnapilato/pixelpaper?label=Release&logo=github&style=flat-square&labelColor=1a1b20&color=2b4678&logoColor=adc6ff)](https://github.com/krishnapilato/pixelpaper/releases/latest)
[![Checks](https://img.shields.io/github/actions/workflow/status/krishnapilato/pixelpaper/android.yml?branch=main&label=Checks&logo=githubactions&style=flat-square&labelColor=1a1b20&logoColor=adc6ff)](https://github.com/krishnapilato/pixelpaper/actions)
![Android](https://img.shields.io/badge/Android-16%2B-2b4678?style=flat-square&labelColor=1a1b20&logo=android&logoColor=adc6ff)

<p>
  <img src="docs/screenshots/table.webp" width="190" alt="The table, with photographs and documents together">
  <img src="docs/screenshots/gather.webp" width="190" alt="Picking sheets in order">
  <img src="docs/screenshots/crop.webp" width="190" alt="Cropping a page">
  <img src="docs/screenshots/paper.webp" width="190" alt="A page made clean and white">
</p>
<p>
  <img src="docs/screenshots/draw.webp" width="190" alt="Pen, highlighter and redaction">
  <img src="docs/screenshots/document.webp" width="190" alt="The pages of a document">
  <img src="docs/screenshots/storage.webp" width="190" alt="Free up space">
  <img src="docs/screenshots/settings.webp" width="190" alt="Settings">
</p>

**[Try it on the web](https://krishnapilato.github.io/pixelpaper/)** ·
**[Download the app](https://github.com/krishnapilato/pixelpaper/releases/latest)** ·
**[Download the demo](https://github.com/krishnapilato/pixelpaper/releases/latest/download/PixelPaper-demo.apk)**, with
sample sheets already on the table. On Google Play it arrives in closed testing in the coming days.

Designed on paper and written by [Khova Krishna Pilato](https://www.linkedin.com/in/khovakrishnapilato/). Why things are
the way they are: [DECISIONS.md](DECISIONS.md).

## What you can hold me to

- **Originals are never written over.** Cropped, turned or brightened, the file you shot is still there.
- **No internet permission.** No account, no cloud, nothing measured.
- **One permission: the camera.** To lock the exposure and keep the flash off.
- **What you hide does not leave.** A redacted name is removed from every copy you share or save; the original keeps
  it.

## How it works

- **One table.** Photographs and documents lie in one paged grid; a document wears a band with its name.
- **A document is a list.** Gathering sheets writes rows, not files: instant, and nothing is copied.
- **An edit is a recipe.** Crop, light and marks are kept beside the original and drawn by one GPU program, on screen
  and in every copy that leaves.
- **A PDF is written when it is handed over:**

```mermaid
flowchart LR
    A["A list of photographs"] --> X{"Does the page change pixels?"}
    X -- "no" --> J["JPEG bytes copied as they are"]
    X -- "yes" --> R["Redrawn once, one page at a time"]
    J --> PDF["Streamed PDF"]
    R --> PDF
```

## Measured

The demo has a stress test (Settings, Demo): 20 photographs of 50 megapixels come in, get their previews, four are
cropped, lightened and cleaned, and all twenty become a PDF, through the same code as the app. Run on an **emulator** (Android 17, 4 GB of RAM, the GPU of a desktop), not yet on a phone:

| | |
| --- | --- |
| Photographs | 20 × 50 MP, 454 MB |
| PDF | 20 pages, 423 MB |
| Whole test | 21 s |
| PDF pages copied as they are | 66–96 ms each (16 pages: 1–1.5 s) |
| PDF pages redrawn at full size, because they were edited | 2.1 s each (4 pages: 8 s; one run since the change, 9 s before) |
| Peak memory of the app | 350 MB of 3.9 GB (before: 419–621 MB) |
| Peak Java heap | 7–8 MB of 192 MB |
| Scrolling the table | 6 % late frames, 17 ms at the median (Android's own Settings: 3 %, 17 ms) |
| Errors, OutOfMemoryError | none |

The first run made Android close 25 background processes while the edited pages were being drawn; the next four, on
the same emulator after it had settled, none. An edited page used to take 9 s: the page is now drawn by the GPU in one pass instead of eight strips, and the colour
of the paper is read from a small decoding of the file instead of the whole photograph.

## Build

```sh
./gradlew :app:assembleDebug       # to develop
./gradlew :app:assemblePreview     # release code, installed next to the real app
./gradlew :app:assembleDemo        # the same, with sample sheets on the table
./gradlew check spotlessCheck      # tests, lint, budgets, format
```

Any compiler warning, any lint warning, anything unused, any file out of format and any budget fails the build:

| Budget | Limit |
| --- | --- |
| Release APK | 6 MB, today 5.8 |
| Permissions | the camera |
| Components open to other apps | the launcher, and the profile installer guarded by `DUMP` |
| PDF of 30 photographs of 8 MB | 4 s |
| Preview cache | 96 MB on disk, 20% of the heap in memory |
| Space always left free | 128 MB |

| Where | What |
| --- | --- |
| `app/` | The app |
| `benchmark/` | Macrobenchmarks and the baseline profile |
| `site/` | The web page, with its own [README](site/README.md) |
| `web/` | The guide published at `/guide/` |

## License

Proprietary: all rights reserved. The code is here to be read, not reused; see [LICENSE](LICENSE). Third-party
libraries and fonts keep their own licences.
