# Google Play listing

Everything the Play Console asks for, ready to paste. The images in this folder are rebuilt by two scripts, which use
the browser of the site's tests (`cd site && npm ci && npx playwright install chromium` once):

    node docs/store/store-art.mjs                  # icon and feature graphic
    node docs/store/store-shots.mjs [folder]       # screenshots; default docs/screenshots

| Asset | File | Play's rule |
| --- | --- | --- |
| App icon | `icon-512.png` | 512 × 512 PNG, square: Play rounds the corners |
| Feature graphic | `feature-1024x500.png` | 1024 × 500 |
| Phone screenshots | `screenshots/01…07` | 1080 × 2160, long side at most twice the short one |

The screenshots come from 480 px captures and look soft when enlarged: before the public launch, take them again on a
phone (full resolution) and run `store-shots.mjs` on that folder (file names: table, gather, crop, paper, draw,
document, storage).

## Store listing, English (default)

**App name** (30): `PixelPaper`

**Short description** (80):

> Every page you photograph, on one table. PDFs at original quality, offline.

**Full description** (4000):

> PixelPaper is for people who photograph pages: in archives, libraries and reading rooms, or at a desk at home.
>
> ONE TABLE
> Photographs and documents lie together. Hold one, drag across the others in the order you want, and they become a
> document. Reordering moves a line, not a file.
>
> ORIGINALS ARE NEVER WRITTEN OVER
> Crop, straighten, correct perspective, light and color, clean the paper, write with pen and highlighter, add text and
> shapes, redact names. Every change is a recipe kept beside the photograph: undo reaches all the way back.
>
> PDFS AT ORIGINAL QUALITY
> A photograph that has not changed goes into the PDF byte for byte, without being compressed again. A hundred pages
> never sit in memory at once.
>
> A CAMERA FOR READING ROOMS
> Exposure and white balance stay locked from one folio to the next, and the flash never fires.
>
> PRIVATE BY DESIGN
> No account, no cloud, no ads, nothing measured. The only permission is the camera, and the app has no internet
> permission: nothing leaves your phone until you share it. A redacted name is removed from every copy you share or
> save; the original on your phone keeps it.
>
> Android 16 or later.

## Scheda in italiano

**Nome dell'app** (30): `PixelPaper`

**Descrizione breve** (80):

> Ogni pagina fotografata, su un solo tavolo. PDF in qualità originale, offline.

**Descrizione completa** (4000):

> PixelPaper è per chi fotografa pagine: in archivi, biblioteche e sale studio, o alla scrivania di casa.
>
> UN SOLO TAVOLO
> Fotografie e documenti stanno insieme. Tieni premuta una foto, passa sulle altre nell'ordine che vuoi e diventano un
> documento. Riordinare sposta una riga, non un file.
>
> GLI ORIGINALI NON VENGONO MAI SOVRASCRITTI
> Ritaglia, raddrizza, correggi prospettiva, luce e colore, pulisci la carta, scrivi con penna ed evidenziatore,
> aggiungi testo e forme, oscura i nomi. Ogni modifica è una ricetta conservata accanto alla foto: l'annulla arriva fino
> all'inizio.
>
> PDF ALLA QUALITÀ ORIGINALE
> Una foto non modificata entra nel PDF byte per byte, senza essere compressa di nuovo. Cento pagine non stanno mai in
> memoria tutte insieme.
>
> UNA FOTOCAMERA PER LE SALE STUDIO
> Esposizione e bilanciamento del bianco restano bloccati da un foglio all'altro, e il flash non scatta mai.
>
> PRIVATA PER COSTRUZIONE
> Nessun account, nessun cloud, nessuna pubblicità, nulla misurato. L'unico permesso è la fotocamera e l'app non ha il
> permesso di accedere a internet: nulla lascia il telefono finché non lo condividi tu. Un nome oscurato viene tolto da
> ogni copia che condividi o salvi; l'originale sul telefono lo conserva.
>
> Android 16 o successivo.

## Release notes (500)

**en-US**

> PixelPaper, written again for Android alone. One table for photographs and documents, an editor that never writes
> over an original, PDFs at original quality and a camera for reading rooms. Your library from the previous version
> comes along.

**it-IT**

> PixelPaper, riscritta da capo solo per Android. Un tavolo per foto e documenti, un editor che non sovrascrive mai
> l'originale, PDF alla qualità originale e una fotocamera per le sale studio. La tua libreria della versione
> precedente viene con te.

## Data safety

| Question | Answer |
| --- | --- |
| Does your app collect or share any of the required user data types? | **No** |
| Is all of the user data collected by your app encrypted in transit? | Not asked once the answer above is No |
| Do you provide a way for users to request that their data is deleted? | Not asked: nothing is collected |

Why "No" holds: the app has no internet permission (`checkBudgets` fails the build if a library brings it), so nothing
is sent anywhere. Photographs stay in the app's private storage, out of cloud backup; sharing goes through the system
share sheet, which Play does not count as collection.

## App content

| Section | Answer |
| --- | --- |
| Privacy policy | `https://krishnapilato.github.io/pixelpaper/privacy/` |
| Ads | No ads |
| App access | All functionality is available without special access |
| Target audience | 18 and over (adults who photograph documents) |
| Content rating | Utility; no violence, user interaction or data sharing |
| Government app, financial features, health | No |

## Before uploading the bundle

- `minSdk = 36` in `app/build.gradle.kts`, and the two warnings about it removed from `README.md` and `DECISIONS.md`.
- The upload key's SHA-256 in Play Console (App integrity) must be
  `c11cb3a1f593441aff203f0c14aebfcd8f9b7d2c337dccf0754c4ae59339bb94`, the key in the repository secrets.
- `versionCode` higher than every version ever uploaded, testing tracks included.
