# Third-party notices

Xpods is licensed under the GNU General Public License v3.0 or later (see [LICENSE](./LICENSE)). It includes or is derived from the following third-party work.

## Original Android code

Xpods began as a fork of [LibrePods](https://github.com/librepods-org/librepods) by [@kavishdevar](https://github.com/kavishdevar) and its contributors. The AirPods protocol implementation, Bluetooth connection service, native hook, app architecture and parts of the user interface derive from that project.

The original code is licensed under the [GNU General Public License, version 3 or later](./LICENSE). Each source header that refers to an original notice identifies the applicable year below.

- Copyright (C) 2025 LibrePods contributors
- Copyright (C) 2026 LibrePods contributors

ASCII2741 and Xpods contributors modified the Android app in 2026. The Xpods copyright line covers their contributions.

The `android/rewrite` branch informed the Bluetooth packet formats, microphone stream, charging case data and head tracking. The heart-rate parser and tests use AirPods Pro 3 packet captures from [issue #702](https://github.com/librepods-org/librepods/issues/702).

LibrePods and its logo belong to the LibrePods project. Xpods is not affiliated with or endorsed by that project.

## Icons

| Icons | License | Files |
| --- | --- | --- |
| [Material Symbols](https://fonts.google.com/icons) by Google | Apache License 2.0 ([text](./licenses/Apache-2.0.txt)) | `android/app/src/main/res/drawable` (`conversational_awareness`, `smartphone`, `ic_power`, `close`, `ic_bluetooth`, `ic_undo`) |
| [Material Icons](https://fonts.google.com/icons) by Google | Apache License 2.0 ([text](./licenses/Apache-2.0.txt)) | `android/app/src/main/res/drawable` (`ic_save`) |

## Bundled fonts

| Font | License | File |
| --- | --- | --- |
| [Inter](https://rsms.me/inter/), Copyright (c) 2016 The Inter Project Authors | SIL Open Font License 1.1 ([text](./licenses/Inter-OFL.txt)) | `android/app/src/main/res/font/inter.ttf` |

## Libraries

The Android app's library dependencies and their licenses are shown in the app under **App Settings > Open source licenses** and are declared in `android/gradle/libs.versions.toml`.

## Trademarks

AirPods, AirPods Pro and AirPods Max are trademarks of Apple Inc. Xpods is not affiliated with or endorsed by Apple Inc.
