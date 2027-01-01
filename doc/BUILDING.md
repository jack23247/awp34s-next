# Building awp34s-next from source

## Requirements

- git (the firmware comes from a git submodule)
- Android Studio with:
  - Android SDK, platform API 35
  - NDK 27.2.12479018
  - Build-tools 36.0.0
  - A JDK (Android Studio bundles one; for command-line builds set
    `JAVA_HOME` to JDK 17+)
- A host C toolchain and `make` — the firmware Makefile builds code
  generators (consts, fonts, catalogues). On Debian/Ubuntu:
  `apt-get install build-essential libncurses-dev`

## Getting the firmware

The upstream WP 34s firmware is maintained in the `wp34s/` submodule, a
mirror of the SourceForge SVN repo where 1 revision = 1 commit = 1 tag
(e.g. tag `r3928`). The revision this app builds against is pinned twice:

- the submodule pointer in this repo
- `patch/WP34S_REVISION`, which `apply_patch` verifies

After a fresh clone:

```bash
git submodule update --init
```

## Preparing and building

The Gradle build prepares the firmware sources on its own: the
`prepareFirmware` task runs `patch/apply_patch` whenever the submodule
revision or the patch overlays change (state tracked in a stamp under
`app/build/`). A fresh clone therefore only needs:

```bash
git submodule update --init
./gradlew assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`. Android Studio works
as usual: open the project and hit Build — the firmware preparation runs
inside the build.

To prepare manually, e.g. while iterating on the patch overlays:

```bash
cd patch
./apply_patch        # copies firmware sources, runs the code generators,
                     # applies the Android patch overlays
cd ..
```

`apply_patch` also replaces the generated `revision.h`: the upstream
`create_revision` generator asks `svnversion`/`git-svn` for the build
number, and the git mirror has neither (it would write rev 0). The pinned
revision from `WP34S_REVISION` is injected instead, so the firmware's
version display (VERS menu) reports the real number.

No network access to SourceForge is needed at build time — everything
comes from the submodule.

## Signed release builds

`./build-signed` (or `make signed`) runs `assembleRelease` and verifies the
result with `apksigner`. Without signing material it fails with a pointer to
this section; with it, the signed APK lands in
`app/build/outputs/apk/release/app-release.apk`.

To publish a release, run `./publish-release.sh [tag]` (tag defaults to the
`versionName` in `app/build.gradle`): it builds the signed APK, creates the
tag on HEAD, writes release notes from the conventional commits since the
previous tag (`release-notes.sh`) and publishes a GitHub release with the
APK attached via the `gh` CLI. Commit everything first — the script refuses
to run on a dirty tree so the release matches the tagged commit.

Signing material comes from either:

- a `../keystore.properties` file at the repo root (gitignored — never commit
  it, and keep the keystore itself out of the repo), or
- the `WP34S_KEYSTORE`, `WP34S_STORE_PASSWORD`, `WP34S_KEY_ALIAS` and
  `WP34S_KEY_PASSWORD` environment variables (these take precedence).

`../keystore.properties` format (paths are relative to the repo root):

```properties
storeFile=../keystore/awp34s-next.jks
storePassword=...
keyAlias=awp34s-next
keyPassword=...
```

To create a fresh keystore (RSA 2048 / SHA256withRSA is a safe default):

```bash
keytool -genkeypair -v -keystore ../keystore/awp34s-next.jks \
    -alias awp34s-next -keyalg RSA -keysize 2048 -validity 10000
```

Keep the keystore and its passwords safe: losing them means losing the
ability to ship updates that install over previously released builds.

## Upgrading the firmware revision

1. `git -C wp34s fetch --tags` and inspect what changed:
   `git -C wp34s diff r3928 rNNNN`
2. `git -C wp34s checkout rNNNN` and update `patch/WP34S_REVISION`
3. `./clean_patch && ./apply_patch` — if an overlay hunk no longer applies,
   rebase it (see `patch/PROCEDURE`)
4. Rebuild and smoke-test the app
5. Commit the new submodule pointer, `WP34S_REVISION` and any rebased
   overlays together

## Modifying the firmware patches

All Android-specific changes to the firmware live in the patch overlays
(`PATCH`, `lcd.c.diff`, `lcd.h.diff`, `makefile.diff`) — never in fetched
or copied files. The workflow is documented in
`patch/PROCEDURE`.

Note: the firmware mirror stores all text files as CRLF; `apply_patch`
passes `--ignore-whitespace` to `patch` so overlays with mixed line
endings apply cleanly.
