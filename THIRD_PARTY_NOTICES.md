# Third-Party Notices — FM Runner Manager

This file is an inventory for components considered or planned for distribution. It does not claim that any listed third-party binary is currently included in an APK.

## PRoot — planned, not yet bundled

- Project: PRoot (Android-compatible ARM64 build)
- License: GPL-2.0 family; the exact SPDX identifier and copyright notices must be copied from the pinned source revision before release.
- Source revision: **NOT YET PINNED**
- Binary files: none currently committed.
- Corresponding source/build scripts/patches: must be included or made available with the exact release.
- FM modifications: none packaged yet.

## talloc — planned dependency, not yet bundled

- Project: Samba talloc
- License: LGPL; exact version and SPDX identifier must be confirmed from the pinned source archive.
- Source revision and checksum: **NOT YET PINNED**
- Linkage model: **NOT YET SELECTED**. If statically linked, include the relinkable materials required by the applicable LGPL version; if dynamically linked, preserve the replaceability and notice requirements.
- Binary files: none currently committed.

## Android PRoot build scripts — evaluated, not imported

An Android PRoot build-script repository was reviewed as a possible build recipe:

- Project: https://github.com/green-green-avk/build-proot-android
- Repository build-script license: MIT, Copyright (c) 2023 green-green-avk.
- Its scripts document PRoot 0.15_release and talloc 2.1.14. Those pins are legacy and are **not approved as FM release versions** without a separate compatibility/security review.
- No build scripts or binaries from this repository have been copied into FM Runner Manager.

If any portion of these MIT-licensed scripts is later copied, retain the complete MIT copyright and permission notice. The scripts' MIT license does not change the licenses of PRoot or talloc.

## Ubuntu ARM64 root filesystem — not yet built

The Ubuntu rootfs archive is not currently included. Before distribution, record the Ubuntu release, package manifest, package versions, package copyright/license metadata, and source locations. Preserve each package's notices as required by its license.

## Release checklist

- [ ] Pin exact source repositories, tags/commits, and source archive SHA-256 values.
- [ ] Confirm SPDX identifiers and preserve original copyright notices.
- [ ] Include full applicable GPL/LGPL/MIT license texts.
- [ ] Include corresponding source, local patches, build scripts, and relinkable materials where required.
- [ ] Record binary SHA-256 values and the exact APK/runtime release that contains them.
- [ ] Make the corresponding source and notices accessible to every recipient of the binary distribution.
- [ ] Re-run the checklist whenever a component version or build configuration changes.

The user has explicitly approved PRoot inclusion subject to these license and source obligations. This is a project authorization, not a legal opinion.
