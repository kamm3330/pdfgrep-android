# pdfgrep for Android 1.1 (Android 8 and newer)

[Deutsch](README.md) · **English**

Searches all PDFs in a folder and its subfolders for a text – ignoring upper/lower case (`--ignore-case`), without internet access.

**Download:** `pdfgrep.apk` from [Releases](https://github.com/kamm3330/pdfgrep-android/releases). The user interface is in German.

## Usage
1. On first start allow "Access to all files" and choose a folder – it is remembered.
2. Enter the text and tap "Suchen" (search). Matching PDFs appear at once with number of hits, pages and an excerpt.
   Every search is saved; `▼` next to the search field shows the list, tapping an entry searches again.
3. Tap a PDF: it opens at the first hit, all hits are highlighted. `‹` `›` jumps from hit to hit,
   zoom with two fingers or a double tap.
4. `↗` at the top right (or a long press in the list) opens the PDF in another installed app.

## Good to know
- Also finds text across line breaks and hyphenation. The text is taken literally, no regular expressions.
- The first search reads every PDF and keeps its text in the app's private cache; later searches are much faster.
- Not searchable: pure scans (no OCR), password-protected PDFs and damaged files – the app lists them.

## Building
`./build.sh` (no Gradle, Android SDK with build-tools 35 and platform 35). The signing key is not part of the repository;
if it is missing, the script creates one. An APK you built yourself therefore cannot be installed over the one from the releases.

## Licence
MIT, see `LICENSE`. Contains [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) 2.0.27.0 (Apache License 2.0,
see `LICENSE-PdfBox-Android.txt`). An independent app that contains no code of the command line program
[pdfgrep](https://pdfgrep.org).
