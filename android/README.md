## Root requirement

Whether Xpods needs root depends on your phone's Android version and on which features you want:

- **No root needed** for most features on Android 17, on Pixel phones with Android 16 QPR3 (with the latest Google Play system update), and on ColorOS/OxygenOS 16 and realme UI 7.0. Xpods was tested without root on a Samsung Galaxy S25 Ultra running Android 17.
- **Root with Xposed** is needed on older Android versions, because of a bug in Android's Bluetooth stack that blocks the connection the AirPods use for their settings. [The bug is tracked here](https://issuetracker.google.com/issues/371713238); please don't comment on that thread.
- **Root is always needed** for features that use the [VendorID hook](../README.md#vendorid-hook): Hearing Aid, Transparency customization, Loud Sound Reduction and two-device takeover.

> [!IMPORTANT]
> The Xposed workaround is not guaranteed to work on every device.

## Installation

### GitHub Releases

Download the APK (or the root-module zip) from [GitHub Releases](https://github.com/ASCII2741/xpods/releases/latest).

### As a system app (root module)

The optional root module installs Xpods as a system app with privileged Bluetooth permissions, so it can:

- show AirPods battery in system settings and widgets,
- show the AirPods icon in system settings (Xposed is also needed for this),
- switch audio to the phone speaker when you are not wearing your AirPods.

Xpods works without the module; it only adds these extras.

## Troubleshooting

- Ensure the correct scope is set in LSPosed/Vector.
- Ensure no root-hiding module prevents the hook from loading into the Bluetooth app.
- Restart your phone after confirming the scope.
- Open **Diagnostics** in the app to see what your AirPods report and which features they support.

## Notes

- Recent AirPods firmware requires the "Off listening mode" option to be enabled before you can switch to Off, because loud sounds are not reduced in that mode.
- After renaming your AirPods in the app, re-pair them with your phone for Android to show the new name.
