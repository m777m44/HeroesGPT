# PRoot (bundled binaries)

`app/src/main/jniLibs/<abi>/libproot.so`, `libproot-loader.so` and `libproot-loader32.so`
are unmodified prebuilt PRoot 0.15 executables for Android, taken from
<https://github.com/green-green-avk/build-proot-android> (`packages/proot-android-<arch>.tar.gz`,
commit `01f83b8841358450c78333d1b33ab30d4943bec4`). They are only renamed so that the Android
package installer extracts them next to the app's native libraries:

| Archive member                 | File in this repository   |
|--------------------------------|---------------------------|
| `root/bin/proot`               | `libproot.so`             |
| `root/libexec/proot/loader`    | `libproot-loader.so`      |
| `root/libexec/proot/loader32`  | `libproot-loader32.so`    |

PRoot is free software, copyright STMicroelectronics and contributors, distributed under the
**GNU General Public License, version 2** (the full text is the `COPYING` file of the source
repository below).
Complete corresponding source code: <https://github.com/green-green-avk/proot> (a fork of
<https://github.com/termux/proot> / <https://github.com/proot-me/proot>). It is statically
linked with talloc (LGPL-3.0-or-later, <https://talloc.samba.org/>). The build scripts are
MIT licensed (c) 2023 green-green-avk.

HeroesGPT runs PRoot as a separate process (`LinuxSandbox.java`); it is not linked into the app.

The Alpine Linux root filesystem is **not** stored in this repository: the app downloads the
official `alpine-minirootfs-3.21.3-<arch>.tar.gz` on first use and verifies its SHA-256.
