# Tonight: from 1.0.0 to closed testing

In order. One commit per step, every check green before the next one (`./gradlew check spotlessCheck`), nothing
released the same evening.

## 1. Kotlin 2.5.0

- [ ] `kotlin = "2.5.0"` in `gradle/libs.versions.toml`; the Compose compiler plugin follows it.
- [ ] `languageVersion = KotlinVersion.KOTLIN_2_5` in `build.gradle.kts` (today it is pinned to 2.4).
- [ ] KSP (Room): check that 2.3.14, or a newer one, supports Kotlin 2.5. It is the piece most likely to break.
- [ ] Spotless and ktlint 1.8.0 read the code without complaints.
- [ ] Gradle 9.9.3 is newer than the range Kotlin 2.5.0 is tested with (8.14–9.8.1): deprecation warnings are errors
      here. If they appear, wait for 2.5.10 / 2.5.20 rather than lowering the severity.
- [ ] Type inference changed (`EliminateSecondKindIncorporation`): run the full tests, not only the compiler.
- [ ] Fix whatever the unused return value checker (now on by default) finds.
- [ ] Only stable features, no opt-ins. Name-based destructuring `(val title, val pages) = document` where it reads
      better. Before using guard conditions in `when`, non-local `break`/`continue`, explicit backing fields or
      context parameters, check their status on "Kotlin language features and proposals".
- [ ] A separate commit for the readability changes, file by file, after the plain upgrade.

## 2. Android 16 and up

- [ ] `minSdk = 36` in `app/build.gradle.kts` and `benchmark/build.gradle.kts`.
- [ ] Remove the two warnings about `minSdk` from `README.md` and `DECISIONS.md`.
- [ ] Remove every `Build.VERSION.SDK_INT` check made useless by 36 (lint `ObsoleteSdkInt` lists them).

## 3. Nothing lost, nothing stuck

- [ ] **Editor draft**: if Android kills the app during an edit, unsaved changes are lost today (only the table has a
      saved state). Keep the recipe being edited in the saved state, or as a draft row, every time a finger lifts.
      Test: edit, `adb shell am kill`, reopen.
- [ ] **Shutter**: it stays busy until the shot is written. Give `store()` a time limit, so a camera that closes
      without answering cannot leave it stuck. Only here: decoding fails, it does not hang.

Do not: `RGB_565` thumbnails (bands on old paper, tiny saving at 384 px), `inBitmap` (an old `BitmapFactory` technique;
`ImageDecoder` and Coil already handle it), time limits on every decode (false errors on slow phones).

## 4. Android 16 APIs worth having

Check each against the official documentation and on real phones: some depend on the camera.

- [ ] Camera2 color correction by **color temperature and tint** (CCT): lock white at a value, such as 4300 K.
- [ ] **Hybrid auto-exposure** with ISO or exposure-time priority: low ISO, the rest automatic.
- [ ] **Progress-centric notifications** for long exports and for the stress test.
- [ ] **Embedded photo picker** for the long-press import, still without storage permissions.
- [ ] **Advanced Protection Mode**: know whether the phone is in it, and say so.
- [ ] Predictive back animations: the callback is already on; check that every screen looks right.

## 5. The demo is the stress test

`PixelPaper-demo.apk` opens with the sample sheets, as today, and adds **Stress test** in Settings.

- [ ] Two levels, with time and space shown before starting:
  - **Light** (default): about 40 photographs of 12 MP and a PDF of 50 pages; about 200 MB, a few minutes.
  - **Archive**: 300 photographs of 50 MP and a PDF of 150 pages; about 3 GB, 10–25 minutes; suggest charging.
- [ ] It does what a scholar does after three hours in a reading room: import, scroll the grid fast, edit a few
      pages, gather 150 sheets, write the PDF. **Same code as the real app**, no shortcuts.
- [ ] Respects the free-space reserve, can be cancelled at any time and cleans up after itself ("1.2 GB freed").
- [ ] **Saves every finished phase** and resumes after a kill or a reboot ("Resume from page 121" or "Delete the
      test files"). A stop is a result: it says where and why.
- [ ] While it runs:
  - the table fills with the sheets as they are imported, with the app's own animations;
  - a list of phases that tick off ("Writing page 96 of 150");
  - live memory used against the phone's limit, a line that should stay flat;
  - time left from the measured speed, steady, never going back;
  - the Material 3 Expressive wavy progress indicator;
  - a progress notification, so the screen can be locked; a quiet sound and vibration at the end.
- [ ] At the end, a card to share: phone and Android version, photographs and pages, peak memory against available,
      total time, dropped frames, errors. Then everything the test made is deleted.
- [ ] Measure it on a real phone and write the numbers in `README.md` (model, Android version, peak memory, time).
      Precise claims, not "it always works".
- [ ] Update the web page only once the test exists ("The demo has a stress test: run it on your phone").

## 6. Google Play

- [ ] Workflow step that builds `:app:bundleRelease` signed with the `ANDROID_KEYSTORE_*` secrets and uploads it as a
      workflow artifact.
- [ ] Play Console, App integrity: the upload key SHA-256 must be
      `c11cb3a1f593441aff203f0c14aebfcd8f9b7d2c337dccf0754c4ae59339bb94`.
- [ ] Play Console, Latest releases and bundles: `versionCode` 26120101 must be higher than every version ever uploaded.
- [ ] Decide `versionName`: `1.0.0` after `3.2.0` works, `4.0.0` reads as an update.
- [ ] Open source licences screen in Settings (AndroidX and the other Apache libraries ask for their notices).
- [ ] Internal testing first: on a phone with 3.2.0 from Play and some documents, update from Play and check that
      photographs, documents and folders all came along. Then promote to closed testing.
- [ ] Store listing from [`docs/store`](store/README.md); retake the screenshots on a phone at full resolution and run
      `node docs/store/store-shots.mjs <folder>` on them before the public launch.
