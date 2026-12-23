# CW News: plan

What is built, what comes next, and how each step will be designed and checked. Updated whenever a step ships.

## Start here (next session)

**State on 2026-12-23: version 2.21.0 is on `main`.** The ionosphere, at the owner's word ("add the woodpecker radar and the echo on DX signals; ionosphere sweeps too; the crackle as loud but milder, like brown noise against white"): `Radar` (OTH radar pulses, 10 Hz mostly, over a 10 to 25 kHz block for 3 to 12 minutes, hopping; pulses are impulse clusters before the receiver, calibrated through the normal filter to a level in dB against a full-strength station; the blanker removes them), `Ionosonde` (a carrier sweeping 6992 to 7048 kHz at 25 to 200 kHz/s), both from `Band.setManMade` (pref `manmade`: 0 Off, 1 Sometimes default, 2 Often; own random sources, off unless set so the band hash is unchanged) and on the waterfall; `Band.setEchoes` (on in the app) and `Band.echo` (beyond 4000 km a second ray 1 to 5 ms late at 0.25 to 0.5, its delay swaying; beyond 9000 km for a third of calls a round-the-world echo 0.1375 s late at -12 to -18 dB; from the call, no band draws); `Rx` colours the static with one-pole low-passes at 250 and 1500 Hz scaled to keep 600 Hz, after the blanker (which now gates the raw static impulses itself). Tested: `tests/run.sh` (radar rate, level within 3 dB, silent outside its block, blanker, sessions; sweeps crossing in 0.6 s as a zip under 40 ms, rising in CW and falling in CW-R, about one every 40 s with Often; echo delays, gains and the share of round-the-world ones, an echo on a distant partner and none on a near one; the static's centre through the wide filter below 850 Hz, 532 Hz against 991 Hz uncoloured; the old static levels and blanker tests unchanged), `tests/ui.py`, and the Android compile. **Not tested on a phone.** **Before that, 2.20.3:** Follow waits: the owner found going to the strongest signal changed too fast (2.5 s of quiet, so it left between overs). The setting "When a contact ends" is now Never, 10 s, 30 s or 1 min (`Band.followDelayS`, pref `follow` 0 to 3; the old 1 now means 10 s); `CwService` passes the wait as the quiet time, 2.5 times it (at least 75 s) as the longest, and waits as long (at least 20 s) after the user tuned. Tested: `tests/run.sh` (with 30 s it does not leave within 29 s of a contact ending and does within 80 s) and `tests/ui.py`. **Not tested on a phone.** **Before that, 2.20.2:** Decluttering the Band tab at the owner's request: the waterfall is 132 px tall (was 92); in a contact with the paddle or a key, the suggestion shows without Send this and Edit, and Build my own over is hidden (they are typing tools). Tested: `tests/ui.py` and screenshots of the Band tab at 393×852. **Not tested on a phone.** **Before that, 2.20.1:** Fixes after the owner's report ("the paddle is not decoded correctly and does not take part; in a contact the contact follows my tuning"). (1) `Paddle`: mode B remembered a pad held from before at any moment of an element, so a finger lifted late (common on glass) added an element (A read as R). Now a held pad is armed one dot into the element (the hardware "paddle switchpoint"); both pads pressed together at the start count as a squeeze. (2) `KeyDecoder.keyerDot`: paddle marks are read with the keyer's dot (marks certain, gaps under two dots inside a letter, the letter/word boundary from the user's own gaps or five dots); `MainActivity` sets it from the paddle on each read. (3) `Partner.hearsHz`: the partner hears the user within 500 Hz (200 Hz with Realistic manners) in every manners setting; `Band.userOver` writes "(... did not hear you: you sent X kHz away from it)" in the transcript. On a PC the partner's signal already faded when tuned away; what followed the dial was its hearing. Tested: `tests/run.sh` (glass taps with fingers up to 100 ms late at 15, 20 and 25 WPM, which the old keyer got wrong; the switchpoint; paddle spacing of four kinds of hand; the over 1.2 kHz away not heard and 100 Hz away heard in all three manners; the partner fading 0.4 kHz away), `tests/ui.py`, and the Android compile. **Not tested on a phone:** the paddle after the fix. **Before that, 2.20.0:** Relay clicks (F7, simplified at the owner's word): `Sounder` makes a sharp click on key-down and a lighter, higher one on key-up, synthesised from an impulse and decaying noise through a few resonances. 2.19.0 replaced the tone with it; 2.20.0 keeps the tone and mixes the clicks under it at `Sounder.MIX`, with one switch (Settings, Sound, Relay clicks, pref `relay`) for the news (`Engine`), the story station (`Band.setRelay`, its clicks added after the receiver) and the user's sending (typed text in `Engine`, the paddle in `Paddle`). American Morse is dropped. Tested: `tests/run.sh` (the clicks' peaks, pitch, length and loudness at 8 kHz; the news with and without a band, the same tone with clicks at its edges, weaker off tune; the typed sidetone; the story station's tone unchanged and its clicks in step, silent when tuned away; the paddle), `tests/ui.py` (the switch and the summary) and the Android sources compiled against the API 36 framework classes. **Not tested on a phone:** the clicks through a speaker and headphones. **Next:** the owner's order; the owner thinks features are getting overdone, so prefer small fixes and polish over new packages. 2.18.0 (F6): `CopyCheck` (after a contact between two other stations that the listener heard to its end, a copy check of each station's call, name, QTH and report, asked only for what was sent in the overs heard and scored against them; offered on the Band tab between contacts only) and `Hand` (feedback on sending, K8: the dash and the three gaps of each keyed over in dots, against 3, 1, 3 and 7, with a tip, on the Log tab's Your sending; with the paddle only the spacing). Tested: `tests/run.sh` (the facts of a contact, what the page is told, the marks and the score, what was not heard not asked, PSE RPT NAME is no name, a park's town, generated contacts, a contact heard to its end on the band and checked once; a tidy hand, short dashes, letters and words run together, long gaps inside letters, dots and dashes alike, the paddle, the history), `tests/ui.py` (the copy check from offer to result, never during a contact, Not now; the Your sending fold) and the Android sources compiled against the API 36 framework classes. **Not tested on a phone:** the copy check after a real contact, the timing of a real hand on the paddle and through the microphone. 2.17.0 (F5): `Pileup` (your own pile-up as a park or summit activator or a rare call: callers on top of each other, each its own station with its own strength, speed and offset; partial calls with ?, busted calls, a report first when you send none, QRT; each contact logged as it is made) and `Dx` (a rare station that comes by itself low in the band and works split, listening up 1 to 2 kHz near the last station it worked, with UP UP from the callers if you call on its frequency), both behind the `Crowd` interface that `Band` renders. The contact card gains Pile-up (Park, Summit, Rare DX), Call the DX, and a split row with TX here and TX off; `CwService.txKhz()` is where the user transmits. 2.16.0 (F4): regulars, the old-timer, the QRS net, straight key night, QSL cards, awards and the ADIF export. Tested: `tests/run.sh` (partial-call matching; a whole pile-up with a report, TU QRZ?, a partial, a busted call, a call without report, AGN, calls again when unanswered, QRT and the log; park to park; the split DX's CQ UP, its callers in the window, its contacts, UP UP on its frequency, a user too far away never heard, a user at the last-worked spot worked, the partial SP0?, QRT at the end; on the band: no DX unless on, the DX coming by itself, Signal, no CQ in its range, its callers on the waterfall, joining it, the contact and the card closing, a pile-up with its lines, QRT and End), `tests/ui.py` (the Pile-up choices, Call the DX, the split row, TX here and TX off, the tags and the tuned line) and the Android sources compiled against the API 36 framework classes. **Not tested on a phone:** the pile-up and the split station in real use, the sound of overlapping callers, and the new buttons on a phone screen; also still the phone tests of 2.13 to 2.16.

