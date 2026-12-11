# PRoot (bundled binaries)

`app/src/main/jniLibs/<abi>/libproot.so` and `libproot-loader.so` are PRoot executables for
Android (arm64-v8a, armeabi-v7a, x86_64, x86). They are built from source by
[`third_party/proot/build.sh`](build.sh), which the workflow
`.github/workflows/proot-build.yml` runs with the Android NDK; the workflow commits the
result together with [`BUILD-INFO.txt`](BUILD-INFO.txt) (PRoot tag and commit, NDK version,
SHA-256 of every binary).

| Component | Version | License | Source |
|-----------|---------|---------|--------|
| PRoot (Termux fork) | tag and commit in `BUILD-INFO.txt` | **GNU GPL, version 2** (the `COPYING` file of the source repository) | <https://github.com/termux/proot> |
| talloc (linked statically into `libproot.so`) | 2.5.0 | **LGPL-3.0-or-later** ([`talloc/LICENSE`](talloc/LICENSE)) | [`talloc/`](talloc): `talloc.c`, `talloc.h`, `lib/replace/replace.h` from <https://www.samba.org/ftp/talloc/talloc-2.5.0.tar.gz> |

Changes made by the build, all visible in `build.sh`:

- `#include <string.h>` is prepended to `src/extension/ashmem_memfd/ashmem_memfd.c` (the NDK
  headers do not pull it in indirectly);
- talloc is compiled from its single source file with `talloc-config.h` in place of its
  configure step;
- the PRoot loader is kept as a separate file and the two files are renamed to `lib*.so` so
  that the Android package installer extracts them next to the app's native libraries.

The build recipe and `talloc-config.h` are adapted from `native/build.sh` of the Buddy project
(<https://github.com/ghorbelhamdi/buddy-android>, Apache-2.0).

PRoot is free software, copyright STMicroelectronics and contributors. HeroesGPT runs it as a
separate process (`LinuxSandbox.java`); it is not linked into the app. To rebuild the binaries
with a modified PRoot or talloc, edit the sources referenced above and run `build.sh` with
`ANDROID_NDK_HOME` set.

Earlier revisions of this branch shipped prebuilt PRoot 0.15 binaries from
<https://github.com/green-green-avk/build-proot-android>. They were replaced because that
build answers `ENOSYS` for `dup2` under the Android app seccomp filter on x86_64, which breaks
every shell redirection in the guest.

The Alpine Linux root filesystem is **not** stored in this repository: the app downloads the
official `alpine-minirootfs-3.21.3-<arch>.tar.gz` on first use and verifies its SHA-256.
