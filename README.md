<h1><img src="docs/logo.svg" width="36" alt="" align="top"> PixelPaper</h1>

Photographs and documents on one table. An Android app for people who photograph pages: no account, no cloud, no
internet permission.

[![Release](https://img.shields.io/github/v/release/krishnapilato/pixelpaper?label=Release&logo=github&style=flat-square&labelColor=1a1b20&color=2b4678&logoColor=adc6ff)](https://github.com/krishnapilato/pixelpaper/releases/latest)
[![Checks](https://img.shields.io/github/actions/workflow/status/krishnapilato/pixelpaper/android.yml?branch=main&label=Checks&logo=githubactions&style=flat-square&labelColor=1a1b20&logoColor=adc6ff)](https://github.com/krishnapilato/pixelpaper/actions)
![Android](https://img.shields.io/badge/Android-15%2B-2b4678?style=flat-square&labelColor=1a1b20&logo=android&logoColor=adc6ff)
![Kotlin](https://img.shields.io/badge/dynamic/toml?url=https%3A%2F%2Fraw.githubusercontent.com%2Fkrishnapilato%2Fpixelpaper%2Fmain%2Fgradle%2Flibs.versions.toml&query=%24.versions.kotlin&label=Kotlin&logo=kotlin&style=flat-square&labelColor=1a1b20&color=2b4678&logoColor=adc6ff)
![Compose BOM](https://img.shields.io/badge/dynamic/toml?url=https%3A%2F%2Fraw.githubusercontent.com%2Fkrishnapilato%2Fpixelpaper%2Fmain%2Fgradle%2Flibs.versions.toml&query=%24.versions.composeBom&label=Compose%20BOM&logo=jetpackcompose&style=flat-square&labelColor=1a1b20&color=2b4678&logoColor=adc6ff)
![Material](https://img.shields.io/badge/Material-3%20Expressive-2b4678?style=flat-square&labelColor=1a1b20&logo=materialdesign&logoColor=adc6ff)
![Gradle](https://img.shields.io/badge/dynamic/regex?url=https%3A%2F%2Fraw.githubusercontent.com%2Fkrishnapilato%2Fpixelpaper%2Fmain%2Fgradle%2Fwrapper%2Fgradle-wrapper.properties&search=gradle-%28%5B0-9.%5D%2B%29-bin&replace=%241&label=Gradle&logo=gradle&style=flat-square&labelColor=1a1b20&color=2b4678&logoColor=adc6ff)
![AGP](https://img.shields.io/badge/dynamic/toml?url=https%3A%2F%2Fraw.githubusercontent.com%2Fkrishnapilato%2Fpixelpaper%2Fmain%2Fgradle%2Flibs.versions.toml&query=%24.versions.agp&label=AGP&logo=androidstudio&style=flat-square&labelColor=1a1b20&color=2b4678&logoColor=adc6ff)
![Permission](https://img.shields.io/badge/Permission-camera%20only-2b4678?style=flat-square&labelColor=1a1b20&logo=letsencrypt&logoColor=adc6ff)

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

**[Download the app](https://github.com/krishnapilato/pixelpaper/releases/latest)** or **[the demo](https://github.com/krishnapilato/pixelpaper/releases/latest/download/PixelPaper-demo.apk)**, with
sample sheets on the table. See the [web page](https://krishnapilato.github.io/pixelpaper/). Why things are the way they are:
[DECISIONS.md](DECISIONS.md).

| Where | What |
| --- | --- |
| `app/` | The app |
| `benchmark/` | Macrobenchmarks and the baseline profile |
| `site/` | The web page |
| `web/` | The guide of the app on Google Play today |

## How it is built

```mermaid
flowchart TD
    UI["Screens (Compose)"] -- "asks" --> VM["View models"]
    VM -- "state" --> UI
    VM -- "asks" --> L["Library: the one source of truth"]
    L -- "flows and pages" --> VM
    L --> DB[("Room: what lies on the table")]
    L --> F["FileStore: originals, never written over"]
    VM -- "long jobs" --> W["Work: one at a time"]
    W --> I["Importer"]
    W --> E["Exporter"]
    I --> L
    E --> H["Handover: the system sheet"]
```

State goes up, requests go down, and every piece of state has one owner. Nothing is copied, so nothing has to be kept in
step.

### A large library stays light

```mermaid
flowchart LR
    DB[("100 000 rows")] -- "60 at a time, 300 kept" --> P["Paging"]
    P --> G["Lazy grid: only what is on screen"]
    O["Original, 50 MP"] -- "once" --> T["Preview on disk, 384 px"]
    T --> M["Memory cache, 20% of the heap"]
    M --> G
```

### An edit is a recipe

```mermaid
flowchart LR
    O["Original, never written over"] --> S
    R["Recipe: crop, light, marks"] --> S["One GPU program"]
    S --> V["Screen"]
    S --> T["Previews"]
    S --> F["The copy that leaves"]
```

### A PDF is a list until it is handed over

```mermaid
flowchart LR
    S["Pick sheets in order"] --> A["A list of files: instant, no copies"]
    A --> X{"Does the page change pixels?"}
    X -- "no" --> J["JPEG bytes copied as they are"]
    X -- "yes" --> R["Redrawn, one page at a time"]
    J --> PDF["Streamed PDF"]
    R --> PDF
```

## Build

```sh
./gradlew :app:assembleDebug       # to develop
./gradlew :app:assemblePreview     # release code, installed next to the real app
./gradlew :app:assembleDemo        # the same, with sample sheets on the table
./gradlew check spotlessCheck      # tests, lint, budgets, format
./gradlew :app:generateBaselineProfile :benchmark:connectedBenchmarkReleaseAndroidTest
```

## What fails the build

Any compiler warning, any lint warning, anything unused, any file out of format, and any budget:

| Budget | Limit |
| --- | --- |
| Release APK | 6 MB, today 5.8 |
| Permissions | camera |
| Components open to other apps | the launcher, and the profile installer guarded by `DUMP` |
| PDF of 30 photographs of 8 MB | 4 s |
| Preview cache | 96 MB on disk, 20% of the heap in memory |
| Space always left free | 128 MB |
