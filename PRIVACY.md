# Xpods Privacy Policy

Effective date: December 24, 2026

Xpods brings AirPods features to Android. This policy explains how the FOSS and
Google Play builds handle your information.

Xpods is independent and is not affiliated with or endorsed by Apple.

## Summary

- Xpods has no accounts, no servers, no analytics, no advertising and no crash reporting.
- The developer does not receive any data from the app.
- Xpods' own code never connects to the internet.
- Everything the app stores is kept in its private storage on your phone and is excluded
  from Android cloud backup and device-to-device transfer.
- Data leaves your phone only when you choose to send it (sharing a recording or log,
  writing an email, opening a GitHub issue), when you turn on Health Connect, or through
  the system and store services described below.

## Internet access

- Neither the FOSS nor the Play build has the Android internet permission, so the app
  cannot make network connections.
- **Play build:** the app includes Google Play In-App Review, which asks the Google Play
  app on your phone to show its rating prompt. Google Play handles that prompt under
  Google's privacy policy.
- Links you tap (GitHub, or the optional Buy Me a Coffee page) open in your browser or
  another app.

## What Xpods stores on your phone

| Data | Why | Where | How to delete |
| --- | --- | --- | --- |
| Your settings and feature choices | To remember how you set up the app | App-private settings | Clear app storage or uninstall |
| AirPods details: name, model, firmware and hardware version, serial numbers, Bluetooth addresses | To recognise and show your AirPods | App-private settings | Clear app storage or uninstall |
| AirPods pairing keys | To read the encrypted battery and status information your AirPods broadcast | App-private settings | Clear app storage or uninstall |
| Your phone's Bluetooth address | Needed by the AirPods protocol for connection and audio switching | App-private settings | Clear app storage or uninstall |
| Apps chosen for Announce Notifications (FOSS) | To know which notifications to read aloud | App-private settings | Untick the apps, or clear app storage |
| Heart-rate alert limits, workout type and maximum heart rate (FOSS) | To apply your preferences | App-private settings | Clear app storage or uninstall |
| Last seen, for each of your AirPods: time, battery levels, in-ear or in-case state | Find AirPods and My AirPods | App-private file | "Forget last seen" |
| Usage history of up to 30 days: time your AirPods were in your ears per day and per listening mode, and how fast their battery drains. Older days are deleted the next time you wear your AirPods. No audio, no apps, no location. Always measured while your AirPods are connected | To show Battery and usage and the time left | App-private file and settings | "Clear usage history" |
| One hearing-check result, only if you tap "Keep result" | To show it again later | App-private file | "Delete kept result" |
| Saved microphone recordings | Because you tapped Save | App-private folder | Delete in Recordings |
| Troubleshooting log files (rooted phones only) | Because you started a log capture | App-private folder | Clear app storage or uninstall |

None of the items above is included in Android cloud backup or device-to-device transfer.
As a result, they are not restored on a new phone or after a reset.

Photos and videos you take with the Xpods camera are the exception: they are saved to
your gallery (DCIM/Xpods), outside the app, and are handled like your other photos,
including by any photo backup you use. Xpods adds no location information to them.

## Features

### Bluetooth and your AirPods
Xpods uses Bluetooth to find, connect to and control your AirPods. Its Bluetooth scan is
declared to Android as not used for location, and Xpods never requests location access.
To stay connected it runs a foreground service with a notification and can restart after
the phone boots or the app is updated. If you turn on "Keep connected in background",
Xpods registers your AirPods with Android as a companion device so Android can start the
service when they connect.

### Phone calls
Xpods observes whether the phone is ringing, in a call or idle, and can answer or end a
call when you use the AirPods controls, including with head gestures. Xpods does not read
phone numbers, contacts or call history.

Routines look only at the phone's audio mode: ringing, in a call or not in a call. This
needs no permission and includes calls in other apps. It does not show Xpods which app is
used or who is calling.

### Heart rate (FOSS)
Heart-rate readings from your AirPods are kept in memory only, to show your current heart
rate, measurement and workout statistics, and the alerts you set. Xpods does not save
readings and does not write them to logs.

### Health Connect (FOSS)
Only after you turn on "Save to Health Connect", Xpods writes to Health Connect:

- heart rate measured by your AirPods, as one record per minute of measuring;
- workouts you record in Xpods, with start time, end time and type.

Each record names your AirPods model as the source device. Xpods requests write
permission only and never reads from Health Connect. Health data is used solely to
provide this feature; it is not used for advertising, not sold, and not transferred by
Xpods to anyone. Which other apps can read it is your choice in Health Connect, where you
can also delete it. To stop, turn the switch off or remove the permission in Health
Connect.

### Microphone recordings
The AirPods recorder uses the AirPods microphone only while you are recording. Audio in
progress is held in a temporary file that is deleted when you close the recorder unless
you tap Save. Saved recordings stay in the app and leave the phone only when you share
them.

