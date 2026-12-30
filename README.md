# pdfgrep für Android 1.1 (Android 8 und neuer)

**Deutsch** · [English](README.en.md)

Durchsucht alle PDFs eines Ordners samt Unterordnern nach einem Text – ohne Groß-/Kleinschreibung (`--ignore-case`),
ohne Internetzugriff.

**Download:** `pdfgrep.apk` unter [Releases](https://github.com/kamm3330/pdfgrep-android/releases)

## Bedienung
1. Beim ersten Start „Zugriff auf alle Dateien“ erlauben und einen Ordner wählen – er wird gemerkt.
2. Suchtext eingeben, „Suchen“. Gefundene PDFs erscheinen sofort mit Trefferzahl, Seiten und Textausschnitt.
   Jede Suche wird gespeichert; `▼` neben dem Suchfeld zeigt die Liste, Antippen sucht erneut.
3. PDF antippen: Es öffnet sich beim ersten Treffer, alle Treffer sind markiert. `‹` `›` springt von Treffer zu Treffer,
   Zoom mit zwei Fingern oder Doppeltippen.
4. `↗` oben rechts (oder langes Drücken in der Liste) öffnet das PDF in einer anderen installierten App.

## Gut zu wissen
- Findet auch Text über Zeilenumbrüche und Silbentrennung hinweg. Der Suchtext gilt wörtlich, keine regulären Ausdrücke.
- Die erste Suche liest jedes PDF und merkt sich den Text im privaten Cache der App; weitere Suchen sind dadurch viel schneller.
- Nicht durchsuchbar sind reine Scans (kein OCR), PDFs mit Passwort und defekte Dateien – die App listet sie auf.

## Bauen
`./build.sh` (ohne Gradle, Android SDK mit build-tools 35 und platform 35). Der Signaturschlüssel liegt nicht im Repository;
fehlt er, erzeugt das Skript einen eigenen. Eine selbst gebaute APK lässt sich deshalb nicht über die aus den Releases installieren.

## Lizenz
MIT, siehe `LICENSE`. Enthält [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) 2.0.27.0 (Apache-Lizenz 2.0,
siehe `LICENSE-PdfBox-Android.txt`). Eigenständige App, enthält keinen Code des Kommandozeilenprogramms
[pdfgrep](https://pdfgrep.org).
