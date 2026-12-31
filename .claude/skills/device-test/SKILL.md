---
name: device-test
description: Tap through My HRV Balloon on the user's phone and screenshot its screens, with this app's saved tour and the buttons to avoid. Use after installing a build, or when a screen of this app must be checked on a real device.
---

# Check this app on the phone

Uses the `phone-deploy` skill; read its rules first. The package is `com.hrvballoon.fork`.

```sh
P=~/.claude/skills/phone-deploy/scripts/phone.py
python3 $P install app/build/outputs/apk/sideload/app-sideload.apk
python3 $P do com.hrvballoon.fork --file .claude/skills/device-test/tour.steps --out <scratchpad>/tour
```

`tour.steps` visits Settings, its "i", Advanced, the Guide, History, Ranks, Trend, the newest session's card and its "?", and changes nothing. It needs one saved session, and starts from the main screen: it stops at once if a session is running or another page is open. For one screen, copy the lines you need into a `do` call.

## When to run it

Every change the user asks for gets installed. The tour is only for major changes. For a smaller change to a pixel screen (session, card, History, Ranks, Trend), draw it on the computer instead, from the app's own drawing code and with sample data:

```sh
D=<scratchpad>/shots; mkdir -p $D/ppm
SCENE_DUMP_DIR=$D/ppm ./gw -q :app:testDebugUnitTest --tests '*ScreenshotDump*' --rerun
python3 scripts/ppm2png.py 3 $D/ppm $D/png
```

Missing a state? Add a `save(...)` line to `ScreenshotDump.kt`. This cannot show Settings, the Guide or dialogs, which are normal Android views, nor taps, system bars or the user's own sessions: those need the phone.

## Do not tap

- `Start` and `Find resonance`: they begin a recording.
- `Forget`, `Change`, and any − / + or choice in Settings: they change the user's setup. − and + act on touch, so never start a swipe on them.
- `Keep as it is` or the new limits in the suggestion after a session: the user's choice.

## Names, not positions

Tap by name only: positions break when the layout or the phone changes. History, Ranks, Trend and the session card are drawn as one picture, but the app names their places (`RankScene.areas`, `RankActivity.name`): `All`, `Ranks`, `Trend`, `Last 30 days`, `Newest session`, `Rank 1`, `About these numbers`. If something new has no name, add one in the app, which also serves TalkBack, instead of using `at`.

The shown tab cannot be tapped by name, because tapping it closes the page. To know which page is open, `wait` for the start of its description: "All sessions", "Best sessions", "Coherence, last" or "Session done".