### Camera
The camera is used only while the Xpods camera screen is open. Videos include sound only
when "Record sound" is on and microphone access is allowed.

### Announce Notifications (FOSS)
If you grant notification access, Xpods reads new notifications from the apps you choose
aloud through your AirPods. It also supports head gestures to answer or decline calls
from other apps. Notification text is passed to your phone's text-to-speech engine to
be spoken. Xpods holds it in memory only for as long as that takes and never logs, saves
or sends it. To avoid repeats, a fingerprint of recently announced notifications is kept
in memory only. To build the app list, Xpods looks at which apps are installed; only the
apps you tick are saved. The Play build does not contain this feature.

### Live Translation
Speech recognition, translation and speech output run only while the Live Translation
screen is open, using the services built into your phone. Xpods uses the on-device speech
recogniser when one exists; otherwise it uses the phone's default speech service and asks
it to work offline. These services are provided by your phone's maker or by Google and
follow their own privacy policies. Xpods does not save or log audio or text, and the
transcript is cleared when you leave the screen.

### Find AirPods
When your AirPods disconnect, Xpods saves the time, their battery levels and whether they
were in your ears or in the case, separately for each of your AirPods. No location is
recorded. If you enable the left-behind alert, Xpods posts a notification when they do not
reconnect shortly afterwards.

### Hearing Check
Answers and results are kept in memory and discarded when you leave the check. A result
is stored only when you tap "Keep result". The hearing check is not a medical test.

### Logs and diagnostics
- The Diagnostics screen keeps a short log of Bluetooth messages in memory only. Keys,
  serial numbers, names, addresses, sensor readings and microphone audio are removed
  before a message enters the log. It leaves the app only if you copy it.
- On rooted phones, Troubleshooting can capture system Bluetooth logs to a file in the
  app. These files can contain Bluetooth addresses. They stay on the phone unless you
  share or export them.
- Like any app, Xpods writes technical messages to Android's system log, which other
  apps cannot read.

### Root module (optional)
If you install the optional root module, Xpods runs with additional system permissions
and its companion module stores one on/off setting ("Act as Apple device") where the
phone's Bluetooth system can read it. No personal data is involved.

## Purchases and donations

Xpods has no in-app purchases. Every feature is free in every build, and nothing is
locked.

- **Buy Me a Coffee (FOSS build):** the home screen, App Settings and the What's new screen
  have an optional link for a voluntary tip.
  It opens Buy Me a Coffee in your browser. Any tip is handled by Buy Me a Coffee under
  its own privacy policy; Xpods itself handles no payment data, and the developer
  receives only what that platform shares.
- **Google Play (Play build):** Xpods may show Google Play's in-app rating prompt, which
  is operated by Google.

## Contacting the developer

Nothing is sent automatically.

- **Email** (only when the app offers Email support): the contact form opens your email
  app with a draft containing your message, your phone's manufacturer, model and Android
  build, whether the root module is active, and the Xpods version and build. You can edit
  or remove any of it before sending.
- **GitHub issues:** the issue form is pre-filled with the Xpods version, install source,
  phone model and Android build. Issues are public and subject to GitHub's privacy
  policy.

Messages you send are used only to reply to you and fix problems.

## Permissions

| Permission | Used for |
| --- | --- |
| Bluetooth (connect, scan, advertise) | Finding, connecting to and controlling your AirPods. The scan is not used for location. |
| Notifications | The connection notification, battery, heart-rate and left-behind alerts, the sleep timer's countdown |
| Promoted notifications | Showing the sleep timer's countdown in the status bar |
| Keep the phone awake | Only until a sleep timer you started ends |
| Foreground service, run at startup, companion device | Staying connected in the background |
| Phone state, answer calls | Knowing when a call is ringing or active; answering and ending calls from the AirPods |
| Microphone | AirPods recorder, Live Translation, sound in videos |
| Camera | The camera remote screen |
| Display over other apps | The connection popup, and opening the digital assistant from a stem press |
| Modify audio settings | Volume and audio routing features |
| Health Connect: write heart rate, write exercise (FOSS) | Saving measurements and workouts when you turn that on |
| Notification access (FOSS) | Announce Notifications and call gestures for other apps |
| System-level Bluetooth and phone permissions | Take effect only with the optional root module |

You can refuse or withdraw any permission in Android settings. Only the related feature
stops working.

## Your choices

- Turn any feature off in the app, or withdraw its permission in Android settings.
- Delete individual items as described in the table above.
- Delete everything by clearing the app's storage or uninstalling Xpods. Photos and
  videos in your gallery and data already written to Health Connect are managed in those
  apps.

Because the developer holds none of your data, there is nothing to request, correct or
delete on the developer's side, apart from messages you chose to send.

## Children

Xpods is not directed at children and does not knowingly collect information from anyone.

## Changes to this policy

Changes are published in this file and in the app, with a new effective date.

## Contact

Questions about this policy: https://github.com/ASCII2741/xpods/issues
