# patch/ — firmware sourcing and patch tooling

The WP 34s firmware is **not** vendored in this repository. It comes from the
`wp34s/` git submodule at the repository root (a mirror of the SourceForge SVN
repo: 1 revision = 1 commit = 1 tag). This directory holds the overlay patches
and the scripts that turn the pristine submodule into the prepared sources
CMake compiles from `app/src/main/cpp/`.

## Contents

| File | Role |
|---|---|
| `WP34S_REVISION` | Pinned submodule tag (currently `r3928`); `apply_patch` refuses to run at any other revision. |
| `SVN_MANIFEST` | The 190 files harvested into `app/src/main/cpp/`: 54 firmware sources, 24 `decNumber/` files, 112 generated `consts/` tables. (Name is historical; contents are revision-agnostic.) |
| `PATCH` | Main overlay: 11 upstream files adapted for Android (rundown below). |
| `lcd.c.diff`, `lcd.h.diff` | Secondary lcd tweaks, applied after `PATCH`. |
| `makefile.diff` | Drops `-Werror` from the firmware Makefile (host codegen build only). |
| `apply_patch` | Regenerates everything (see workflow). |
| `clean_patch` | Removes everything `apply_patch` produced. |
| `PROCEDURE` | How to edit a patched file and rebase the overlays. |

## Workflow

`./apply_patch`, run **from this directory**, in four steps:

1. **Copy** `wp34s/trunk` into a scratch dir, `wp34s-build-RREV/`.
   The submodule working tree is only ever read — it must stay clean so the
   pinned revision stays checkable and the mirror stays pristine.
2. **Codegen, in the scratch dir.** Apply `makefile.diff` to the scratch
   `Makefile`, run the firmware `make` (builds and runs the host generator
   programs), harvest `Linux64/consts/` (or `Darwin/consts/` on macOS).
   The generators need the full tree and write in-tree, and upstream has no
   out-of-tree build mode — that is the only reason the scratch dir exists.
3. **Harvest** the `SVN_MANIFEST` files from the scratch dir into
   `app/src/main/cpp/` (plus a `consts/decNumber` symlink the build expects).
4. **Patch, in `app/src/main/cpp/`.** Apply `PATCH` (`-p1`), then
   `lcd.c.diff` and `lcd.h.diff`. The patches never touch the scratch dir;
   CMake consumes `app/src/main/cpp/` as-is.

After codegen the scratch dir doubles as the pristine baseline that
`PROCEDURE` diffs against when rebasing overlays. `./clean_patch` removes it
along with all generated files, restoring a clean tree.

Requirements: git, `patch`, `make`, a host C toolchain
(Debian/Ubuntu: `build-essential`, `libncurses-dev`). No network access
needed once the submodule is checked out.

## Patch rundown

### `makefile.diff`

One line: removes `-Werror` from `BASE_CFLAGS`. Affects only the host-side
codegen build in the scratch dir; the Android build uses CMake flags.

### `PATCH` (applied with `-p1`, `original/` → `new/` layout)

| File | Changes |
|---|---|
| `decNumber/decContext.h` | Under `ANDROID`, take `uint64_t` from `<stdint.h>` instead of decNumber's own `long`-based typedefs. |
| `display.c` | Include `wp34s_android.h`; make `set_IO_annunciator()` a no-op (no serial/IO on Android); force status-grob and font rendering through the per-dot `dot()` matrix path instead of the 64-bit grob registers (`#if 0 // TODO: hack` guards over the `#ifndef CONSOLE` branches); skip the trailing matrix clear. |
| `features.h` | Don't auto-define `CONSOLE` when `ANDROID` is set. |
| `keys.c` | Disable the complex-matrix STO/RCL key remapping (`K_CMPLX`) under `ANDROID`. |
| `lcd.c` | The core port. Make `dots[400]` a global (upstream keeps it `static` under `USECURSES` only) — this is the display buffer JNI reads. Add `ANDROID` next to `QTGUI`/`IOS` in the `LcdAddr` and init branches; on init, clear `LcdData` and `dots`; call `updateScreen()` like the Qt/iOS ports. Debug logging in `set_dot`/`clr_dot` is commented out (per-dot JNI calls are too expensive for the render path). The hardware-register code below `#if 1 ... #else` is dead but kept for reference. |
| `lcd.h` | Under `ANDROID`: `extern` the `LcdData` and `dots[400]` buffers (Java's decoding contract mirrors these indices — see `LcdConstants.java`). |
| `pretty.c` | Add missing `#include "consts.h"` (build fix). |
| `storage.c` | Redirect the flash/backup region files to app-private storage: `get_region_path()` gains a buffer parameter and resolves through `get_datfile()` (JNI-provided, → `/data/data/<pkg>/`). Comment out `ShowMessage` error dialogs and the `getcwd` call (no usable UI/filesystem semantics). Enable the `mkstemp`-style temp-name branch for `ANDROID` in `mktmpname()`. |
| `stopwatch.c` | Make `getTicker()` use the wall clock on Android (like CONSOLE/IOS) so STOPW measures time without hardware ticks; the Java-side 100 ms heartbeat (key `-2` → `K_HEARTBEAT`) drives `Ticker`. |
| `xeq.c` | Add `shutdown_calc()`: save state to `wp34s.dat` via `get_datfile()`, then `exit(0)`. r3928 already calls this from the OFF command (older revisions needed a separate hunk to wire it up). |
| `xeq.h` | Guard forward-declared enums (`nilop`, `rarg`, `multiops`) with `#ifndef __cplusplus` — not valid C++ declarations. |

### `lcd.c.diff` / `lcd.h.diff` (applied after `PATCH`, `-p0`)

Later refinements to the lcd port, kept as separate overlays:

- `lcd.c.diff`: removes the `wp34s_android.h` include `PATCH` added — no
  active code in `lcd.c` calls into JNI anymore (the logging is commented
  out), and `memset` arrives via `lcd.h`.
- `lcd.h.diff`: under `ANDROID`, include `<string.h>` and `wp34s_android.h`
  and define `PRINTF`, so `lcd.h` is self-sufficient for the buffers and
  declarations the JNI layer relies on.

## Rules

- The submodule working tree is never modified; all changes live in these
  overlays.
- The mirror stores all text files as CRLF in the blobs; some overlays
  predate that. Always apply with `--ignore-whitespace` (as `apply_patch`
  does) so mixed line endings still apply.
- After editing an overlay or a patched file: validate from scratch with
  `./clean_patch && ./apply_patch`, then a full `./gradlew assembleDebug`.
  See `PROCEDURE` for the rebase procedure.
- When bumping the firmware revision, update `WP34S_REVISION`, the submodule
  pointer and the rebased overlays together (see `../doc/BUILDING.md`).