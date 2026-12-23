# The future: what a telegraphy fan would add

Proposed on 2026-12-17, after 2.12.1. **F1 (the iambic paddle) is built in 2.13.0, F3 (the weather station) in 2.14.0, F2 (four tabs, Settings accordion) in 2.15.0 F4 (regulars, the net, QSL cards, ADIF, awards) in 2.16.0 and F5 (pile-up and split) in 2.17.0 and F6 (copy practice, feedback on sending) in 2.18.0 and F7 as relay clicks in 2.19.0 and 2.20.0; the woodpecker, sounders, echoes and darker static in 2.21.0**; see its status below. The owner agreed to the three decisions (weather station off by default, four tabs, paddle as the default for new installs) and to F3, the old-time weather station with today's real weather, which comes next after the phone test of the paddle. The owner set the order: **the paddle first**. The owner also asked for three things: your own signal on the waterfall, a weather station at 7000 kHz with today's real weather, and a further declutter by folding. Each package below says what it reuses from projects that already solved the problem, and what their licence allows.

## Order

| # | Package | Why here |
|---|---|---|
| F1 | Paddle and key on the screen, your signal on the waterfall, and folding the contact card | Owner's first choice. Every later sending feature (pile-up, traffic net) needs a way to key without hardware. The paddle needs the room that folding the contact card makes. |
| F2 | Declutter the rest: Settings, nav and Listen | Settings has grown to eight sections. It is cheap, and the screen is easier to use after it. |
| F3 | The weather station at 7000 kHz (easter egg) | Small and self-contained. It needs one decision from the owner (network request). |
| F4 | A band that remembers you: regulars, schedules, QSL cards, ADIF | It gives the band a soul. It uses the log the app already keeps. |
| F5 | You are the DX: pile-up, then split | The most exciting thing in CW. It is much better with F1. |
| F6 | Copy practice and feedback on your sending (K8), built in 2.18.0 | Copy practice is scored after a contact only, so contacts stay score-free. |
| F7 | Relay clicks under the tone, built in 2.20.0 | Atmosphere, kept small. American Morse is dropped. |
| F8 | More bands (80 m, 30 m, 20 m) and a 500 kHz time-machine station | Larger: a second dial range and a propagation model for each band. |
| F9 | Traffic net: pass a radiogram | Reuses `Heard` and `Partner`. A first step is built in 2.23.0: lesson 7, relaying a message between two stations (`Lesson.RELAY`, with WA / WB); in 2.24.0 the Elmer teaches it as sked 11. |
| F10 | Vibration and light output | Small, any time. |
| F11 | Reading a real radio through the microphone | Uncertain. It depends on how `KeyDecoder` copes with real band noise. |

## Licences: what may be reused

The app is MIT. Code may be copied only from MIT, BSD, Apache, Unlicense or public-domain sources, with the notice in `THIRD_PARTY.md`. From GPL, AGPL, CPAL, EUPL and "source-available" projects we take behaviour only, from their published documents, the way `THIRD_PARTY.md` already does for Morse News and Dust. Each package records which was which.

## F1. Paddle and key on the screen (first)

**Status, 2.13.0.** Built: the iambic paddle (B and A, dot and dash memory, paddles swappable, vibration switchable), its own low-latency sidetone (`PERFORMANCE_MODE_LOW_LATENCY`, two bursts queued and grown on underrun), key times queued to a reader thread so the audio thread never waits, the over given to the partner through `KeyDecoder` and `Heard`, your signal on the waterfall in green for every way of sending, and the contact-card folding (items 1 to 6, 8 and 9 below; item 7 in part: Learn my fist and Warm up moved under More, but Set up stays a button). The contest line is a tag on the waterfall all the time, not once per session. Not built: the straight key on the screen, Ultimatic, single lever and bug, and step 0 (measuring the delay). The bridge reports the sidetone buffer in ms (`paddleState().ms`) for a later check. Known limit: the band's mute goes through the band's 150 ms buffer, so the band may be heard for up to 150 ms at the start of an over.


