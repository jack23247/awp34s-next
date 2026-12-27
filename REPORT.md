# awp34s-next — Repository Analysis Report

**Date:** 2026-12-26
**Repository:** https://github.com/jack23247/awp34s (fork of https://github.com/odkq/awp34s)
**Analyzed commit:** `70fc0f2` ("Change version string to current build date")

## 1. Overview

AWP 34s is an Android port of the **WP 34s** scientific calculator firmware — a
modern open-source clone of the classic HP 34s, hosted on SourceForge. The app
runs the real calculator firmware compiled as a native library (`libwp34s.so`)
and renders its LCD segment state on a touchscreen UI.

- **License:** GPLv3
- **Original author:** Pablo Martín Medrano (`odkq`)
- **Current maintainer:** Jacopo Maltagliati (`jack23247`)
- **Package / appId:** `com.jack23247.wp34s`

## 2. Key architectural decision: firmware is not vendored

The upstream WP 34s C sources are **not committed to this repository**. They
are fetched and patched at build time by `patch/apply_patch`:

1. Check out the `wp34s/` git submodule (a mirror of the SourceForge SVN
   repo; 1 revision = 1 commit = 1 tag) at the pinned revision
   (`patch/WP34S_REVISION` = `r3928`).
2. Copy `wp34s/trunk` into a scratch dir, apply `makefile.diff`, run its
   `make`, and harvest the generated `consts/` directory.
3. Copy the files listed in `SVN_MANIFEST` into `app/src/main/cpp/`.
4. Apply the `PATCH` overlay (488 lines) plus `lcd.c.diff` and `lcd.h.diff`
   (`--ignore-whitespace`; the mirror stores text as CRLF).
5. CMake (NDK 27.2, C++11, `-DANDROID -DINCLUDE_USER_MODE`) compiles ~150 C
   files — firmware, decNumber, and ~110 constant tables — into
   `libwp34s.so`.

Consequence: a build needs git, `patch`, `make` and a host C toolchain (see
`BUILDING.md`); no network access once the submodule is checked out.

## 3. Layer breakdown

| Layer | Files | Responsibility |
|---|---|---|
| Java UI | `MainActivity.java` (524 lines) | Single `AppCompatActivity` + custom `CalcView`. Loads ~144 webp assets (LCD segments, annunciators, calculator skin), renders the LCD from a 400-byte buffer, maps touch coordinates to a 39-key grid via hardcoded pixel tables, forwards keycodes via JNI. |
| Constants | `LcdConstants.java` | Java mirror of indices from the C `lcd.h`, maintained manually (file contains its own TODO about automating extraction). |
| JNI bridge | `wp34s_android.cpp` / `.h` | Five natives: `wp34sInit`, `wp34sGetLcdData` (copies the 400-byte `dots` buffer to Java), `wp34sPutKey` (translates UI key index → firmware keycode via `jtockey[]` table), `wp34sGetStack` (formatted stack registers for the stack popup; 4, or 8 with X–T plus A–D in SSIZE8 mode) and `wp34sPaste` (clipboard text → firmware `paste_raw_x`). Also `android_logString` callback into Java. Firmware text may contain glyph bytes (0x9F = ∞); `utf8_safe()` maps them so `NewStringUTF` stays valid Modified UTF-8. |
| Firmware glue | `wp34s_wrapper.c` / `wps34_wrapper.h` | `init_calculator()`, persistent-state load (`/data/data/<pkg>/wp34s.dat` via `get_datfile()` reading `/proc/self/cmdline`), stubs for serial/IR (`put_byte`, `open_port`, …), `xprocess_keycode()`. |
| Patch overlays | `patch/PATCH`, `lcd.c.diff`, `lcd.h.diff`, `makefile.diff` | Adapt upstream firmware to Android (details §4). |
| Build | `CMakeLists.txt`, `app/build.gradle`, `Makefile` | Gradle 8.14.5 / AGP 8.13.2, compileSdk/targetSdk 35, minSdk 29, JVM 11; top-level Makefile wraps `patch/apply_patch` and `clean_patch`. |