**Before that, 2.15.0:** Four tabs and a tidy Settings (F2): Feeds is a fold on the Listen tab, Refresh and Replay are in a ⋯ menu, Settings is an accordion with a summary on each fold (Your station, Contacts, Morse, Sound, Band, Story, Weather, News) and help behind a ?. Page only; the Java side is unchanged. Tested: `tests/ui.py` (four tabs, the menu, the Feeds fold open with no feeds, one fold open at a time, every summary and that it follows a change, the ? help, no sideways scroll at 360 px) and `tests/run.sh`. **Not tested on a phone:** whether the summaries are readable and the accordion is not annoying. **Next:** the owner's phone test of 2.13 to 2.15; the rest of `docs/PLAN-FUTURE.md` in the owner's order.

**Before that, 2.14.0:** the weather station at 7000 kHz (F3): `WxStation` (the bulletin, made-up weather, reading Open-Meteo's answers), `WxFetch` (one request an hour with real weather on, the town lookup), the station in `Band` (its own random source, 18 WPM tape keying, S9, a minute between bulletins) and its Settings section. Off by default: made-up weather, no request. Tested: `tests/run.sh` (the bulletin from real saved answers for Berlin and Krakow, the word tables, made-up weather stable and sendable, the station on the band, the band unchanged with it off), `tests/ui.py`, and the Android sources compiled against the API 36 framework classes. **Not tested on a phone or against the live service:** the fetch and the town lookup (the build container cannot reach open-meteo.com), and how the station sounds. **Next:** the owner's phone test of the paddle and the weather station; then F2 (approved: four tabs).

**Before that, 2.13.0:** the iambic paddle on the screen (F1 in `docs/PLAN-FUTURE.md`): `Paddle` (Iambic B and A), its own low-latency sidetone output in `MainActivity`, the over read by `KeyDecoder`, your own signal on the waterfall in green, and the folded contact card. New installs send with the paddle; older installs keep their choice. Tested: `tests/run.sh` (the keyer rules, exact element lengths, text keyed at 15 to 30 WPM reads back in both modes, a click-free sidetone), `tests/ui.py`, and the Android sources compiled against the API 36 framework classes; the APK was built by GitHub Actions. **Not tested on a phone:** how the paddle feels, the touch-to-sound delay, the vibration, the size of the pads, and whether the band's mute (which comes through the band's 150 ms buffer) lets the start of the first element through. **Next:** the owner's phone test of the paddle; then F3, the weather station at 7000 kHz with today's real weather (approved: off by default), then F2 (approved: four tabs).

