# Toolx

**[Toolx – Free online PDF and image tools](https://toolx.live/)** is the official website for browser-based PDF merging, splitting, compression, image conversion and resizing. Toolx also provides a separate offline Android app.

An offline Android image and PDF utility suite for Android 7–16 (API 24–36). Built with Kotlin, Jetpack Compose and Android graphics APIs.

## Build and install

Open the repository in Android Studio Meerkat Feature Drop or newer. Install Android SDK Platform 36 and Build Tools 35.0.0. Select JDK 17 for Gradle. Sync, select the app configuration and run on a device. From a terminal:

```sh
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew connectedDebugAndroidTest
```

On Windows use gradlew.bat. The Android workflow publishes the debug APK under the run's Artifacts and runs device tests on API 24, 29 and 36. Debug APK signing keys can differ across CI builds. If Android rejects an update due to the signing key, uninstall the prior debug build and reconnect the export folder after installing.

## Export folder

Use Save to choose a destination in Android’s system picker, or Share to send a result directly.

In Settings choose Save location, then select Internal storage → Toolex using Android’s system picker. Create that directory in the picker if this is the first export. Android 7–10 also permit selecting the primary volume root, in which case Toolex creates the directory on the first save. Android 11–16 require selecting the subfolder. The app verifies the Android external-storage provider and document ID. Other folders and SD cards are rejected. An unavailable picker or denied grant leaves the preview available for retry.

Files are ordinary documents in shared storage, survive uninstall, and can be opened by compatible file managers. Reinstalling requires granting access to the existing folder again. Android’s external-storage provider assigns unique names on collision. Only the new incomplete document is removed if a write fails. No all-files permission is requested, so the Google Play all-files-access exception is unnecessary.

## Tools

- **Image to PDF** imports multiple images, allows page ordering and removal, and supports A4, A5, Letter or original size (96 pixels per inch), orientation, margins in points, fit/fill and JPEG quality. Preview any generated page before saving, opening or sharing the PDF.
- **PDF Compressor** recompresses eligible embedded images with three quality levels and preserves text and vector content. Masked, transparent, or very large embedded images may be skipped. The reported output size is measured and the original file is returned when rewriting does not reduce its size.
- **PDF utilities** merge documents in the displayed order, extract a contiguous page range, export one page as JPG or all pages as a ZIP of JPGs, and encrypt a PDF with an open password. Password-protected input PDFs need to be unlocked before processing.
- **Image Editor** supports draggable crop handles, quarter-turn rotation, horizontal flip, tonal adjustments, filters, captions, undo and redo. **Image Resize** accepts pixels or percentages and supports an aspect ratio lock. **Image Converter** exports JPG or PNG.
- **Output** is encoded in the background after edits settle. The byte count, preview and export use the same encoded temporary file. JPG supports quality control and flattens transparency on white. PNG uses lossless encoding. Processing can downsample large sources and caps output at 8192 pixels per side and up to 8 megapixels depending on available memory. Output dimensions are shown before saving.
- **Settings** stores appearance, PDF and JPG defaults, image format and the folder permission locally. Input and export data stay on the device. The app requests no internet access. Active editing sessions are held in memory; exported files and preferences persist.

The editor sample is [Sunrise alpenglow on Denali](https://commons.wikimedia.org/wiki/File:Sunrise_alpenglow_on_Denali_(2d132bc3-1dd8-b71c-070a-c85787da1af2).jpg), photographed by Tim Rains for the U.S. National Park Service. The photo is in the U.S. public domain.
