# AGENTS.md — AWP 34s

## Workflow

- Consult `README.md` and `BUILDING.md` for project context; `REPORT.md` documents the architecture and known issues. Treat source code as the reference for current behavior.
- Inspect relevant code, patch files, configuration and Git status before making changes.
- Work autonomously. Prefer focused changes, existing conventions and minimal dependencies.
- Ask for clarification only when ambiguity materially affects requirements, architecture or data integrity.
- Preserve existing functionality and unrelated user changes.
- Use available tools and non-interactive commands where practical.

## Architectural constraints

- The upstream WP 34s firmware is NOT vendored. It lives in the `wp34s/` git submodule — a mirror of SourceForge SVN where 1 revision = 1 commit = 1 tag — with the firmware sources under `wp34s/trunk/`. The pinned revision is recorded in `patch/WP34S_REVISION` and verified by `apply_patch`. Never commit prepared/copied firmware sources into `app/src/main/cpp/` — they are generated (gitignored). Never modify files inside the submodule working tree.
- All modifications to upstream C code live exclusively in the patch overlays: `PATCH`, `lcd.c.diff`, `lcd.h.diff`, `makefile.diff`. Edit the patches (following `PROCEDURE`), never the fetched files directly. The mirror stores all text files as CRLF in the blobs; apply patches with `--ignore-whitespace` (as `apply_patch` does).
- When changing patched upstream files, keep every patch hunk applicable to the pinned revision; re-run `./apply_patch` and `./clean_patch` to validate. To bump the firmware revision, follow "Upgrading the firmware revision" in `BUILDING.md` and commit the new submodule pointer, `WP34S_REVISION` and rebased overlays together.
- Preserve the JNI contract: `MainActivity`/`CalcView` natives (`wp34sInit`, `wp34sGetLcdData`, `wp34sPutKey`) must stay in sync with `wp34s_android.cpp` and the Java-side signatures. `wp34sPutKey` takes a UI key index, `-1` for release and `-2` for the 100 ms stopwatch heartbeat; its return value signals "display needs refresh".
- `LcdConstants.java` mirrors indices from the firmware's `lcd.h`. Any change to LCD layout or patch of `lcd.c`/`lcd.h` must be reflected there.
- The 400-byte `dots[]` display buffer layout is a fixed contract between C and Java: 0–107 main digits (9 segments each), 108–127 exponent digits (7 each), 129–141 annunciators, 142–399 the 43×6 status matrix. Keep Java decoding and C rendering consistent.
- Key mapping is two-step and fragile: pixel rectangles in `CalcView.retrieveKey()` → UI indices → `J2C_KEY[]` in `wp34s_android.cpp` → firmware `keys.h` constants. Changes to key layout must update all three places plus the skin bitmap coordinates.
- Calculator state persists to `wp34s.dat` in app-private storage via `get_datfile()` in `wp34s_wrapper.c` and the patched `storage.c`. Do not break save/load compatibility; `shutdown_calc()` saves state before `exit(0)`.
- Build configuration (Gradle/AGP, compileSdk, NDK version, CMake flags) changes affect release artifacts. Document significant architectural changes in `README.md`.

## Comments and documentation

- Comment only when necessary. Never restate obvious code.
- Prefer one-line comments. Avoid multi-paragraph explanations.
- Keep module and function summaries brief and easy to scan.
- Clarify non-obvious behavior, assumptions, units and data values.
- Exclude development history, design debates and provenance from comments and documentation.
- You can assume the developers have ADHD.

## Java, C and build tooling

- App code is Java (package `com.jack23247.wp34s`); native code is C/C++11 built by CMake through the Gradle `externalNativeBuild` wiring. Match the surrounding style of each file.
- Preserve the existing toolchain: AGP 8.13.2, Gradle wrapper (8.14.5), compileSdk/targetSdk 35, minSdk 29, NDK 27.2, JVM 11. Do not introduce new dependencies without need.
- Let the Gradle wrapper maintain dependency versions; avoid unrelated upgrades.
- In the JNI layer, never cache `JNIEnv*` for use across threads; keep logging out of per-frame hot paths (JNI calls per display refresh are expensive).
- New upstream C behavior goes through the patch chain, not through edits to fetched files.

## Android

- Old android versions should be supported where possible

## Verification

Run checks proportional to the changes:

```bash
# Full native + app build (after patch/apply_patch)
./gradlew assembleDebug

# Validate the patch chain end-to-end from a clean state
cd patch && ./clean_patch && ./apply_patch
```

There is no meaningful automated test suite; verify by building and, when UI or rendering changes, launching the app on an emulator or device and exercising the affected keys/display paths.

Respect pre-commit hooks. Do not weaken checks to pass them. Distinguish existing failures from regressions and report blocked checks.

## Git

- Commit verified functional milestones using atomic Conventional Commits.
- Stage only task-related changes and inspect the staged diff.
- Preserve user changes, existing branches and history.
- Never amend, force-push or rewrite history without explicit authorization.
- Never rely on stored Git identities or modify persistent Git identity configuration.
- Always supply author and committer identities explicitly through command-line parameters.
- Agent identity: `agent@<fqdn>`, resolved at execution time using `hostname -f`.
- User identity: jack23247@pm.me. Use only when explicitly requested.

Default agent commit:

```bash
git -c user.name="agent" \
    -c user.email="agent@$(hostname -f)" \
    commit -m "type(scope): description"
```

## Security

- Never commit or expose secrets, signing keys or build artifacts. The legacy Makefile references a signing keystore outside the repo; never commit it.
- Never commit generated firmware sources or downloaded archives into the patch directory.
- Preserve app-private storage for calculator state; never write outside `/data/data/<package>` or app assets.
- Never delete persistent data or perform destructive operations outside the repository without explicit authorization.

## Completion

Review the final diff and update `README.md`, `BUILDING.md` and `REPORT.md` where necessary.

Report changes, verification results, commits and outstanding limitations concisely. Never claim that failed or unexecuted checks passed.
