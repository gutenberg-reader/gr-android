# Gutenberg Reader

<p align="center">
  <img src="docs/screenshots/splash.png" width="260" alt="Startup screen: the book icon on brown, with 'Gutenberg Reader is made by Readers for Readers. Always Free and Open Source.'">
</p>

An Android e-book reader for EPUB files. Open books from the device, or search
[Project Gutenberg](https://www.gutenberg.org/): picking a result downloads its EPUB into
the app and opens it. Everything is read locally after that, offline.

Kotlin · Jetpack Compose · Material 3 · minSdk 26 (Android 8.0) · targetSdk 36

## How it looks

| 1. Your library | 2. Find a book | 3. Read it |
|:---:|:---:|:---:|
| <img src="docs/screenshots/library.png" width="250" alt="Library: a grid of book covers with favourites and reading progress"> | <img src="docs/screenshots/gutenberg.png" width="250" alt="Project Gutenberg tab: most popular books, the downloaded ones ticked"> | <img src="docs/screenshots/reader.png" width="250" alt="Reader: Pride and Prejudice in the Sepia theme with serif text"> |
| Books you've imported or downloaded, most recently read first. Hearts mark favourites; the bar under each cover is your progress. The top-right button switches to a compact list. | Browse Project Gutenberg's most popular books or search by title, author or subject. Tap one to download it and open it. ✓ means it's already in your library. | Tap the middle for the controls, the edges to turn pages. The bottom bar shows how far you are; ☰ is the table of contents. |
| **4. Make it yours** | **5. About this book** | **Startup** |
| <img src="docs/screenshots/appearance.png" width="250" alt="Text and theme sheet: page layout, text size, Light/Sepia/Dark theme, font"> | <img src="docs/screenshots/details.png" width="250" alt="About this book: The Gambler with translator, release date, summary and the gutenberg.org details"> | <img src="docs/screenshots/splash.png" width="250" alt="Startup screen"> |
| The text-and-theme button opens page layout (scroll or pages), text size, Light/Sepia/Dark themes and the font. Changes apply instantly. | For Gutenberg books, ⋮ → *About this book* shows everything the book's gutenberg.org page lists: summary, author, translator, release date, subjects… Saved, so it works offline. | Shown for a few seconds at launch; tap to skip. |

**On a tablet: two pages side by side**, in landscape or in portrait. Swipe to slide the page
with your finger, or tap the left or right edge to turn it instantly.

<p align="center">
  <img src="docs/screenshots/tablet-two-pages.png" width="620" alt="Tablet in landscape: Frankenstein shown as two pages side by side">
  &nbsp;
  <img src="docs/screenshots/tablet-portrait-two-pages.png" width="248" alt="Tablet in portrait, dark theme: two pages side by side">
</p>

*Screenshots from the Android 16 emulator (Pixel 7 and Pixel Tablet), with books from
Project Gutenberg. They live in [`docs/screenshots/`](docs/screenshots).*

## Contents

- [How it looks](#how-it-looks)
- [Features](#features)
- [1. Install the dependencies](#1-install-the-dependencies)
- [2. Build](#2-build)
- [3. Test](#3-test)
- [4. Run on the emulator](#4-run-on-the-emulator)
- [5. Run on a phone](#5-run-on-a-phone)
- [Release builds](#release-builds)
- [Troubleshooting](#troubleshooting)
- [How it works](#how-it-works)
- [Notes](#notes)
- [License](#license)

## Features

- **Startup screen**: on launch the app shows *"Gutenberg Reader is made by Readers for
  Readers. Always Free and Open Source."* below the book icon for a few seconds (tap to skip).
  It isn't shown again after rotating, nor when another app opens an EPUB with "Open with…".
- **Library**:
  - two layouts, switched with the top-bar button and remembered: **covers** (a grid of cover
    images) or a **compact list** (small cover, title, author, progress)
  - **favourites**: tap the ♡ on a cover or row; the *All / Favourites* chips filter the library
  - **remove** a book from its ⋮ menu (or long-press). This deletes the copied EPUB, its cover
    and its saved details, after a confirmation.
  - covers taken from each EPUB, reading progress, most recently read first
- **About this book** (books downloaded from Project Gutenberg, from the ⋮ menu): everything the
  book's gutenberg.org page shows, in the site's order. That covers the summary, author,
  translator, illustrator or editor when there is one, title and uniform title, original
  publication, notes (with working links), credits, reading level, language, LoC class,
  subjects, category, eBook number, ISBN, release date, last update, copyright and downloads.
  Key facts (author, translator, release date) are repeated at the top next to the cover. The
  page is fetched once, right after the download or the first time you open the details for
  older books, then saved, so it works offline. Refresh re-reads it; the ↗ button opens the page.
- **Local files**: "Import EPUB" (system file picker) or "Open with… Gutenberg Reader" from any
  file manager. The file is copied into app storage, so moving or deleting the original
  doesn't matter. Importing the same file twice reuses the existing entry.
- **Project Gutenberg**: browse the most popular books, search titles, authors and subjects with
  endless scrolling, and tap to download and open. The best edition is picked automatically
  (EPUB 3 with images, then EPUB 2 with images, then no images). Titles with no EPUB (audio
  books) say so.
- **Reader**:
  - three page layouts: **Scroll** (one long column per chapter), **1 page** and, on
    tablets, **2 pages** side by side (portrait or landscape). Pick them with the text-and-theme button, or use the
    one/two-page button in the top bar on a tablet.
  - in the page layouts, **swiping** slides the page with your finger (it springs back if
    you don't swipe far enough, and a quick flick is enough). **Tapping** the left or right
    edge turns the page instantly. Swiping or tapping past a chapter's first or last page
    opens the previous or next chapter.
  - in Scroll, tapping the left or right edge pages back or forward a screen, with chapter changes at the ends
  - tap the middle to show or hide the controls
  - table of contents (EPUB 3 nav or EPUB 2 NCX), with links inside the book working
  - text size, Light/Sepia/Dark themes, Original/Serif/Sans fonts
  - on tablets the page fills the screen: the text is set larger to suit the screen, so lines
    stay a comfortable length (about 65 characters) while spanning the window. The text size
    setting changes the font, not the width of the column.
  - reading position saved per book, and kept when you change layout or text size or rotate the screen
- **Credits** tab: the motto *"An Ebook Reader made by Readers for Readers."*, the author, the
  website (a placeholder until it exists: set `AppInfo.WEBSITE_URL` in
  `ui/credits/CreditsScreen.kt`), the GPLv3 licence with a link to it, the warranty
  disclaimer, and thanks to Project Gutenberg and the open-source libraries.
- **Privacy**: book content is served to the WebView from the zip under a virtual origin, and every
  other network request from a book is blocked.

---

## 1. Install the dependencies

| What | Version | Needed for | Disk |
|---|---|---|---|
| JDK | 17 or newer (tested with Temurin 21) | everything | ~0.3 GB |
| Android SDK command-line tools | latest | installing the SDK packages below | ~0.2 GB |
| `platform-tools` (adb) | latest | installing and debugging on devices | ~40 MB |
| `platforms;android-36` | 36 | compiling | ~0.1 GB |
| `build-tools;35.0.0` | 35.0.0 (the Android Gradle Plugin's default) | packaging, signing | ~0.2 GB |
| `emulator` | latest | emulator only | ~1.2 GB |
| `system-images;android-36;google_apis;<abi>` | API 36 | emulator only | ~4.3 GB (+ ~2 GB per virtual device) |
| Gradle and libraries | Gradle 8.14.3, AGP 8.13.2, Kotlin 2.2.21 | downloaded automatically by `./gradlew` | ~1.7 GB in `~/.gradle` |

You do **not** need to install Gradle or Kotlin yourself: the Gradle wrapper (`./gradlew`) downloads
the right Gradle version, and Gradle fetches every library.

> **Easiest path:** install [Android Studio](https://developer.android.com/studio), open this
> folder, and accept its prompts. It bundles a JDK and installs the SDK, then you can skip to
> [section 4](#4-run-on-the-emulator). The steps below are the command-line equivalent.

### 1.1 JDK

macOS (Homebrew):

```bash
brew install --cask temurin@21
java -version          # should print 17 or newer
```

Linux: `sudo apt install openjdk-21-jdk` (Debian/Ubuntu) or your distro's equivalent.
Windows: install Temurin 21 from <https://adoptium.net>.

If several JDKs are installed, point Gradle at the right one:

```bash
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"     # macOS
```

### 1.2 Android SDK command-line tools

Download the command-line tools for your OS from
<https://developer.android.com/studio#command-line-tools-only> and unpack them into
`cmdline-tools/latest` inside your SDK folder. On macOS:

```bash
export ANDROID_HOME="$HOME/Library/Android/sdk"        # Linux: $HOME/Android/Sdk
mkdir -p "$ANDROID_HOME/cmdline-tools"
cd /tmp
curl -LO https://dl.google.com/android/repository/commandlinetools-mac-15641748_latest.zip
#        (Linux: commandlinetools-linux-15641748_latest.zip, Windows: commandlinetools-win-15641748_latest.zip)
unzip -q commandlinetools-mac-15641748_latest.zip
mv cmdline-tools "$ANDROID_HOME/cmdline-tools/latest"
cd -
```

The folder **must** be `cmdline-tools/latest`; `sdkmanager` refuses to run from anywhere else.

Add the SDK tools to your `PATH`. Put these lines in `~/.zshrc` (or `~/.bashrc`) and open a new terminal:

```bash
export ANDROID_HOME="$HOME/Library/Android/sdk"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
```

Check: `sdkmanager --version` prints a version number.

### 1.3 SDK packages

Accept Google's Android SDK licenses (read them; `yes |` accepts all), then install the packages:

```bash
yes | sdkmanager --licenses

# Needed to build:
sdkmanager "platform-tools" "platforms;android-36" "build-tools;35.0.0"

# Needed for the emulator. Pick the system image matching your computer's CPU:
sdkmanager "emulator" "system-images;android-36;google_apis;arm64-v8a"   # Apple Silicon / ARM
# sdkmanager "emulator" "system-images;android-36;google_apis;x86_64"    # Intel / AMD
```

### 1.4 Tell the project where the SDK is

Gradle uses `ANDROID_HOME`. Alternatively, create `local.properties` in the project root (it is
git-ignored because the path is machine-specific):

```bash
echo "sdk.dir=$ANDROID_HOME" > local.properties
```

---

## 2. Build

From the project root:

```bash
./gradlew assembleDebug
```

The first run downloads Gradle and all libraries, which takes a few minutes. Later builds take
seconds. Output: `app/build/outputs/apk/debug/app-debug.apk`.

Other useful tasks:

| Command | What it does |
|---|---|
| `./gradlew assembleDebug` | debug APK (debuggable, WebView inspectable) |
| `./gradlew installDebug` | build and install on the connected device or running emulator |
| `./gradlew assembleRelease` | minified, unsigned release APK (`scripts/release.sh` signs it; see [Release builds](#release-builds)) |
| `./gradlew lintDebug` | Android lint; report in `app/build/reports/lint-results-debug.html` |
| `./gradlew clean` | delete build outputs |

Expected lint result: **0 errors**. The remaining warnings are "newer version available" notices;
see [Notes](#notes) for why versions are pinned.

---

## 3. Test

### Unit tests

```bash
./gradlew testDebugUnitTest
```

These are JVM tests, so no device is needed and they run in seconds. The HTML report is at
`app/build/reports/tests/testDebugUnitTest/index.html`. They cover:

| Test class | What it checks |
|---|---|
| `EpubParserTest` | EPUB 3 and EPUB 2 packages built on the fly: metadata, covers, spine, nested nav/NCX tables of contents, chapter titles, progress weighting, case-insensitive paths, invalid files |
| `EpubPathsTest` | resolving hrefs inside the archive (relative paths, `..`, percent-encoding, fragments) |
| `OpdsParserTest` | Gutenberg search feeds (paging, authors vs. download counts, "no records" placeholder) and edition choice |
| `ReaderInjectionTest` | splicing the reader's CSS/JS into chapters without breaking encodings; CSS safety for every theme; the line length follows the window, not the text size; the tablet reading scale and text zoom |
| `LibraryRepositoryTest` | favourites saved and restored across restarts, older library files without favourites still load, removing deletes entry + EPUB + cover, duplicate imports, the Favourites filter and sort order |
| `GutenbergPageParserTest` | reading a gutenberg.org book page: every table row in order (repeated labels grouped), both halves of the summary, external links kept, missing table, JSON round trip; plus real saved pages when `GUTENBERG_PAGES_DIR` is set |
| `RealEpubSmokeTest` | parses real EPUB files from a folder; skipped unless `EPUB_SAMPLES_DIR` is set |

### Smoke test against real books

Download a few EPUBs from Gutenberg into an empty folder, then point the test at it:

```bash
mkdir -p /tmp/pg-samples
for b in 84.epub3.images 11.epub3.images 2701.epub3.images 1342.epub.noimages 1661.epub.images; do
  curl -sSL -o "/tmp/pg-samples/pg-$b.epub" "https://www.gutenberg.org/ebooks/$b"
done
EPUB_SAMPLES_DIR=/tmp/pg-samples ./gradlew testDebugUnitTest --rerun
```

`--rerun` matters: Gradle's build cache doesn't treat environment variables as inputs, so without
it you may get a cached "skipped" result. To see one line per book, add `-i` and look for
`spine items`.

The book-details parser can be checked the same way against real gutenberg.org pages saved as
`<id>.html`:

```bash
mkdir -p /tmp/pg-pages
for id in 84 1342 2197 2600; do
  curl -sSL -o "/tmp/pg-pages/$id.html" "https://www.gutenberg.org/ebooks/$id"
done
GUTENBERG_PAGES_DIR=/tmp/pg-pages ./gradlew testDebugUnitTest --rerun
```

### Device tests (the reader engine in a real WebView, the Credits tab)

`app/src/androidTest/…/reader/ReaderLayoutTest.kt` runs the real stylesheet, `reader.js`,
resource server and `EpubWebView` in a WebView at phone (412×915 dp), tablet-portrait
(800×1280 dp) and tablet-landscape (1280×800 dp) sizes. It reads every line box of the
chapter from the DOM:

| Test | What it checks |
|---|---|
| `everyLineIsShownOnceAndInsideTheMargins` | turning through chapters of six lengths in *1 page* and *2 pages*: every line appears on exactly one page, fully inside the margins; no spread that can't be reached or that repeats half of the previous one; no empty page at the end; two-page chapters ending on a left-hand and on a right-hand page |
| `largeTextIsShownOnceAndInsideTheMargins` | the same at 160% text, plus Scroll |
| `onTabletsTheTextSpansTheWindow` | on a tablet the text spans the window (Scroll and 1 page, at 100% and 70% text), not a narrow column in the middle |
| `CreditsScreenTest` (4 tests) | the Credits screen: motto, author, version, website placeholder, the GPLv3 text and that its link opens gnu.org, the warranty disclaimer |
| `CreditsTabTest` | in the running app, the Credits tab next to Library and Gutenberg opens the credits |

They need a running emulator or device (any size; the WebView is sized by the test). Run
them on **one** device. `./gradlew connectedDebugAndroidTest` would install on every connected
device, including emulators you use for reading:

```bash
export ANDROID_SERIAL=emulator-5556          # the device to test on (adb devices)
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.gutenbergreader.test/androidx.test.runner.AndroidJUnitRunner
```

`scripts/release.sh test` does the same (see [Release builds](#release-builds)).

### Manual checks in the app

The things unit tests can't cover (rendering, gestures, the file picker) are checked by running
the app; see the checklist at the end of [section 4](#4-run-on-the-emulator).

---

## 4. Run on the emulator

### 4.1 Create a virtual device (once)

```bash
echo "no" | avdmanager create avd -n gr_api36 \
  -k "system-images;android-36;google_apis;arm64-v8a" -d pixel_7
# Intel / AMD: use "system-images;android-36;google_apis;x86_64"

# Let your computer's keyboard type into the emulator (avdmanager turns this off by default):
sed -i.bak 's/^hw.keyboard *=.*/hw.keyboard=yes/' ~/.android/avd/gr_api36.avd/config.ini

# A tablet too (Pixel Tablet, 2560×1600, i.e. 1280×800 dp in landscape):
echo "no" | avdmanager create avd -n Pixel_Tablet_API_36 \
  -k "system-images;android-36;google_apis;arm64-v8a" -d pixel_tablet
sed -i.bak 's/^hw.keyboard *=.*/hw.keyboard=yes/' ~/.android/avd/Pixel_Tablet_API_36.avd/config.ini
echo "avd.ini.displayname=Pixel Tablet API 36" >> ~/.android/avd/Pixel_Tablet_API_36.avd/config.ini

emulator -list-avds        # should list gr_api36 and Pixel_Tablet_API_36
```

Devices created in Android Studio's Device Manager have keyboard input on by default
(*Edit → Show Advanced Settings → Enable keyboard input*). Run the keyboard settings in
[4.2b](#42b-keyboard-settings-once-per-virtual-device) once on **each** virtual device.

Only one copy of a virtual device can run at a time. To try phone and tablet side by side,
start the second one on another port, e.g. `emulator -avd Pixel_Tablet_API_36 -port 5556`,
then address it with `adb -s emulator-5556 …`. With several devices connected,
`./gradlew installDebug` installs on all of them.

### 4.2 Start it

With a window (normal use):

```bash
emulator -avd gr_api36 &
```

Without a window (CI, scripts):

```bash
emulator -avd gr_api36 -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect &
```

Wait until Android has finished booting:

```bash
adb wait-for-device
adb shell 'while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 2; done'
adb devices                # emulator-5554   device
```

Hardware acceleration is automatic on macOS (Hypervisor.framework). On Linux it needs KVM
(`/dev/kvm` must be accessible), and on Windows it needs Windows Hypervisor Platform enabled.

### 4.2b Keyboard settings (once per virtual device)

Run these after the first boot; they persist across reboots:

```bash
# The emulator's touchscreen reports taps as stylus input, so Gboard shows its
# handwriting toolbar instead of the keyboard. Turn stylus handwriting off:
adb shell settings put secure stylus_handwriting_enabled 0
# Keep the on-screen keyboard available while the hardware keyboard is enabled:
adb shell settings put secure show_ime_with_hard_keyboard 1
# Restart Gboard so it picks up the change:
adb shell am force-stop com.google.android.inputmethod.latin
```

After this, tapping a text field (for example, the search box in the Gutenberg tab) shows the
full on-screen keyboard. You can also type on your computer's keyboard in the emulator
window. Gboard then collapses to a small toolbar, which is normal for a physical keyboard,
and Enter runs the search.

### 4.3 Install and launch the app

```bash
./gradlew installDebug
adb shell am start -n com.gutenbergreader/.MainActivity
```

Or just tap "Gutenberg Reader" in the emulator's app drawer.

### 4.4 Put test books on the emulator

To try "Import EPUB", copy a file into the emulator's Downloads folder, then pick it in the app
(Import EPUB → ☰ → Downloads):

```bash
adb push /tmp/pg-samples/pg-11.epub3.images.epub "/sdcard/Download/Alice in Wonderland.epub"
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
  -d "file:///sdcard/Download/Alice%20in%20Wonderland.epub"
```

To simulate "Open with…" from another app:

```bash
ID=$(adb shell content query --uri content://media/external/downloads --projection _id:_display_name \
      | grep "Alice" | grep -oE '_id=[0-9]+' | cut -d= -f2 | head -1)
adb shell am start -a android.intent.action.VIEW -t application/epub+zip \
  -d "content://media/external/downloads/$ID" --grant-read-uri-permission -n com.gutenbergreader/.MainActivity
```

### 4.5 Debugging

```bash
adb logcat -b crash                         # crashes only
adb logcat | grep -i gutenbergreader        # app log
adb shell run-as com.gutenbergreader cat files/library/library.json   # the library index
```

The reader is a WebView, and debug builds make it inspectable. Open `chrome://inspect` in
desktop Chrome while the reader is open, then click **inspect** under the app to get the DOM,
CSS and console of the current chapter.

### 4.6 Stop it

```bash
adb emu kill
```

### 4.7 Phone or tablet from Android Studio

The project ships two shared run configurations in `.run/`, which Android Studio picks up
automatically. Choose one in the run-configuration drop-down next to ▶ and press Run:

| Run configuration | Starts and installs on |
|---|---|
| **Gutenberg Reader (Phone)** | `gr_api36` (Pixel 7, API 36) |
| **Gutenberg Reader (Tablet)** | `Pixel_Tablet_API_36` (Pixel Tablet, API 36) |

Each one remembers its own device (`.idea/deploymentTargetSelector.xml`). If a
configuration shows a different device, pick the right one once in the device drop-down and
Android Studio keeps it. Both emulators also appear in **Device Manager**, and the default
*app* configuration still works with whatever device is selected.

### Checklist that was verified on the emulator (API 36)

- Gutenberg tab shows the most popular books with covers; searching "dracula" lists results.
- Tapping the search box opens the on-screen keyboard; typing on it and pressing its Search key runs the search (after [4.2b](#42b-keyboard-settings-once-per-virtual-device)).
- Tapping a result downloads it and opens the reader; the row then shows "In your library".
- Tapping an audio-book edition shows "This title has no EPUB edition…".
- Cover pages, images and text chapters render; the table of contents jumps to chapters.
- Right/left edge taps page forward/back and cross chapter boundaries; middle tap toggles controls.
- Theme, font and text size change live; the reading position survives leaving and reopening.
- Import from Downloads and "Open with…" both import and open the book.
- Library: the top-bar button switches between covers and the compact list, and the choice
  survives an app restart.
- Launch shows the brown launch screen, then the startup message fades in under the icon, with no visible jump. It fades into the library after about 3 s, or 0.5 s after a tap. It doesn't come back after rotating, and "Open with…" skips it. Landscape puts icon and message side by side.
- Hearts on covers and rows mark favourites; *Favourites · n* shows only those, with a
  "No favourites yet" state when empty.
- ⋮ → *Remove from library* asks for confirmation, then removes the book (and its files).
- ⋮ → *About this book* (Gutenberg books only) shows the summary and every field of the
  book's gutenberg.org page, including the translator for translated works. It works offline
  once saved, and shows *Try again* when it was never saved and there is no connection.
- **Tablet** (Pixel Tablet, landscape and portrait):
  - a navigation rail replaces the bottom bar;
  - the cover grid adds columns;
  - search results, the library list and *About this book* sit in a centred column of at most 840 dp;
  - reader lines are capped at about 38 em (roughly 60–75 characters) and centred;
  - the startup message fits on one line.
- Rotating while reading keeps the exact position (checked phone-size and tablet, both ways).
- **Page layouts** (Pixel Tablet, Android 16):
  - *2 pages* shows two pages side by side in landscape and in portrait; *1 page* is a
    centred page; a cover page is shrunk to fit one page.
  - Taps on the edges change page in a single frame. Swipes follow the finger, then slide
    with an ease-out (measured frame by frame). A short drag springs back.
  - Swiping or tapping past the last/first page opens the next/previous chapter (at its last page).
  - The page counter ("page 3 of 12") is shown from the moment a chapter opens.
  - Switching Scroll ⇄ 1 page ⇄ 2 pages, changing the text size or rotating keeps the place.
  - On a phone the options are *Scroll* and *1 page* only, with a note that two pages are
    for tablets; a saved *2 pages* falls back to one page.
- With the screen forced to phone size (`adb shell wm size 1080x2400; adb shell wm density 420`)
  the same build shows the bottom bar and full-width lists again.
- The release build (signed with the debug key) behaves the same.

---

## 5. Run on a phone

1. On the phone, enable **Developer options** (Settings → About phone → tap *Build number* seven
   times), then turn on **USB debugging**.
2. Connect it by USB and accept the prompt on the phone. `adb devices` should list it.
3. Run `./gradlew installDebug`.

---

## Release builds

`scripts/release.sh` runs the tests, builds the store deliverables and signs them:

| Command | What it does |
|---|---|
| `scripts/release.sh test` | unit tests and lint; the device tests too when `ANDROID_SERIAL` names one device |
| `scripts/release.sh build` | release App Bundle and APK, minified with R8, unsigned |
| `scripts/release.sh sign` | **Google Play**: the `.aab` signed with your upload key (Play App Signing then signs for users). **Other stores** (Amazon Appstore, Samsung Galaxy Store, Huawei AppGallery, direct download): a zip-aligned `.apk` with v2 + v3 signatures |
| `scripts/release.sh verify` | checks both signatures and prints the certificate fingerprint and SHA-256 checksums |
| `scripts/release.sh` | all of the above (`SKIP_TESTS=1` to skip the tests) |
| `scripts/release.sh keystore` | creates an upload key once, in `~/.android/gutenberg-reader-upload.jks` |

```bash
scripts/release.sh keystore                    # once; keep the file and passwords backed up
export GR_KEYSTORE=~/.android/gutenberg-reader-upload.jks GR_KEY_ALIAS=upload
export ANDROID_SERIAL=emulator-5556            # optional: run the device tests on this device
VERSION_CODE=2 VERSION_NAME=1.1 scripts/release.sh
# -> dist/android/1.1-2/gutenberg-reader-1.1-google-play.aab, gutenberg-reader-1.1.apk, SHA256SUMS
```

The passwords are asked for, or read from `GR_KEYSTORE_PASS` / `GR_KEY_PASS`. They're passed to
the tools through the environment, never on the command line. The same settings can live in a
`keystore.properties` file in the project root (`GR_KEYSTORE=…` lines). It is in `.gitignore`;
never commit it or the keystore. Every Google Play upload needs a higher `VERSION_CODE`
(`./gradlew -PversionCode=… -PversionName=…` does the same for a plain Gradle build). F-Droid
builds and signs apps from source itself, so it needs no file from here.

Before publishing, change `applicationId` (`com.gutenbergreader`) to a domain you own; it can't
change after the first upload.

To try a release build locally without a store key, sign the APK with the debug key:

```bash
GR_KEYSTORE=~/.android/debug.keystore GR_KEY_ALIAS=androiddebugkey GR_KEYSTORE_PASS=android \
  scripts/release.sh sign
```

---

## Troubleshooting

| Symptom | Fix |
|---|---|
| `SDK location not found` | Set `ANDROID_HOME` or create `local.properties` ([1.4](#14-tell-the-project-where-the-sdk-is)). |
| `Failed to install the following SDK components… licences not accepted` | `yes \| sdkmanager --licenses` |
| `sdkmanager: command not found` or "Could not determine SDK root" | The tools must be in `$ANDROID_HOME/cmdline-tools/latest/bin` and on your `PATH` ([1.2](#12-android-sdk-command-line-tools)). |
| `Unsupported class file major version` / Gradle complains about Java | Use JDK 17+; set `JAVA_HOME` ([1.1](#11-jdk)). |
| Warning "SDK XML versions up to 3 but … version 4" | Harmless: the SDK tools are newer than the Gradle plugin. |
| Warning "Unable to strip … libandroidx.graphics.path.so" | Harmless. |
| `RealEpubSmokeTest` reported as skipped although `EPUB_SAMPLES_DIR` is set | Add `--rerun` (cached result). |
| Emulator exits immediately or is very slow | Use the system image for your CPU (arm64 on Apple Silicon, x86_64 on Intel/AMD); on Linux check KVM. |
| Emulator: tapping a text field shows only a small floating toolbar (🎤 ⌫ 🔍 ☺ ≡), no keyboard | Gboard thinks you're using a stylus. Run the commands in [4.2b](#42b-keyboard-settings-once-per-virtual-device). As a one-off workaround, tap ≡ → *Show on-screen keyboard*. |
| Emulator: typing on the computer's keyboard does nothing | The device has `hw.keyboard=no`. Apply the `sed` line in [4.1](#41-create-a-virtual-device-once), then restart the emulator (`adb emu kill`). |
| `adb: no devices/emulators found` | Wait for the boot loop in [4.2](#42-start-it) to finish; check `adb devices`. |
| `Running multiple emulators with the same AVD…` | That virtual device is already open (for example in Android Studio). Use the open one, or create a second device with a different name for parallel testing. |
| Android Studio: *Module not specified* in a run configuration | The module was renamed. Sync Gradle (*File → Sync Project with Gradle Files*), then pick the module in *Run → Edit Configurations…*. The shared configurations expect the module `app`. |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | A build signed with another key is installed: `adb uninstall com.gutenbergreader`. |

---

## How it works

```
app/src/main/java/com/gutenbergreader/
├── epub/        EpubParser: container.xml → OPF → spine + TOC (nav / NCX); EpubBook: zip access, progress
├── gutenberg/   GutenbergClient + OpdsParser: OPDS catalog (search, paging, downloads); GutenbergPage: book-page details (jsoup)
├── data/        LibraryRepository (JSON index, EPUBs, covers, saved details), DownloadCoordinator, Reader/LibraryPreferences
├── reader/      EpubResourceServer (zip → WebView), HtmlInjector, ReaderCss + themes
└── ui/          Compose screens: StartupSplash, library/, search/, details/, reader/ (WebView + JS bridge), theme/
app/src/main/assets/reader/reader.js   injected into each chapter: scroll position, paging, taps, live restyle
app/src/test/                          JVM unit tests (see section 3)
```

- **Rendering.** Each spine document loads in a WebView at
  `https://appassets.androidplatform.net/book/<path-in-zip>`. That host is reserved for
  app-local content and never reaches the network. `shouldInterceptRequest` serves every
  resource straight from the zip, so relative links, CSS, images and fonts all work. A
  `<style>` and `reader.js` are spliced in before `</head>` at byte level, so the book's own
  encoding is never re-encoded. Theme and font changes are applied live through JS. Text size
  uses WebView `textZoom`, which scales every font of the book and reflows the text.
- **Gutenberg.** The app uses only gutenberg.org's OPDS feeds (`/ebooks/search.opds/`,
  `/ebooks/<id>.opds`). It makes one request per user action, with a descriptive User-Agent,
  in line with the site's rules for client apps. Downloads run in an app-wide scope, so they
  finish even if you leave the search screen.
- **Book details.** After a download, the app fetches the book's page (`/ebooks/<id>`) once and
  reads it with jsoup: the `summary-text-container` block plus every row of the `bibrec`
  table. Labels are kept exactly as the site shows them, so new fields appear without code
  changes.
- **Storage.** Books are copied to `files/library/books/`, covers to `files/library/covers/`, saved
  Gutenberg details to `files/library/details/pg-<id>.json`, and the index (with favourites) is
  `files/library/library.json`. The library layout and filter are kept in shared preferences. Backups include the index and preferences but not
  the EPUBs (they are excluded in `res/xml/`). After a restore, entries whose file is missing
  are dropped.
- **Startup.** `MainActivity` installs AndroidX `core-splashscreen`. The launch theme
  `Theme.GutenbergReader.Starting` shows the brand brown with the book icon while the process
  starts, on every Android version from 8 upward. It is removed as soon as the first frame is
  ready. That frame is `StartupSplash`, which draws the same icon at the same size and
  position, so the switch can't be seen. The message then fades in, holds for about 2 s and
  fades into the app. The library loads underneath in the meantime.
- **Phones and tablets.** Below 600 dp wide (phones in portrait) the app uses a bottom
  navigation bar; from 600 dp (tablets, foldables, phones in landscape) a navigation rail.
  Lists and text columns stop at 840 dp and are centred, using padding rather than a narrow
  container so the margins still scroll (`readableSidePadding` in `ui/Common.kt`). The reader
  caps line length in CSS at a comfortable line (608 px of 16 px text). On tablets a *reading
  scale* (`readingScale` in `reader/ReaderStyle.kt`) makes the text larger, so that line spans
  the window minus margins (each page with two pages), up to 1.45×. The line length follows
  that scale, `max(608 px × scale, 38em)`, so smaller text fits more words per line instead of
  narrowing the column. The WebView text zoom is the user's text size times the scale.
- **Page layouts.** *1 page* and *2 pages* turn `<body>` into CSS columns exactly one screen
  wide per spread, with side padding of half the column gap so one spread is always
  `100vw`. `reader.js` turns pages by scrolling the body sideways, either instantly (taps)
  or with a finger-following slide (swipes, animated with `requestAnimationFrame`). The
  layout is chosen in `ReaderScreen`: two pages need a screen whose shortest side is at least
  600 dp, otherwise one page is shown. The browser only scrolls as far as the last column of
  text. With two pages, a chapter ending on a left-hand page could only be scrolled half a
  screen into its last spread, which repeated the previous right-hand page. So `reader.js`
  adds empty filler columns after the text: they complete the last spread and add one more
  column beyond it. Pages are counted from the right edge of the chapter's last box, not
  from the scroll width.
- **Progress** is stored as section index plus scroll fraction. The whole-book percentage
  weights each section by its uncompressed size.

## Notes

- Gutenberg's EPUB cover pages use `<svg width="100%" height="100%" viewBox=…>`. In Chromium,
  any `height` or `max-height` rule on such an SVG collapses it to 0px. That's why the reader
  CSS only caps SVG width (see `ReaderCss`).
- The adaptive launcher icon lives in `mipmap-anydpi-v26`, even though lint calls the `-v26`
  qualifier obsolete at minSdk 26. With AGP 8.13, minified release builds drop the
  unqualified `mipmap-anydpi` icon and fail to link (see `app/lint.xml`).
- Two Android WebView traps behind the page layouts. (1) If the document overflows
  sideways, WebView widens the layout viewport up to 4× ("shrink to fit"), which breaks every
  `vw` size; so the columns are clipped inside `<body>` rather than on `<html>`. (2) A
  WebView with `WRAP_CONTENT` height (the default for Compose `AndroidView`) gets a forced
  zero layout height, making `100vh` equal 0; so the reader's WebView uses `MATCH_PARENT`.
- Dependencies are pinned in `gradle/libs.versions.toml` to versions that build with AGP 8.13
  and compileSdk 36. Lint's "newer version available" warnings point to releases that may need
  AGP 9 or compileSdk 37.

## License

Gutenberg Reader is created by Oscar Fernandez. It is Free and Open Source Software: you can
redistribute it and/or modify it under the terms of the GNU General Public License, version 3
(GPLv3), as published by the Free Software Foundation. The full text is in [`LICENSE`](LICENSE)
and at <https://www.gnu.org/licenses/gpl-3.0.html>.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY,
expressed or implied, including the implied warranties of MERCHANTABILITY and FITNESS FOR A
PARTICULAR PURPOSE. See the GNU General Public License for more details.