### 3.1 Rendering pipeline

The firmware never touches a framebuffer. All display output — the 12 main
digits (9 segments each), 3 exponent digits (7 segments each), annunciator
flags, and the 43×6 status dot-matrix — is emitted by calling `dot(n)` into a
global 400-byte `dots[]` array in `lcd.c`.

On every `CalcView.onDraw()`:

1. The calculator skin background bitmap is drawn.
2. `wp34sGetLcdData()` pulls the entire 400-byte buffer across JNI.
3. Bytes 0–107 → main digits; 108–127 → exponent digits; each set segment bit
   selects a webp asset drawn at the corresponding position.
4. Bytes 129–141 → annunciators (`batt`, `beg`, `sto`, `rcl`, `rad`, `360`,
   `rpn`, signs, `=` signs, down arrow, input flag).
5. Bytes 142–399 → the status matrix, drawn onto a separate `dots` canvas and
   composited over the LCD area.

So the LCD is effectively rendered twice: once in C (into bytes), once in Java
(bytes → pixels). `onDraw` is allocation-free: segment asset names are
precomputed per digit/exponent bit and paint/rect scratch objects are reused
across frames. The 100 ms firmware heartbeat that drives refresh is paused
while the window is hidden and resumes when it becomes visible again.

### 3.2 Input pipeline

Touch events are converted in `retrieveKey()`: pixel coordinates are scaled
back into skin-bitmap space and matched against hardcoded row/column
rectangles (`xup`, `xdown`, `yrow`). The result is a UI index 1–38 with
deliberate gaps (only 14; the firmware keycode space additionally skips
17, 23, 29, 35 — row 2 holds only 5 keys plus the wide ENTER at index 13).
JNI `wp34sPutKey()` translates the UI index through `J2C_KEY[]`
to the firmware's `keys.h` constants and calls `xprocess_keycode()`. Key
release sends `K_RELEASE` (98).

On rotation the activity is *not* recreated (`configChanges` in the manifest,
so `wp34sInit()` never reruns and calculator state survives); `updateViewRect()`
picks the skin by orientation. Landscape uses `landscape.webp` with its own
37-rectangle key table (`retrieveKeyLandscape()`, skin-pixel coordinates) that
maps to the same UI indices, plus a measured LCD rectangle instead of the
portrait top-slice.

Pressing the ON key ends up in the patched `shutdown_calc()`, which saves the
calculator state to `wp34s.dat` and calls `exit(0)` — this is the persistence
mechanism referenced by TODO.md ("Persistent memory … DONE").

## 4. The C patch chain in detail

`apply_patch` applies patches in a specific order: `makefile.diff` and
`xeq.diff` inside the SVN checkout first, then the big `PATCH` on the copied
files, then the two lcd diffs.

| Patched file | Change |
|---|---|
| `decNumber/decContext.h` | Use `<stdint.h>` fixed-width types under `-DANDROID` instead of `long`-based uint64. |
| `features.h` | Add `ANDROID` so `CONSOLE` is not auto-defined; **disable the stopwatch feature**. |
| `display.c` | Force status-grob and font rendering through the `dot()` matrix path (`#if 0` hacks marked "TODO"); stub out `set_IO_annunciator`. |
| `lcd.c` / `lcd.h` | Core change: make `dots[400]` a global (previously only existed under `USECURSES`); add `ANDROID` to the `QTGUI`/`IOS` branches; clear `LcdData` and `dots` on init; call `updateScreen()` like the Qt/iOS ports. |
| `storage.c` | Redirect flash/backup region files to app-private paths via `get_datfile()`; comment out `ShowMessage` and `getcwd`; enable the `mktemp` branch with clang deprecation suppressed. |
| `xeq.c` / `xeq.h` | `shutdown_calc()` → save state + `exit(0)`; guard C++-incompatible enum declarations with `#ifndef __cplusplus`. |
| `pretty.c` | Include `consts.h` (build fix). |
| `keys.c` | Disable the complex-matrix STO/RCL key remapping under Android. |
| `makefile.diff` | Drop `-Werror` so upstream warnings don't break the build. |

