# Decisions

Short, dated by commit, and only the ones that could have gone the other way.

**One table.** Photographs and documents lie in one paged grid. A document wears a band with its name, so it is told
apart at a glance; chips show one kind alone.

**A document is a list.** Gathering photographs writes rows, not files. A file belongs to every row that points to it and
is deleted with the last one. The price: every deletion counts references, in one transaction.

**Originals are never written over.** Every change is a recipe on the row, applied when drawing and when exporting. Rotation alone never recompresses: the PDF page carries it.

**The editor.** Google publishes the engines, not an editor: strokes are androidx.ink, pixels are AGSL, controls are Material. Only
the stroke, brush and rendering parts of ink are used; its authoring part brings Fragment and Espresso along. The recipe is
one text per row and marks are a file named after their content, so a grid reads neither drawings nor pixels it does not
show. Screen, previews and exports run the same GPU program, a strip at a time, bounded by the memory that is free.

**A PDF opens as pages, on request.** Its pages become pictures in a new document that can be edited and reordered; the
PDF itself stays as it came. Kept sealed by default, because its text can be selected and pictures lose that.

**Redaction removes pixels from copies, not from the original.** The black box is drawn into the new file, which carries no
metadata. The original stays on the phone, because originals are never written over; the editor says so.

**Phones only.** The release APK carries arm64 libraries: the app is for 64-bit phones and tablets.

**Own PDF writer.** Two hundred lines that stream JPEG bytes as they are. A library would decode, hold pages in memory,
or both. HEIC, PNG, WebP, CMYK, mirrored and recoloured pages are redrawn at up to 8192 px, JPEG quality 98.

**State.** Four owners: Room for what exists, the saved state handle for what was typed and chosen, snapshot state for what
is picked, DataStore for preferences. Selection is outside the list so that picking one tile reads no row. Long jobs run
one at a time in the scope of the app; messages and deliveries are state that is consumed, not events that can be lost.

**Four seconds.** Making a PDF shows the loading indicator for four seconds, whatever it takes, by request. It comes before
the work when the work is instant, so that cancelling leaves nothing behind.

**No dependency injection framework.** The graph is one class of twelve lines.

**Room 3 on the framework SQLite.** No bundled engine, so no native code of ours and a smaller APK. Version 5 reads the
database of the Flutter app (version 4) and turns it into one table; folder names stay on the items, where search finds
them.

**Coil without network, plus our own previews.** Coil decodes and caches in memory. Previews are made by us because its disk
cache does not keep resized local files.

**Sealed.** No network permission, an empty trust store, cleartext off, no backup to the cloud, intents must match a declared
filter, memory tagging on, one exported activity. `checkBudgets` reads the merged manifest and fails if a library changes
any of it. What can still leave: what the user shares, saves or prints through the system.

**Free space is measured, not reserved by the system.** `getAllocatableBytes` already holds back a margin: with ours on top
the app refused to work on a phone with 350 MB free.

**Lint exceptions.** Three checks about newer dependencies are off, because an old commit must keep building. Two Compose rules
are off in `lint.xml`: view models are forwarded only inside a screen, so each part reads its own state as low as it can;
lists come from flows and are compared by identity. Two compiler warnings are off because only Room's generated code
has them.

**No text recognition.** Left out for good, because of its weight: ML Kit adds an 11 MB native library per architecture and does not
list Greek; Tesseract needs 14 to 25 MB of language files. The app stays under 6 MB.

**Not there yet.** Finding the edges of a page, and a generated baseline profile.

**Android 16 and up.** Built for Android 17 (compiled against 37.2, targets 37), installable from Android 16, as the web page
promises: the strictest settings of the manifest, such as `intentMatchingFlags`, exist only from 16. Lint's `NewApi` check
keeps newer calls out. Shown running on Android 16 and 17.
