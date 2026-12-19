# Third-Party Notices — FM Runner Manager

This file inventories components considered or planned for distribution. It does not claim that any listed third-party binary is currently included in an APK.

## PRoot — candidate source pinned, not yet built

- Project: Termux Android PRoot fork, source tag `v5.1.107.105`.
- Source: https://github.com/termux/proot/archive/v5.1.107.105.zip
- Source archive SHA-256: `d41ccba799f2998b19f13b89cf1bcc756cdd1f264f8d74f41fbf6bcf77990971`.
- Termux package recipe: https://github.com/termux/termux-packages/blob/master/packages/proot/build.sh
- Recipe license declaration: GPL-2.0.
- Required dependency declarations in that recipe: `libandroid-shmem` and `libtalloc`.
- Binary files: none currently committed.
- Build status: source candidate identified; Android NDK build and loader layout are not yet implemented or tested.
- Compatibility risk: Termux PRoot issue #436 reports a persistent accept/ppoll stall with v5.1.107.91 and reproduces on v5.1.107.105 on an Android 16 ARM64 test device. The FM target device is Android 13/API 33, so applicability is unknown; require a concurrent-loopback-network regression test before release. Do not describe v5.1.107.105 as verified safe.
- Before release, inspect the source archive's exact COPYING/LICENSE files, retain copyright notices, record local patches, and publish the exact corresponding source and build instructions.

## talloc — candidate source pinned, licensing review open

- Project: Samba talloc 2.5.0.
- Source: https://www.samba.org/ftp/talloc/talloc-2.5.0.tar.gz
- Source archive SHA-256: `912afa237510ae542a7733998eb18a12bcda35ab6729c8e2ddb43e8d0ebab007`.
- Termux package recipe: https://github.com/termux/termux-packages/blob/master/packages/libtalloc/build.sh
- **Library license finding:** the `talloc.c` and `talloc.h` library notices state LGPL-3.0-or-later. Termux's package-level `TERMUX_PKG_LICENSE="GPL-3.0"` is broader package metadata and must not be used as a substitute for the library source notices. The archive's full file-by-file inventory still needs inspection before distribution.
- Linkage model: **NOT YET SELECTED**. The inspected Termux recipe explicitly creates and installs `libtalloc.a` (static archive); do not assume a shared `libtalloc.so` is available. If static linkage is selected, determine and provide the object files/relinking materials and other LGPL-3.0-or-later materials required for the exact distribution model. A shared-library build is an alternative only if it can be produced and verified from the pinned source.
- Binary files: none currently committed.

## libandroid-shmem — candidate source pinned, not yet built

- Project: Termux libandroid-shmem 0.7.
- Source: https://github.com/termux/libandroid-shmem/archive/refs/tags/v0.7.tar.gz
- Source archive SHA-256: `1e5ff8459bc0a8c229dd8a94b27d119987e09ef3414331c2b5ebfff20b98e867`.
- Termux package recipe declares BSD 3-Clause. Preserve the exact upstream license and copyright notices.
- Binary files: none currently committed.

## Android PRoot build scripts — evaluated, not imported

An alternative Android build-script repository was reviewed:

- Project: https://github.com/green-green-avk/build-proot-android
- Repository build-script license: MIT, Copyright (c) 2023 green-green-avk.
- Its scripts document PRoot 0.15_release and talloc 2.1.14. Those pins are legacy and are **not selected for FM release** without a separate compatibility/security review.
- No build scripts or binaries from this repository have been copied into FM Runner Manager.

If any portion of these MIT-licensed scripts is later copied, retain the complete MIT copyright and permission notice. The scripts' MIT license does not change the licenses of PRoot or talloc.

## Ubuntu ARM64 root filesystem — not yet built

The Ubuntu rootfs archive is not currently included. Before distribution, record the Ubuntu release, package manifest, package versions, package copyright/license metadata, and source locations. Preserve each package's notices as required by its license.

## Release checklist

- [ ] Confirm source tags and archive checksums against downloaded archives.
- [x] Confirm PRoot's GPL-2.0 `COPYING` and libandroid-shmem's BSD-3-Clause `LICENSE` from their pinned source tags.
- [x] Confirm talloc library headers declare LGPL-3.0-or-later; package-level Termux metadata says GPL-3.0 and is not the library's source-level notice.
- [ ] Inspect every compiled file in the talloc archive and settle the shared/static linkage model before linking; the inspected Termux recipe builds a static `libtalloc.a`, so relinking materials must be considered if that route is used.
- [ ] Reproduce or rule out PRoot issue #436 on the Android 13 target device with concurrent loopback requests.
- [ ] Pin the Android NDK version and all build dependencies.
- [ ] Preserve original copyright notices and include full applicable license texts.
- [ ] Include corresponding source, local patches, build scripts, and relinkable materials where required.
- [ ] Record binary SHA-256 values and the exact APK/runtime release that contains them.
- [ ] Make corresponding source and notices accessible to every recipient of the binary distribution.
- [ ] Re-run the checklist whenever a component version or build configuration changes.

The user has explicitly approved PRoot inclusion subject to these license and source obligations. This is a project authorization, not a legal opinion.