### What works elsewhere (researched 2026-12-17)

| Project | Licence | What it shows | Use |
|---|---|---|---|
| [MorseTraining](https://github.com/lquesada/MorseTraining) (Android, Java) | Source-available, non-commercial | Six keying modes (straight, iambic A and B, Ultimatic, cootie, bug) on multi-touch paddles. **The keyer is a state machine driven by the audio loop**, so dit and dah lengths are sample-exact and immune to thread jitter and GC pauses. A 5 ms envelope on `AudioTrack`. | Behaviour and architecture only, no code. This is the design to follow. |
| [Dahdidahdit](https://f-droid.org/packages/com.paddlesandbugs.dahdidahdit/) (Android, F-Droid) | GPL-3.0 | Sending practice with an on-screen paddle or a USB paddle. | Behaviour only. Proof that an on-screen paddle is usable on Android. |
| [AndroidUSBSerialKeyer](https://github.com/chinasaur/AndroidUSBSerialKeyer) | See repo | Keyer as a Java thread state machine; sidetone through Oboe (native C++). Smooth above 25 WPM on a Pixel 9. | Not Oboe: this project has no NDK. Java `AudioTrack` in low-latency mode instead (API 26 has it). |
| xiaoKey by Mark Woodworth AC9YW, credited by [SmartCW](https://github.com/Guru-RF/SmartCW) | MIT (as SmartCW states; check the licence file before copying) | Iambic keyer logic for a microcontroller. | **The only permissive keyer found.** Candidate to port to Java, with the notice. |
| [pihpsdr iambic.c](https://github.com/g0orx/pihpsdr/blob/master/iambic.c), [n1gp iambic-keyer](https://github.com/n1gp/iambic-keyer) (from openHPSDR `iambic.v`) | GPL | Mode A and B, dot and dash memory, bug mode. | Behaviour only. Use as a cross-check of the mode rules. |
| [morsecode.world: Iambic and Ultimatic](https://morsecode.world/iambic.html) | Article | Clear rules: mode A has dit and dah memory; in mode B both memories are set if the opposite paddle is pressed at any time during an element, so releasing a squeeze adds one more opposite element. | The specification for the tests. |
| [Morse Keyer by Bob Denny](https://morse-rss-news.sourceforge.net/) (SourceForge) | CPAL 1.0 | Straight, bug, Ultimatic, iambic A and B; sounder click/clack; a [mode A/B paper](https://morse-rss-news.sourceforge.net/keyerdoc/modeab.pdf). | Behaviour only, as before. |

**Latency, measured by others.** A touch on the screen takes 10 to 35 ms to reach the app, typically 20 ms ([Android Developers blog, 2021](https://android-developers.googleblog.com/2021/03/an-update-on-androids-audio-latency.html)). A phone that declares `android.hardware.audio.low_latency` has 45 ms or less of output latency ([Android audio latency guide](https://developer.android.com/ndk/guides/audio/audio-latency)). So touch to sound is about 40 to 80 ms.
- **This does not matter much for a paddle.** The keyer times the elements, so the lag only delays the start; the rhythm stays exact.
- **It matters for a straight key.** At 60 ms or more the tone trails your finger. That is fine at 10 to 15 WPM and awkward at 25.
- **The app's own output buffer is 150 ms today** (`CwService`: `RATE * 8 * 15 / 100` bytes). It is fine for the band and far too long for a sidetone you key.

### Design

- **`Send with`** gets two more choices: Typing, **Paddle (screen)**, **Straight key (screen)**, My key (microphone). Paddle is the default for a new install once F1 ships.
- **`Paddle`**, a new pure-Java class (add it to the CLAUDE.md list of classes without Android imports). It takes paddle state (dit down/up, dah down/up, with a sample time) and produces key-down and key-up runs at the set speed.
  - Modes: iambic B (default), iambic A, Ultimatic, single lever (no squeeze), bug (automatic dits, manual dah), straight.
  - Options: swap paddles for left-handers, a weight (dah ratio 3.0 by default), and autospace off by default (it would hide a learner's spacing).
  - It is clocked by samples, never by `Handler` or `Thread.sleep`.
- **A second, small `AudioTrack` for the sidetone only**: `PERFORMANCE_MODE_LOW_LATENCY`, the smallest buffer the phone allows, and the keyer running inside its render loop (the MorseTraining architecture). A 5 ms raised-cosine edge, at the CW pitch. The band stays on its 150 ms track. Ducking the receiver may lag the sidetone by up to 150 ms; that is hidden by starting the duck at the first touch and keeping the existing 0.4 s hold.
- **Touch.** Two large pads at the bottom of the contact card, dit on the left and dah on the right; one pad for the straight key. Pointer events with multi-touch, so a squeeze works. Calls cross the bridge as `Android.paddle(which, down)`. The pads are drawn as real paddles, not buttons, with a short vibration (`VibrationEffect.createOneShot`, API 26) on each element that can be switched off.
- **Decoding what you send.** The key times go straight into `KeyDecoder`, skipping `KeyEar`, because they are exact. "You sent: ..." then works for a paddle as well as it does for typed text, and the partner reads you through `Heard` as now. The end of an over is the same rule as for a real key: K, KN, BK or SK and 1.5 s of quiet.
- **Your signal on the waterfall** (the owner's request). While you send, the waterfall draws your own trace at your transmit frequency in a colour of its own (gold, like the needle), for every way of sending: typed sidetone, paddle, screen key and the microphone key. `Band.panel()` gains a `tx` entry (frequency, level, key state); the waterfall draws it like a station. When the partner answers, their trace appears beside yours, so you see the turn change.
- **Step 0, measure first** (as `PLAN.md` asked). A one-tap test in Settings > Your station: the app plays its own sidetone and listens with the microphone (`KeyEar` already finds a tone onset), and reports touch-to-sound in ms. Under 60 ms: all modes. Over that: the straight key on screen shows a note that the tone will trail your finger. The paddle is always offered.

### Tests

- `tests/run.sh`: `Paddle` against the morsecode.world rules. A squeeze released during a dah sends one more dit in B and none in A. Dot memory: a dit tapped during a dah follows it. Single lever: no alternation. Bug: dits repeat while held and a dah follows the hand. 20 WPM gives exactly 60 ms dits. The keyer's runs feed `KeyDecoder` and read back as sent at 15, 20, 25 and 30 WPM.
- `tests/ui.py`: two-finger squeeze on the pads gives `paddle` calls in order; the trace of your signal is drawn at the transmit frequency.
- **On the phone (cannot be tested here):** the latency number, how a squeeze feels at 15 to 25 WPM, the vibration, and whether the pads are big enough.

### Fold the contact card (part of F1, so the paddle fits)

Measured on a 360 × 740 screen (the `tests/ui.py` size): in a contact, the suggested text and **End contact** are already below the fold. The paddle would push them further.

1. **The suggestion comes first.** Right under the text window, put one line with the suggested text and a **Send this** button beside it. Most overs are one tap.
2. **Tell / Ask / Say and the typing line fold into "Build my own over"**. It is open by default with Typing and closed with a paddle or key. It remembers how you left it. (Replaced in 2.22.0 by the tabs Buttons, Typing, Paddle, Key.)
3. **The paddle pads take the place of the folded block** when Send with is a screen key.
4. **Send goes beside the text field; Clear becomes a small ✕ inside it.** One row less.
5. **End moves into the header:** "In contact with DL1ABC [End]". **Net** stays beside it, shown only when off frequency. One row less.
6. **Answer and Call CQ become one button** that says "Answer DL1ABC" when a station is calling CQ in the filter, and "Call CQ" otherwise.
7. **The key box** (microphone key) folds to one line: the light, "You sent: ...", and **Set up** while the key is not set up, or a small "Set up again" link once it is. **Learn my fist** and **Warm up** go into the existing "More".
8. **The demo-callsign nudge** becomes one short line: "Demo call SP0CWN · set yours ›", which opens Settings > Your station.
9. **Status lines.** "A station is calling CQ here" goes (the button now says it). The contest-weekend line shows once per session, then as a small tag in the corner of the waterfall.

Result: in a contact, the waterfall, knob, text window, suggestion and either the paddle or the folded builder fit on one screen.

## F2. Declutter the rest

**Status: built in 2.15.0**, all six points. Summaries shortened to fit a 360 px screen: Contacts shows the partners and Show their text, News the sending mode and abbreviations. The Feeds fold opens by itself while there are no feeds. Not tested on a phone.

1. **Settings as an accordion.** Every section is a fold, and only one is open at a time. Each closed fold shows a summary, so you rarely need to open it: "Morse · 20/12 WPM · 600 Hz", "Your station · SP0CWN · Paddle", "Band · Europe · Summer static", "Story · Hail Mary Net".
   - Your station is open until a callsign is set.
2. **Split "Your station" in two.**
   - "Your station" keeps who you are: call, name, QTH, rig, antenna, power, sending speed, Send with, plus the paddle options.
   - A new "Contacts" section takes how contacts behave: partners are, show their text, hint, contact length, when a contact ends.
3. **Merge "Calming background" and "Sleep" into "Sound"** with volume and tone, which are not Morse settings.
4. **Grey help paragraphs** become a small "?" after the section title, which opens the text. "How to use" stays where it is.
5. **Four tabs instead of five.** Feeds moves into Listen as a "Feeds" fold under the player (your feeds plus the catalogue). Feeds are set up once, so they do not need a tab. Nav: Listen, Band, Log, Settings.
6. **Listen tab.** "Refresh now" and "Replay all cached" move into a ⋯ menu beside the player buttons.

Tests: `tests/ui.py` opens each fold and checks the summary text. This changes ids that the existing test clicks, so update it in the same commit. **On the phone:** whether the summaries are readable and the accordion is not annoying.

## F3. The weather station at 7000 kHz (easter egg)

**Status: built in 2.14.0** as described below, with these choices: the call is QWX; Find takes a town (looked up once) or a typed position; a real report older than 12 hours is not sent (made-up weather instead); with real weather on, the fetch runs at most once every 55 minutes and retries a failure after 10. Not tested against the live service or on a phone.

An old-time weather broadcast at the very bottom edge of the dial, where no ham would sit. You find it by tuning down past the story.

- **Sound.** Machine-perfect timing (tape-sent, like a Wheatstone transmitter) at 18 WPM, a faint hum on the note, steady and strong (S9), no fading.
- **Format** (the shape of old ship and coast-station weather):
  - `VVV VVV VVV DE <call>`
  - then `CQ CQ CQ DE <call> <BT> WX <PLACE> <time>Z <BT>`
  - then pressure `BAR 1013 FALLING`, `WIND SW 4` in Beaufort, `VIS GOOD`, `SKY OVC`, `RAIN`, `TEMP 12C`
  - then `FCST TMW ...` from tomorrow's daily values
  - then `<AR>`

  It repeats every three minutes with silence between. A made-up callsign must be checked not to belong to a real station.
- **Today's real weather.** [Open-Meteo](https://open-meteo.com/): no API key, no account, no cookies or tracking; free for non-commercial use; data under CC BY 4.0, so the credit goes into Settings and `THIRD_PARTY.md`.
  - One request when the feeds refresh, at most once an hour: current temperature, wind, pressure (with its trend over three hours), cloud cover, weather code, visibility, and tomorrow's daily values.
  - The text is built by a pure-Java class `WxStation` from a small record, so it is tested on a PC.
  - The request is made in `Refresher`.
- **Where.** The region list is too coarse for weather. Settings > Band asks for a place.
  - Either a town name, looked up once with Open-Meteo's geocoding, which sends the name.
  - Or latitude and longitude, typed or rounded to 0.1° (about 10 km).
  - Only the rounded coordinates are stored.
- **Off or offline.** With the switch off, the station sends plausible weather made up from the season, the time of day and `Sky`. Offline, it sends the last bulletin with its old observation time (`OBS 0600Z`), as a real station would repeat its last report.
- **Two small extras.** The Tell > Weather chip can default to today's real sky and temperature, and Auto band weather can bring storm static when the real forecast has thunder.
- **Decision for the owner:** this adds a second host (open-meteo.com) to an app that promises to contact only your feeds. Proposed: **off by default**, with one line in Settings and the README saying what is sent.

Tests: `WxStation` turns sample records into the expected text (Beaufort from km/h, the pressure trend, sky words from weather codes, °C). The station sits at 7000.0 and the Signal buttons reach it. **On the phone:** the fetch and the sound.

## F4. A band that remembers you

**Status: built in 2.16.0**, all five points. Choices: 20 regulars from a seed made once per install (saved with the region they were made around, so they stay the same people); regular 0 is the old-timer (7023 kHz, evenings, 6 days a week, a bug), regular 1 the net control. A regular remembers name, QTH, rig and weather after a finished contact. The QRS net is on Wednesdays at 19:00 local (by the region's longitude) on 7036 kHz at 12 WPM, with 3 to 5 regulars checking in; the user checks in from the contact card. Straight key night is the first Saturday of the month from 18:00 local. QSL cards: regulars always direct; others 40 % direct within the hour, 48 % via the bureau after 2 to 9 days, the rest never; decided from the record so it never changes. Awards count finished contacts only; QRP is the user's own power at 5 W or less. Each ADIF record carries a COMMENT that it is a simulated practice contact. Not tested on a phone.

- **Regulars.** About 20 operators are seeded once and stored. Each has a fixed call, name, QTH, rig, fist and pitch character, and comes back on later days. After your first contact they greet you by name ("GM JACEK GUD TO CU AGN"), remember your rig, and ask about the weather you had last time. *(This was "Recurring stations" in `PLAN.md`.)*
- **Schedules.**
  - The old-timer on 7023 most evenings.
  - A weekly slow-speed net (QRS, 12 WPM) at a fixed hour, with a net control who takes check-ins: you can check in.
  - Straight-key night once a month, when everyone is on a straight key or bug.
- **QSL cards.** Each logged contact gets a card drawn in the page (canvas): the partner's call large, their QTH, the date, the RST, and a design picked from a few. Some cards arrive "via bureau" days later, with a badge on the Log tab.
- **ADIF export** of the log through Android's share sheet, so it goes into real logging software.
- **Awards from the log** *(already in `PLAN.md`)*: countries, QRP contacts, summits, parks, "worked all regulars".

## F5. You are the DX

- **Pile-up.** You are a park or summit activator, or a rare call, and stations call you, some on top of each other, with different strengths, speeds and offsets. You pick a call out (a partial "SP?" works, as on the air), work them, and the next ones call. Ends when you send QRT. *(In `PLAN.md`.)*
- **Split.** A DX station listens up 1 to 2 kHz; you find where the last caller was worked and call there. *(In `PLAN.md`.)*

**Status: built in 2.17.0**, both points. Choices: a pile-up is started from the contact card on a clear spot (Park, Summit or Rare DX: 3 to 6, 2 to 4 or 6 to 10 callers at first, newcomers as the spot spreads). Each caller is its own station on the band, so overlapping callers really overlap, with their own strength, speed (0.85 to 1.35 times) and offset (up to 400 Hz). A partial with ? matches the start (SP?), the end (?BC) or one letter (S?2); one letter wrong brings the call again; a call without a report gets their report first. Each contact is logged as it is made; QRT ends it, and a started, unfinished one is logged as not finished. The split DX comes by itself every 25 to 50 minutes between 7001.5 and 7007.3 kHz for 15 to 25 minutes, with 8 to 13 callers 1 to 2 kHz up; it picks the caller nearest where it listens, and the user only if they called within 120 Hz of that after its TU or UP (a better chance with each try). Calling on its own frequency brings UP from a caller. Not tested on a phone.

## F6. Practice that fits the app

- **Copy practice** *(in `PLAN.md`)*. After a contact you heard, fill in call, name, QTH and report; scored against what was sent. Never during a contact.
- **Feedback on sending (K8).** A chart of your dah/dit ratio and gaps from the times `KeyDecoder` already measures, for every way of keying (paddle spacing is still yours).

**Status: built in 2.18.0**, both points. Choices: an over of a contact between two other stations counts as heard when the receiver was on it at its start or its end. When that contact ends, `CopyCheck` takes from the heard overs each station's call (if it was sent), its own name (NAME, NAME IS, OP), its QTH (a known town after QTH, or after NR for a portable station) and the report it gave (UR, RST, or 5NN). It is offered if there are at least three facts, one besides the calls. Only the last such contact is kept. Scoring: exact counts 1, one letter off counts half (calls, names and towns of four letters or more; one digit for a report), 5NN reads as 599. The page never gets the answers before the check. `Hand` labels each mark and gap from what the decoder read when the reading lines up with the marks, and otherwise sorts them by length. It keeps the last 30 overs in the settings, shows the last over and the average of ten, and gives at most two tips. With the paddle it gives no tips on dashes or the gaps inside letters. Not tested on a phone.

## F7. Relay clicks (was: sounder mode, then American Morse)

- **Sounder.** Instead of a tone: a sharp clack when the key closes and a lighter, higher clack when it opens. These are two short decaying noise bursts, synthesised in code like `Bed`, so no audio files. It can be chosen for the news, the story station and your own sidetone.
  **Status: the sounder is built in 2.19.0.** `Sounder` makes each clack from an impulse and a short burst of noise (decaying in about 1 ms) that ring through resonances: about 150, 850 and 2000 Hz for the strike, and 2600 and 5200 Hz for the lighter return. Each is scaled to a fixed peak (0.9 and 0.45) measured once at the sample rate, and the resonances and level vary a few percent from clack to clack. There are three settings: the news, the story station, and your sending (typed text in `Engine`, the paddle in `Paddle`). On the band the clacks are added after the receiver, scaled by the station's strength and the filter's gain at its pitch. A tone mode is kept for each. Not tested on a phone.
  **Changed in 2.20.0, at the owner's word ("clacks with a tone, so that length is perceptible; just for fun, like a relay switch clicking; we are overdoing"):** the tone always plays and the clicks are mixed under it at `Sounder.MIX` (0.3) of its level. The three Tone/Sounder choices became one switch, Relay clicks (pref `relay`), for the news, the story station and your sending.
- **American Morse: dropped** by the owner (2.20.0). The app sends International Morse only.

## F8. More bands and a time machine

- **Bands.** 80 m at night (heavy static, nets, slow ragchews), 30 m (quiet, no contests) and 20 m by day (DX, long-path flutter). `Prop` already models daylight on a path, so the grey line could change what you hear. It needs a band switch and per-band activity.
- **500 kHz time machine.** A made-up coast station sending traffic lists and weather, and a spark-gap ship with a broad, raspy note (`Bed` already makes a spark-like crackle). It keeps the real three-minute silence periods at a quarter past and quarter to the hour, when only distress traffic may be heard.

## F9. Traffic net

Pass a formal radiogram: number, precedence, station of origin, word count (CK), address, text and signature. The partner asks for repeats of missed words (`WA HAPPY`, the word after HAPPY; `WB`, the word before) and confirms with QSL. A real telegraph skill. `Heard` and `Partner` already do most of the listening work.

## F10. Vibration and light

The news (or any station) as vibration, or as a flashing screen or camera light, like a signal lamp. This is for silent practice in bed, and for people who cannot hear the tone. A setting under Sound.

## F11. Reading a real radio

Hold the phone up to a real receiver and let `KeyEar` and `KeyDecoder` read it. Machine-sent CW from a real rig is easier than a learner's hand. But real band noise and interference are much harder than a buzzer in a quiet room, and this has not been tried. Start with a recorded test set before promising it.
