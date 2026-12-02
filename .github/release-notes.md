Photographs and documents on one table. The first PixelPaper written for Android alone.

<p>
  <img src="https://raw.githubusercontent.com/krishnapilato/pixelpaper/v{{VERSION}}/docs/screenshots/table.webp" width="200" alt="The table, with photographs and documents together">
  <img src="https://raw.githubusercontent.com/krishnapilato/pixelpaper/v{{VERSION}}/docs/screenshots/gather.webp" width="200" alt="Picking sheets in order">
  <img src="https://raw.githubusercontent.com/krishnapilato/pixelpaper/v{{VERSION}}/docs/screenshots/paper.webp" width="200" alt="A page made clean and white">
  <img src="https://raw.githubusercontent.com/krishnapilato/pixelpaper/v{{VERSION}}/docs/screenshots/storage.webp" width="200" alt="Free up space">
</p>

## What is in it

- **One table.** Photographs and documents lie together. Hold one, drag across the others, and they become a PDF.
- **An editor that never writes over the original.** Crop, perspective, light, color, clean paper, pen, highlighter, text,
  shapes and redaction. Undo reaches all the way back.
- **A camera for reading rooms.** Exposure and white balance stay locked, the flash never fires, the folio counts itself.
- **PDFs at original quality.** The bytes of a JPEG go into the file as they are.
- **Trash for 30 days, and a page to free up space.**

## Privacy

The only permission is the camera. There is no internet permission, so nothing leaves the phone until you share it.

## Download

| File | What it is |
| --- | --- |
| `PixelPaper-{{VERSION}}.apk` | The app |
| `PixelPaper-demo.apk` | The same app with sample sheets already on the table. It installs next to the other one |
| `SHA256SUMS.txt` | Checksums |

Android 16 or later, 64-bit. Android warns about every app that does not come from a store: allow your browser to install it,
and take the permission back afterwards. To check where a file was built: `gh attestation verify <file> -R krishnapilato/pixelpaper`.

## Not there yet

Finding the edges of a page by itself, and the index of a whole folder. Text recognition is left out on purpose: it would
triple the size of the app.