Note: `xeq.diff` comments out `shutdown_calc()` in `cmd_off`, but the `PATCH`
file later flips that same line back **on** and supplies the save-and-exit
implementation. Two patches fight over one hunk; the net result is correct but
the redundancy is confusing (see §6, item 3).

## 5. Build system

- **Primary:** Gradle 8.14.5 with AGP 8.13.2, Gradle wrapper, config cache and
  parallel builds enabled; `externalNativeBuild` wired to the CMake script.
  Java only — the Kotlin plugin chain was removed as unused (2026-12-27).
- **Legacy:** the top-level `Makefile` is a small helper: `prepare`
  (delegates to `patch/apply_patch`) and `clean` (delegates to
  `patch/clean_patch`, wipes build dirs).
- Working tree has uncommitted local modifications to `gradle.properties` and
  `gradle/wrapper/gradle-wrapper.properties` (likely local SDK/tooling paths).
- `.idea/` project files are committed intentionally (per commit history).

## 6. Findings: bugs and risks

1. **Real bug in the `storage.c` hunk of `PATCH`.** `program_flash()` declares
   `char *buffer[1024];` — an array of 1024 *pointers*, not a character
   buffer. It is passed to `get_region_path(..., char *buffer)` and
   `sprintf`'d into. It happens to work because 1024 pointer slots provide
   8 KB of stack, but it is undefined-behavior-adjacent type abuse. Fix:
   `char buffer[1024];`.
2. **Log spam in the rendering hot path.** The active `lcd.c` patch makes
   `set_dot()` call `android_logString()` — a JNI `FindClass` +
   `GetStaticMethodID` + `CallStaticVoidMethod` + `NewStringUTF` round-trip —
   on *every single dot change*. A display refresh triggers hundreds of these
   calls per frame. `clr_dot`'s equivalent logging is already commented out;
   `set_dot`'s should be too. Performance and battery impact.
3. **Contradictory shutdown patching.** `xeq.diff` and `PATCH` both modify the
   `cmd_off`/`shutdown_calc` region (§4). Single source of truth would be
   preferable; the redundant diff should be dropped.