**Proposed on 2026-12-17: `docs/PLAN-FUTURE.md`** (F1 to F11, in the owner's order).

**State on 2026-11-27: version 2.12.1 is on the branch `claude/loving-feynman-07o32d`, not yet on `main`.** Band noise reworked (plan: `docs/PLAN-NOISE.md`): lightning flashes and crackle (`Lightning`), an AGC hang (slow AGC only) set from the letter gap, and a faint audio-stage floor. **Not tested on a phone:** how it sounds, above all how loud a storm nearby is with the fast AGC and the Narrow filter.

**State on 2026-11-24: version 2.12.0 is on the branch `claude/loving-feynman-07o32d`, not yet on `main`.** It adds the story station at 7010 kHz: `Script`, the station in `Band`, `Stories`, the Settings block and the Band-tab panel (plan: `docs/PLAN-STORIES.md`, files: `docs/STORIES.md`). The NOAA K-index fetch was removed (no way to switch it on). **Not tested on a phone:** the file picker, the sound of the story by ear, and the layout of the Story line and panel.

**State on 2026-11-19: version 2.9.2 is on `main` and released.** The typed and keyed contact (K1 to K6) is built and the owner has listened to 2.6 to 2.8 on a phone and found it works well; since then 2.8.0 fixed the receiver (normal-width filter, slow AGC) and made the band always busy, 2.8.1 made summer static the default weather (chosen in Settings), 2.9.0 added the chips for a whole contact by touch and 2.9.1 smaller buttons and a temperature. **Not built:** K7 (neural decoding, only if a go/no-go check fails) and K8 (feedback on sending). **Known gap:** K5's decoder misreads a very sloppy hand (see Known gaps). **Not tested on a phone:** the one-tap key set-up with a real microphone, the key through the microphone in a real contact, the 2.9.x layout. **Next:** the owner's field test with the key, saved overs ("That's not what I sent" and Export) into `tests/data/fist/`, then an element-level decoder (a stronger model) and K8.
  - P6 decides how a partner reacts to anything you might send. It also reworks the contact generator without changing the contacts it produces, and adds your transmitter to the audio path. The design matters more than the typing, and a wrong design would make contacts frustrating.
  - P9 is signal processing that has to work in a real room with an unknown buzzer, plus a decoder that must read a learner's uneven timing.
- **Sonnet for the rest.** Each of those packages names the classes, methods, formulas and tests. The tests are the safety net: a package is not done until they pass.
- **Sonnet "with care" on P3.** It edits the receiver's audio code. The formulas are given, and the package says to stop and hand over if a listed test cannot be made to pass.
- **Haiku for housekeeping.**
- **A middle option.** Opus 5.5 costs half of Fable. It might manage P6 and P9, but it has not been tried on this project, so the plan assumes Fable.

Relative cost, from the API list prices per million tokens (input / output) as of early November 2026. A subscription plan may count usage differently, but the ratios are a fair guide.

| Model | Input | Output | Compared with Sonnet |
|---|---|---|---|
| Fable 5.2 | $8.00 | $40.00 | 4 times |
| Opus 5.5 | $4.00 | $20.00 | 2 times |
| Sonnet 5.5 | $2.00 | $10.00 | 1 |
| Haiku 5.5 | $0.10 | $0.50 | one twentieth |

Three habits keep the cost down:

1. **One package per session.** Start fresh, name the package, and let the model read only what it needs.
2. **Switch the model before you start**, with `/model`, not in the middle of a package.
3. **Use Fable for a short review, not a rebuild**, if a Sonnet package sounds wrong on the phone. Describe what you hear and ask for the cause.

This assignment is a judgement. No package has been built by Sonnet on this project yet; P1 is a cheap first test of how well the specifications work.

## What learners say they want

Searched before writing the packages. These are recurring themes from clubs, operators' write-ups and a podcast, not a survey.

| What comes up | Where it went in the plan |
|---|---|
| "Key fright": fear of mistakes, strongest just before the first contact. The advice is that you do not need to be perfect to make a contact, and the fear fades after a few. | The forgiving partner (ten rules in the work packages): nothing you send ends a contact, and there is no score during one. |
| Praying the other operator sends slowly enough. | The partner answers at your speed or slower and never speeds up. |
| Receiving is harder than sending; copy in your head; let a missed letter go. | The partner sends important things twice. Text is shown after each over, as a check on what you copied by ear. |
| Learn letters as sounds at about 20 WPM with wide gaps (20/5), not slow letters. | The partner widens the gaps before it slows the letters. |
| Park and summit activators are patient, and their contacts are short. | An activator is the first and easiest kind of contact offered. |
| Start with the common phrases: CQ, DE, RST, 73. | The hint line and the ready-made phrase buttons. |
| Going on the air cold causes errors. | A one-minute warm-up before a contact (P10). |
| Sending practice with a timing chart and tolerant scoring exists as a web page that listens through the microphone to a practice oscillator. | P9 to P11 use the same idea. The same source advises a cable when the room is noisy, and the set-up screen says so. |

Sources:
- [Jitters, Anxiety, and your first QSO (ditdit.fm)](https://ditdit.libsyn.com/jitters-anxiety-and-your-first-qso)
- [Controlling Frustration and Nervousness (CWops)](https://cwops.org/wp-content/uploads/2023/06/Controlling-Frustration-and-Nervousness.pdf)
- [My CW Journey, AF4O](https://uparc.org/wp-content/uploads/2026/05/My-CW-Journey-AF4O-PDF.pdf)
- [Learning CW for the beginner: hear the music, not the math](https://hamradio.my/learning-cw-for-the-beginner-amateur-radio-operator-hear-the-music-not-the-math/)
- [How to start your first CW QSO](https://hamradio.my/?p=9414)
- [Common CW mistakes and how to fix them](https://morsecodegenerator.pages.dev/blog/common-cw-mistakes-and-how-to-fix-them/)
- [Long Island CW Club: FAQ](https://longislandcwclub.org/faq/) and [Morse code training](https://longislandcwclub.org/morse-code-training/)
- [Sending Practice, experimental (morsecode.world)](https://morsecode.world/labs/sending-practice/)
- [Mic-based sending trainer (rfconsult.uk)](https://rfconsult.uk/morse)

Sources for the receiver and the weather packages:
- [Yaesu FT-950 manual, CW Reverse](https://www.manualslib.com/manual/381794/Yaesu-Ft-950.html?page=77) and [Icom IC-7000 manual, CW Reverse](https://www.manualslib.com/manual/75722/Icom-Ic-7000.html?page=52)
- [Summer thunderstorms (Handiham)](https://handiham.org/remotebase/?p=587) and [QRN and QRM, how to deal with it (Essex Ham)](https://www.essexham.co.uk/help-advice/qrnqrm-how-to-deal-with-it)
- [Adding a DSP noise blanker (ZL2IK)](https://zl2ik.blogspot.com/2016/01/things-i-have-learned-about-spectrumlab_9.html)
- [HF systems: effects of ionospheric disturbances (Australian Space Weather Services)](https://www.sws.bom.gov.au/HF_Systems/6/2/2)
- [D-layer absorption (Ham Radio School)](https://www.hamradioschool.com/articles/d-layer-absorption.html)
- [NOAA planetary K index](https://swpc.noaa.gov/products/planetary-k-index)
- [Android foreground service types](https://developer.android.com/guide/components/fg-service-types)

## Decisions for you

None of these blocks P1 to P5.

1. **Order.** The table follows the order you listed. The first-contacts release (2.6) could come before the weather package (P4) if you want to take part sooner.
2. **Your callsign.** Real or made up, for the contacts in the app (needed for P7).
3. **Microphone.** The app would ask for microphone permission. The sound is analysed on the phone and never stored or sent. P9 needs your agreement to add it.
4. **Headphones.** With the phone's speaker, the microphone may hear the band and mistake it for your key. The set-up screen checks this; headphones are the sure fix.
5. **Real space weather (P5).** It makes one small request to NOAA when feeds refresh. Off unless you turn it on.
6. **Filter controls (P3).** Four new controls is a lot for one screen. Say if you want fewer.
7. **Weather station at 7000 kHz (F3). Agreed on 2026-12-17:** an old-time weather station with today's real weather. One request an hour to open-meteo.com with your place rounded to about 10 km (or the town name once, to look it up). Off by default, with made-up weather when off.
8. **Four tabs (F2). Agreed on 2026-12-17, built in 2.15.0:** Feeds moves into the Listen tab as a fold.
9. **Default way of sending (F1). Agreed and built in 2.13.0:** Paddle on the screen for a new install; an older install keeps its choice.

## Later

Moved to `docs/PLAN-FUTURE.md` (F1 to F11), in the owner's order, with what other projects already solved and what their licences allow. The old list is all there: the paddle on the screen is F1, recurring stations and awards are F4, pile-up and split are F5, copy practice is F6, and real weather is F3, the weather station at 7000 kHz.

## How every step is finished

1. `bash tests/run.sh` passes on a PC.
2. GitHub Actions builds `CWNews-apk` from the pushed commit.
3. Version code and name are raised.
4. You install it and listen on a phone. A step is not done before that.
5. This plan and the README are updated.

## Known gaps

- **K5, a learner's hand (stopped after two attempts, as the rules say).** `KeyEar` and `KeyDecoder` meet every other listed test on synthetic sound: keyer 5 to 30 WPM, straight key and bug at 10 dB, a beginner at 20/8 (word breaks right in 7 of 8 runs), key times within 15 ms, noise, voice and door slam silent, the speaker leak, the end of an over, the five straight-key rules, the 800 Hz shifted copy. Two targets are not met: with a learner's hand (dashes of 2.25 dots, letter gaps about as long as a dash) call, report, name and QTH are all recovered in only 43 of 200 runs (target 180), and with the severe hand 21 of 200 even with a learned profile (target 170). The profile does not help, because the decoder already clusters the whole over; it would matter for short overs. Per field the first hand gives call 72%, report 50%, name 64%, QTH 82%: timing alone cannot separate such dashes from dots (the overlap is about 5% per mark), so this needs a decoder that uses what the partner expects at element level, not a threshold change. Run them with `java -cp out_test pl.cwnews.T targets`. Until then K6 works for a tidy hand and for typed overs.

- 2.1 to 2.4 have not been tested on a phone, and the new audio has not been listened to by anyone.
- SOTA region codes are plausible but unchecked against the real summit lists.
- POTA prefixes outside the US follow the ISO country scheme by inference; only the US change (`K-` to `US-`) is confirmed.
- The propagation model is simple and was tuned for Europe; see the limits under 2.4.
