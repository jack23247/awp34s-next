# awp34s-next

WP 34s Calculator Port to Android

<img src="doc/awp34s-a2.jpg" alt="Screenshot" width="200"/>

Port of the the WP 34s calculator firmware/emulator to Android.
Signed APKs are provided for your convenience under Releases.

## Useful Links

- [WP34s Beginner's Guide](https://pilotfiber.dl.sourceforge.net/project/wp34s/doc/WP_34S_Beg_Guide.pdf)
- [WP34s Manual](https://deac-ams.dl.sourceforge.net/project/wp34s/doc/Manual_wp_34s_3_1.pdf")
- [Original building instructions](https://raw.githubusercontent.com/jack23247/awp34s/refs/heads/master/BUILDING.md)

## Building

You'll need Android Studio and a host C toolchain (the firmware build runs code generators).

1. Get the firmware submodule: `git submodule update --init` (or clone with `--recursive`)
2. Navigate to `patch/` with the integrated terminal and run `./apply_patch`
3. Build the application
4. Profit

For a signed release APK run `./build-signed` (needs local signing
material — see the "Signed release builds" section of `BUILDING.md`).

See `BUILDING.md` for details and the firmware revision policy.

## Acknowledgements

All of the code is released under the GPLv3 license.

This is a fork of [Pablo Martín Medrano's port](https://github.com/odkq/awp34s). Thanks to him and the original authors for their hard work!