4. **Cached global `JNIEnv*`.** `global_env` in `wp34s_android.cpp` is stored
   in `wp34sInit()`. A `JNIEnv*` is only valid on the thread that received
   it. It works because everything currently runs on the UI thread, but any
   future background-thread use (e.g. the TODO's program loading) will crash.
   Correct pattern: cache the `JavaVM` and `AttachCurrentThread`, or pass `env`
   through explicitly.
5. **No synchronization** between `onDraw` reading `dots[]` and
   `process_keycode()` → `display()` writing it. Same-thread today, so latent
   only — but a stepping stone for crashes if threading is introduced.
6. **`exit(0)` on the ON key.** Coarse process-kill for persistence; state is
   saved first, so acceptable, but it precludes embedded use cases (e.g.
   "suspend to background") without restructuring.
7. **Build fragility / supply-chain risk.** Builds depend on SourceForge SVN
   (`svn://` is plain protocol, increasingly blocked by networks) at a pinned
   revision. If the SVN service disappears, the project cannot build.
8. **Dead/legacy tooling.** The Makefile's Gradle 6.8.2 path and `BUILDING.md`
   instructions (API 29, `ndk-bundle`, Debian 10) are out of date relative to
   the actual Gradle 8.10 / SDK 35 / NDK 27 setup.
9. **UI code quality.** `MainActivity.onDraw()` builds log strings every frame
   and logs them (`Log.i`), allocates `Paint`/`Rect` inside the draw loop
   (suppressed with `@SuppressLint("DrawAllocation")`), and carries large
   commented-out debug blocks plus dead methods (`drawDigit`,
   `get_asset_from_dot`). `loadAssets()` leaks `InputStream`s.
10. **Hardcoded touch geometry.** Key hit areas are pixel rectangles tied to
    one specific skin bitmap; a different skin or aspect ratio silently
    mis-maps keys. No key-press visual feedback exists (matches TODO.md).
11. **Deprecated APIs.** `Environment.getExternalStorageDirectory()` for
    `DataDir` (the field appears unused — persistence is C-side); `mktemp`
    (warning knowingly suppressed by the patch).

## 7. Recommended improvements (priority order)

1. **Fix `char *buffer[1024]` → `char buffer[1024]`** in the `storage.c` hunk
   of `PATCH`. One line, removes latent stack corruption risk.
2. **Disable `set_dot` logging** in the `lcd.c` hunk (match `clr_dot`).
   Trivial change with measurable per-frame benefit.
3. **Remove the redundant `xeq.diff` hunk** (or its counterpart in `PATCH`)
   so the shutdown/save behavior has one source of truth.
4. **Vendor the firmware snapshot.** `svn export` r3913 once into a tarball
   committed to the repo (or attached as a release asset) and make
   `apply_patch` consume it. Removes the SourceForge dependency and lets the
   stale `make_patch`/`PROCEDURE` flow be retired.
5. **Clean up `MainActivity.onDraw()`**: remove per-frame logging and string
   building, hoist `Paint`/`Rect` allocations, delete dead code and commented
   blocks, close asset streams.
6. **Automate `LcdConstants`** generation from `lcd.h` at build time (the
   file's own TODO), or replace the index scheme with a JNI-registered table
   of named segments.
7. **Refresh docs/tooling**: update `BUILDING.md` to the current Gradle/SDK/NDK
   reality, and prune or fix the legacy `Makefile`.
8. **UX items from TODO.md** that are self-contained and low-risk: visual
   key-press highlight in `CalcView` (the `cur_key` state already exists),
   haptic feedback on `ACTION_DOWN`.

Items 1–3 are small, safe, independent changes suitable as one commit each.

## 8. Repository inventory (non-binary, tracked)

```
.gitignore, .gitmodules, .idea/* (Android Studio config, committed intentionally)
wp34s/                                     (git submodule: firmware mirror)
BUILDING.md, Makefile, README.md, TODO.md, privacy_policy.txt
build.gradle, settings.gradle, gradle.properties, gradle/wrapper/*
app/build.gradle
app/src/main/AndroidManifest.xml
app/src/main/java/com/jack23247/wp34s/MainActivity.java      (524 lines)
app/src/main/java/com/jack23247/wp34s/LcdConstants.java      (27 lines)
app/src/main/cpp/CMakeLists.txt                              (158 lines)
app/src/main/cpp/wp34s_android.{cpp,h}, wp34s_wrapper.c, wps34_wrapper.h
patch/PATCH                                                   (488 lines)
patch/{lcd.c,lcd.h,makefile}.diff
patch/{apply_patch,clean_patch,PROCEDURE,SVN_MANIFEST,WP34S_REVISION}
app/src/main/assets/*.webp                                   (144 files: LCD segments, annunciators, skin)
app/src/main/res/**                                          (icons, layout, styles)
doc/{awp34s-a2.jpg, feature.png, icon.png}
```

## 9. Update (2026-12-27): firmware sourcing migration

Sections 4 and 6 describe the pre-migration state. Since this report was
written, the firmware sourcing was migrated from SourceForge SVN checkouts
to the `jack23247/wp34s-mirror` git submodule (pinned at tag `r3928`):

- **Finding #3 (contradictory shutdown patching): resolved.** `xeq.diff`
  was deleted; r3928 already calls `shutdown_calc()`, so the redundant
  hunk was removed from `PATCH` instead.
- **Finding #6/#7 (SVN fragility, build-time SourceForge dependency):
  resolved.** The firmware now comes from the git submodule
  (`wp34s/trunk/`); builds need no svn client and no SourceForge access.
  `SVN_REVISION` was replaced by `WP34S_REVISION` (verified by
  `apply_patch`).
- **Finding #8 (dead legacy tooling): resolved.** The Makefile was reduced
  to `prepare`/`clean` targets; `BUILDING.md` documents the submodule
  workflow and the revision-bump procedure.
- **Deprecated `mktemp` (finding #11): resolved upstream.** r3928 uses
  `mkstemp`; the corresponding `PATCH` hunk was rebased to a minimal
  condition change (which also fixes a paren-precedence bug in the old
  hunk) and the clang pragma suppression is gone.
- **Line endings:** the mirror stores all text files as CRLF in the blobs
  (SVN itself is mixed: `xeq.c`, `storage.c`, `display.c` etc. are CRLF;
  `lcd.c`, `lcd.h`, `pretty.c`, `Makefile` are LF). `apply_patch` uses
  `patch --ignore-whitespace` so overlays with mixed EOLs apply cleanly.
- **Findings #1/#2 (bugfixes): applied.** `char *buffer[1024]` corrected to
  `char buffer[1024]` in the `PATCH` storage.c hunk; `set_dot`'s
  `android_logString` call commented out in the active `lcd.c` hunk
  (matching `clr_dot`), removing the per-dot JNI round-trip.
- **Layout (post-migration):** the patch machinery (overlays, apply_patch,
  clean_patch, SVN_MANIFEST, WP34S_REVISION, PROCEDURE) now lives in the
  top-level `patch/` directory; `app/src/main/cpp` keeps only
  CMakeLists.txt, the JNI sources and the generated firmware tree.
- Still open: findings #4 (cached `JNIEnv*`), #5 (no synchronization),
  #9–#10 (UI code quality, hardcoded touch geometry).

## 10. Update (2026-12-27): integration of odkq/awp34s PR #7

The portable parts of PR #7 ("Enhance UI with new skin and support
stopwatch" by megatops / Ding Zhaojie) were integrated into the
submodule-based tree; the PR's SVN r3927 bump, `xeq.diff` rework,
`mktmpname` variant and SDK-34/Gradle changes were skipped as obsolete or
already superseded. Ding Zhaojie's copyright lines are preserved in the
touched files.

- **Stopwatch (STOPW):** the `INCLUDE_STOPWATCH`-disabling hunk was removed
  from `features.h`; a new `stopwatch.c` hunk makes `getTicker()` use the
  wall clock on Android. Java posts a heartbeat every 100 ms
  (`wp34sPutKey(-2)` → `K_HEARTBEAT`); `xprocess_keycode()` now returns
  "display needs refresh", drives the foreground stopwatch via
  `KeyCallback`, and blinks the `=` annunciator every `STOPWATCH_BLINK`
  ticks in the background — mirroring the upstream Qt port.
- **JNI contract:** `wp34sIsDot` and `xput_key` removed (the `dots[]`
  buffer is already global); `wp34sPutKey` key table is bounds-checked
  (`J2C_KEY`); heartbeat logging is suppressed. `AGENTS.md` updated.
- **UI:** new high-res skin (`wp34s_V3_highres_modern.webp`, 60 KB →
  305 KB), visual key-press feedback (resolves the §7 UX item), themed
  system bars, monochrome adaptive launcher icons, resource cleanup
  (unused `AppTheme`/colors/`activity_main.xml` removed; manifest theme
  switched to `Theme.AppCompat.DayNight.NoActionBar`). The fork's
  `FLAG_FULLSCREEN` is kept alongside `setupSystemBars()`.
- **Build:** CMake moved from `CMAKE_CXX_FLAGS` to per-target standards,
  definitions and warning flags (commit `0c949b0`).
- Verification: `assembleDebug` green; on-device testing (STOPW timing,
  key feedback, skin rendering) pending.
