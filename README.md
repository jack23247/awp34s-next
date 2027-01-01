# awp34s-next

WP 34s Calculator Port to Android

<img src="doc/screenshots/calc-vers.jpg" alt="Portrait" width="220"/> <img src="doc/screenshots/calc-landscape.jpg" alt="Landscape" width="420"/>

## Device support

- **Minimum:** Android 5.0 (API 21). The manual viewer uses the platform
  `PdfRenderer`, which is also the floor of our AndroidX dependencies.
- **Targets:** Android 15 (API 35), including its edge-to-edge and
  16 KB page size requirements; the native libraries are 16 KB-aligned
  as required by Google Play.
- **ABIs:** arm64-v8a, armeabi-v7a, x86, x86_64.
- Haptic feedback strength needs Android 8.0 (API 26); older devices
  vibrate at the default strength.
- Adaptive launcher icons on Android 8.0+, classic icons below that.
- Verified on emulators from API 24 (AOSP 7.0) up to API 35.

## Using the calculator

In portrait mode, the on-screen keyboard reproduces the original WP 34s layout. In landscape mode, we implemented a new layout based on the HP 15c.

Everything works like on the real calculator; see the built-in manual (below) if you are new to the WP 34s. Calculator state is saved automatically and restored on the next start.

## Additional functionalities

### Stack / register view

<img src="doc/screenshots/registers.jpg" alt="Stack view" width="220"/>

Long-press anywhere on the LCD to open the stack popup:

- Shows X, Y, Z, T (and A–D in 8-register mode).
- Long-press a register to copy its value to the clipboard.
- The copy button copies the whole stack, one value per line.
- The paste button pushes the clipboard text back onto the stack.

### Settings

<img src="doc/screenshots/options.jpg" alt="Settings" width="220"/>

Long-press the model label ("34s RPN SCIENTIFIC") to open Settings:

- **Haptic feedback** on/off with a logarithmic strength slider; dragging
  the strength below the threshold switches haptics off.
- **Border size** (up to 30 %) and **background** tint for the LCD rendering.
- **MANUAL** button opens the integrated owner's manual viewer.
- **Reset defaults** restores all options; **Report a problem** opens the
  GitHub issue tracker.

## The manual viewer

<img src="doc/screenshots/manual.jpg" alt="Manual viewer" width="220"/>

The complete WP 34s owner's manual is bundled as a PDF viewer. The table of
contents is baked into the PDF at build time, so it works fully offline.

- **Browse**: swipe or fling to turn pages, or use the arrow buttons in the
  bottom corners. Pinch or double-tap to zoom.
- **Jump to page**: tap the page counter (top-left) and type a page number.
- **Table of contents**: the list button (top-right) opens the baked-in
  outline; tap an entry to jump straight there.
- **Search**: the magnifier button searches the full text of the manual;
  results jump to the matching page.
- **Bookmarks**: tap the star to bookmark the current page. Long-press the
  star for the bookmark list, where entries can be renamed, given a note,
  or deleted. Bookmarked pages with a note show the note in a banner under
  the top bar — tap the banner to edit it.

In landscape the reader keeps the PDF as large as possible: the page can
extend behind the system bars, the note banner shrinks to the free strip
beside the page, and the controls float as chips over the page.

## Useful Links

- [WP34s Beginner's Guide](https://pilotfiber.dl.sourceforge.net/project/wp34s/doc/WP_34S_Beg_Guide.pdf)
- [WP34s Manual](https://deac-ams.dl.sourceforge.net/project/wp34s/doc/Manual_wp_34s_3_1.pdf")
- [Original building instructions](https://raw.githubusercontent.com/jack23247/awp34s/refs/heads/master/BUILDING.md)

## Building

You'll need Android Studio and a host C toolchain (the firmware build runs code generators).

1. Get the firmware submodule: `git submodule update --init` (or clone with `--recursive`)
2. Build the application — the Gradle build prepares the firmware sources
   automatically: the `prepareFirmware` task runs `patch/apply_patch`
   whenever the submodule revision or the patch overlays change
3. Profit

The `bakeManual` Gradle task runs automatically before debug builds: it
copies the manual PDF from the firmware submodule, bakes the table of
contents into it and generates the search index.

For a signed release APK run `./build-signed` (needs local signing
material — see the "Signed release builds" section of `doc/BUILDING.md`).

See `doc/BUILDING.md` for details and the firmware revision policy.

## Acknowledgements

The code is released under the GPLv3 license.

This project is developed with AI coding agents; see [AI_USAGE.md](AI_USAGE.md)
for an honest breakdown of what was and was not AI-generated.

This is a fork of [Pablo Martín Medrano's port](https://github.com/odkq/awp34s). Thanks to him and the original authors for their hard work!
This fork includes modifications from [megatops' PR](https://github.com/odkq/awp34s/pull/7).