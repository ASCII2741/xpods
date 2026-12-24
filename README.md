<p align="center">
  <img src="./imgs/xpods-banner.png" alt="Xpods: your AirPods, fully featured on Android" />
</p>

<p align="center">
  <a href="https://github.com/ASCII2741/xpods/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/ASCII2741/xpods?include_prereleases&label=release" /></a>
</p>

# Xpods

**Xpods brings the AirPods features Apple keeps for its own devices to Android, and adds Android-native versions of the features Apple only offers on the iPhone.** It speaks the AirPods' own Bluetooth control protocol, so on Android 17 most features work without root.

**Every feature is free.** There are no purchases, no license keys and nothing locked. If Xpods is useful to you, you can [support it](#support-xpods).

**[Download the latest version](https://github.com/ASCII2741/xpods/releases/latest)** · [How to install](#download-and-install)

## Highlights

- **Full AirPods Pro 3 support:** model detection, the AirPods' own feature list, battery for buds and case, every listening mode, Adaptive Audio, Conversation Awareness, Personalized Volume, Hearing Protection.
- **A home for every day:** battery with the time left, the listening mode and your tools on one screen. The connection notification shows the listening mode too, with buttons to change it.
- **Routines:** switch the listening mode or Conversation Awareness during calls, when you take one AirPod out or when you put them in. After a call, or when the second AirPod is back in, Xpods changes it back.
- **Your own stem controls:** choose what a double press, a triple press and press-and-hold do on each AirPod, from skipping a track to hearing the battery level.
- **Battery and usage:** how long the battery will last, measured on your own AirPods, and how long you wore them each day.
- **Sleep timer and equalizer presets.**
- **Several pairs:** all your AirPods in one list, each with its own settings.
- **Heart rate** from the AirPods Pro 3 sensor, with live alerts and workouts saved to Health Connect.
- **Studio-quality recording** from the AirPods microphone, with a recordings library.
- **Camera remote:** press a stem to take a photo or start and stop a video.
- **Announce Notifications:** hear new notifications, nod to mark them read, shake to dismiss.
- **Head gestures for calls**, including calls in VoIP apps.
- **Live transcription** through the AirPods microphone, with translation where the phone offers on-device translation.
- **Find your AirPods:** play a sound, see when and where they were last connected, get a left-behind alert, follow a signal meter.
- **Everyday polish:** low-battery alerts, Quick Settings tiles, launcher shortcuts, reliable background auto-connect, an in-app hearing check, and a Diagnostics screen.
- **Private by design:** no analytics, no accounts, and pairing keys, serial numbers and Bluetooth addresses are never written to logs.

## Feature availability

The table describes support across builds.

| Feature | Status | Notes |
| --- | --- | --- |
| Listening modes: Off, Transparency, Adaptive, Noise Cancellation | ✅ | Includes noise control with one AirPod |
| Battery for left, right and case | ✅ | Case level also read from the case's own Bluetooth advert |
| Ear detection, auto play/pause | ✅ | |
| Conversation Awareness, Personalized Volume, Adaptive Audio strength | ✅ | |
| Press-and-hold actions, listening-mode cycle, call controls | ✅ | |
| Stem controls: double press, triple press and press-and-hold for each AirPod | 🧪 | A single press stays Play/Pause |
| Routines for calls, one AirPod out and putting them in | 🧪 | |
| Time left, daily usage, time per listening mode | 🧪 | Measured on the phone and kept there |
| Sleep timer | 🧪 | Shown as a Live Update on Android 16 and later |
| Equalizer with presets | 🧪 | |
| Several pairs (My AirPods) | 🧪 | |
| Automation intents for Tasker and similar apps | 🧪 | See [docs/automation.md](./docs/automation.md) |
| Press speed, hold duration, tone volume, swipe for volume | ✅ | |
| Microphone side, rename, firmware and serial info | ✅ | |
| Hearing Protection | ✅ | |
| Optimized (dynamic) charging, sleep detection toggle | ✅ | |
| Heart rate (live) | 🧪 | AirPods Pro 3 on FOSS |
| Heart rate in Health Connect, workouts | 🧪 | Android 14+ on FOSS |
| Studio-quality recording and recordings library | 🧪 | |
| Camera remote | 🧪 | In-app camera, Quick Settings tile and shortcut |
| Head gestures for phone and VoIP calls | 🧪 | |
| Announce Notifications | 🧪 | FOSS |
| Live transcription and translation | 🧪 | Translation needs on-device translation support on the phone |
| Find: play sound, last seen, left-behind alert, signal meter | 🧪 | Not Apple's Find My network |
| Low-battery alerts | 🧪 | |
| Quick Settings tiles and launcher shortcuts | 🧪 | |
| Background auto-connect (Companion Device Manager) | 🧪 | |
| In-app hearing check | 🧪 | Not a medical test; results can become a custom EQ |
| Hearing Aid, Transparency customization, Loud Sound Reduction | 🔒 | Needs the VendorID hook (root) |
| Two-device takeover | 🔒 | Needs the VendorID hook (root) |
| Ear-tip fit test, case speaker, Media Assist | 📡 | Protocol not yet known |
| Find My network, Precision Finding, Siri, Audio Sharing, firmware updates | 🚫 | Need Apple's servers or Apple-only hardware |

| Symbol | Meaning |
| --- | --- |
| ✅ | Works and tested on real AirPods |
| 🧪 | New in Xpods: built and unit-tested, hardware testing in progress |
| 🔒 | Needs root ([VendorID hook](#vendorid-hook)) |
| 📡 | Needs protocol research (a capture from an Apple device) |
| 🚫 | Not possible on Android |

## Requirements

- Android 13 or later for FOSS, Android 16 or later for Play.
- **Root is not needed** on Android 17, on Pixel phones with Android 16 QPR3, and on ColorOS/OxygenOS 16 and realme UI 7.0. Older Android versions need root with Xposed to work around a bug in Android's Bluetooth stack. See [android/README.md](./android/README.md).
- Tested on a Samsung Galaxy S25 Ultra (Android 17, not rooted) with AirPods Pro 3 (firmware 9).

## Download and install

1. On your phone, open the **[latest release](https://github.com/ASCII2741/xpods/releases/latest)** and download the file ending in `-release.apk` (for example `Xpods-FOSS-v2.0.0-200000301-release.apk`).
2. Open the downloaded file. If Android asks, allow your browser or file manager to install unknown apps, then tap **Install**.
3. If Google Play Protect warns that the app is unknown, tap **More details** and then **Install anyway**. Xpods is not on the Play Store, so Play Protect does not know it yet.
4. Open Xpods, allow the Bluetooth and notification permissions, and connect your AirPods.

**Updating:** download the newer `-release.apk` and install it over the old one. Your settings are kept.

**Checking the download (optional):** every release is signed with the same key. Its certificate SHA-256 is `8d9971365b68a166f947714d3c269e10b0dd1704bf84fcd4587a53117474bde7`. You can compare it with `apksigner verify --print-certs` or an app such as AppVerifier.

**Root module (optional):** rooted phones can also flash the `-release.zip` from the same release in Magisk or KernelSU to run Xpods as a system app. See [android/README.md](./android/README.md#as-a-system-app-root-module) for what it adds, and for troubleshooting.

## Build from source

```sh
cd android
./gradlew :app:assembleFossDebug :app:testFossDebugUnitTest
```

Needs JDK 21 and the Android SDK (compileSdk 37). The APK is written to `android/app/build/outputs/apk/foss/debug/`. For a release APK, select `fossRelease` in Android Studio or run `./gradlew :app:assembleFossRelease` with local signing configured.

## VendorID hook

Some features only work when the phone identifies itself to the AirPods as an Apple device (Bluetooth Device ID vendor `0x004C`). Android does not let regular apps change that, so these features need root and the Xposed module. Enable "Act as Apple device" in Xpods' settings; it appears only when the module is active.

## Privacy

Xpods has no analytics, no accounts and no servers, and its own code never connects to the internet; links you tap open in your browser. Neither the FOSS nor the Play build has the internet permission. Data stays on your phone: heart-rate readings are written to Health Connect only when you allow it, recordings stay in the app until you share them, and notification text and recognised speech are never stored. Pairing keys, serial numbers and Bluetooth addresses are redacted from logs and excluded from backups.

The full policy is in [PRIVACY.md](./PRIVACY.md).

## Support Xpods

Xpods is free, with every feature included. If it is useful to you, you can [buy me a coffee](https://buymeacoffee.com/ascii2741). Tips are voluntary and unlock nothing.

## Credits

Xpods draws on the work of these researchers and developers.

- [@tyalie](https://github.com/tyalie) for the first documentation of the protocol ([AAP-Protocol-Definition](https://github.com/tyalie/AAP-Protocol-Defintion)).
- [@pabloaul](https://github.com/pabloaul) for the Wireshark dissector ([apple-wireshark](https://github.com/pabloaul/apple-wireshark)).
- [@rithvikvibhu](https://github.com/rithvikvibhu) and the lagrangepoint folks for the hearing aid research.
- [@devnoname120](https://github.com/devnoname120) for the first root patch.
- [Inter](https://rsms.me/inter/) by Rasmus Andersson, the app's typeface, used under the SIL Open Font License 1.1 ([license](./licenses/Inter-OFL.txt)).

See [third-party notices](./THIRD_PARTY_NOTICES.md) for the original source credits, copyright notices and licenses.

## License

```
Xpods - your AirPods, fully featured on Android
Copyright (C) 2026 ASCII2741 and Xpods contributors

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
any later version.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with this program.  If not, see <https://www.gnu.org/licenses/>.
```

## Trademark notice

AirPods, AirPods Pro, AirPods Max and the AirPods logo are trademarks of Apple Inc. Xpods is not affiliated with or endorsed by Apple Inc.
