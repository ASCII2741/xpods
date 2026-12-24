# Automation

An automation app (Tasker, MacroDroid and similar) or a script can change the listening mode and
Conversation Awareness by sending Xpods a broadcast intent.

| Action | Extra | Effect |
| --- | --- | --- |
| `io.github.ascii2741.xpods.SET_ANC_MODE` | `mode`, an integer | Sets the listening mode. Without the extra, changes to the next mode. |
| `io.github.ascii2741.xpods.CONVO_DETECT` | `enabled`, a boolean | Turns Conversation Awareness on (`true`) or off (`false`). Without the extra, does nothing. |

Send the intent as a broadcast and leave the class (component) empty. Xpods registers its receiver
when it starts, so an intent addressed to a class never arrives.

## Listening mode

| `mode` | Listening mode |
| --- | --- |
| `1` | Off |
| `2` | Noise Cancellation |
| `3` | Transparency |
| `4` | Adaptive |

```sh
adb shell am broadcast -a io.github.ascii2741.xpods.SET_ANC_MODE --ei mode 3
```

- A mode your AirPods do not have is ignored. So is Off while Off Listening Mode is turned off in
  Xpods, and a `mode` that is not an integer.
- The next mode follows the order Off, Transparency, Adaptive, Noise Cancellation, among the modes
  selected under **Controls** > **Listening modes** in Xpods. That list is there while a press is
  set to **Change listening mode**; AirPods Max and AirPods Pro 1 do not have it. Without a
  selection, the cycle uses the modes your AirPods report, or else every mode they have except Off.
- AirPods refuse a listening-mode change while neither of them is in an ear (measured on AirPods
  Pro 3).

## Conversation Awareness

```sh
adb shell am broadcast -a io.github.ascii2741.xpods.CONVO_DETECT --ez enabled true
```

`enabled` must be a boolean. Any other type, such as the text `true`, counts as `false` and turns it
off.

## Limits

- The intents work only while the Xpods service is running and your AirPods are connected to it.
  Otherwise they are dropped: nothing is kept for later, and the sender gets no error.
- **Any app on the phone can send these intents.** They need no permission, Xpods does not check who
  sent them, and there is no setting that turns them off. They can change the listening mode and
  Conversation Awareness, nothing else.
- There are no outgoing events: Xpods has no intent of its own that tells other apps about a
  connection, a battery level or a listening mode.
