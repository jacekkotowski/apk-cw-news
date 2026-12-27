# CW News: plan

What is built, what comes next, and how each step will be designed and checked. Updated whenever a step ships.

## Start here (next session)

**State on 2026-12-27: version 2.30.0 is on `main`.** Binaural for the stations uses a head model in `Band`: `HEAD_DEG` 80 (pan by pitch over `BIN_HZ`), the Woodworth ITD `headItd(theta, d)` (×`HEAD_LOW` 1.25, plus `FAR_WIDE_S`·depth), the per-tone ILD `headIld(hz, theta, d)` (split 30 % near-ear boost and 70 % far-ear cut), and `depth(g)` from the level. Stations send to `Band.Room` (`sendL`/`sendR`, weight 0.5+depth, echoes 1.6, radar and sonde 1.5). The room has 8 early reflections (3–21 ms, ER 0.25, lowpassed at 5 kHz) and a 4-line Householder FDN tail (RT60 0.45 s, TAIL 0.10). It runs only with binaural on; `idle()` clears it. Storm, radar and sonde keep the old `BIN_*` constants. Tests: `spatial()` and `roomOf()`.

**Before that, 2.29.0:** The background level range is now −54..−26 dB (default −40, clamped on read in `CwService` and `settings()`). `Bed.Cosmic` was rewritten: band-limited breathing hiss, L-burst swells, whistlers (f = D²/(t+t0)², with echo at 2D), dawn-chorus chirps, Type III solar sweeps, the old drone at 0.22, scaled so its level above 300 Hz matches `Receiver` (test in `audio()`), with a tanh ceiling of 7.

**Before that, 2.28.0:** Seven bands. `Hf` (pure) holds each band's edges, its CW part, its Region 1 `plan` (`{lo, hi, label, priority, kind, when}`, with `when` ALWAYS, CONTEST_ONLY or NO_CONTEST), its zones per `Qso` zone, noise, static, flare depth, NCDXF beacon step and FT8 frequency. `Openings` (pure) gives a `Prop.Cond` from the date: sporadic E (events per day from `ES_PER_DAY`, a cloud 350–1100 km away), tropo, and meteor rates with showers. `Prop.path(Hf, ...)` returns the loss and the mode (sky, Es, tropo, aurora, MS). For 40 m it is the old `pathLossDb`, so the band and contact hashes are unchanged. `Band.setHf(id)` is refused during a live contact. The specials (news, story, QWX, net, Elmer, regulars, slow corner) exist only on 40 m. Off 40 m the band has `propagate`/`retune` (strength glides to its target), NCDXF beacons, regional beacons on 10 and 6 m (from `Qso.Scene` minKm/maxKm/az), an MS station on 2 m (and 6 m) with pings, aurora hoarseness, and `Ft8`. Its `bandsJson()` gives the word per band. The bridge has `setHf(id)` and keeps a dial per band ("dial"+id, pref "hf"). `setDial` to a frequency on another band switches band, so the skeds go to 40 m. The page has the band chip in the top line, the `#hfrow` picker, a long press on the knob, a kHz format with a space, and the whole-band zoom kept as 1000 kHz. Tests: `T hf` (hashes plus `bands()`).

**Before that, 2.27.0:** After the owner's phone test of 2.26.0: a steady radio in a contact, a readable partner, a quieter woodpecker, the band plan. The page: `#band.incontact` hides only `.panel` (the knob) and `#bstat`, and shows `.fq` (the dial and S-meter) in the corner of the waterfall; the waterfall, `#plan`, `#scale` and the Filter row (`#bfilt`, `#bbin`, `#bplay`) stay as they are; `#rexp` (Tune) and `radioOpen` are gone, and the Say row leaves out AGN? and QRS (in the row above). `Band.answerMe` gives a station that answers the user `ANSWER_LOSS_DB` 1 + 0.15 per dB of its drawn loss (1 to 7 dB) and at most `ANSWER_QSB_DB` 3 of fading; the noise rising on an empty frequency is the AGC (threshold 0.25), kept. `Radar`: `EVERY_MIN` {0, 90, 20}, `LEN_MIN` 2 + up to 6, `LEVEL_DB` -11 with sigma 3 and at most -4. The band plan: `Qso` zones `ANYWHERE`, `FAST_END`, `QRP_CORNER`, `SLOW_END`, `PARK`, `SUMMIT`, `CONTEST` (`home()`: SOTA to SUMMIT, POTA to PARK, other sites and most QRP to QRP_CORNER; `quick()`: TEST to CONTEST); `Band.zoneRange` (DX and fast below 7009.5, contest below 7025, parks 7023.5 to 7025.5, QRP 7029.2 to 7031, summits 7031.5 to 7034, slow above 7034.5) after the IARU Region 1 plan in force since October 2020 (CW 7000 to 7040, QRP centre 7030) and customs (WWFF 7024, SOTA 7032, FISTS 7028); `Band.PLAN` and `planJson`'s `seg` (lo, hi, c, p, g); the page draws bars (`s`) and ticks (`u`) with names by priority where there is room. `Band.WX` is 7017 (was 7000), kept clear by `freeFrequency`; `Regulars.freeHome` also keeps clear of the Elmer and goes anywhere in the band after 20 tries in a full corner. The band hash is new (4086908838217147272). Tested: `tests/run.sh` (`readablePartner()`, the zone, plan and weather checks), `tests/ui.py` (the contact screen, the ribbon's names do not touch); not on a phone.

**Before that, 2.26.0:** The Elmer teaches words, your place in the course, your own CQ, a station-aware Band tab. `Elmer`: `Card` (`W_ABBR`, `W_Q`, `W_SIGN`, `W_NUM`, `W_PHRASE`; `reps()` 3 for a Q code or prosign, else 2), `Piece` (15 `PIECES`, each `before` a step; none before 4, 7, 11, 15), `piecesBefore(n)`, `card(id)` with id = lesson*10 + index, `resolve()` (@C @H @N @Q @R @A). `Elmer.Practice implements Live`: tasks REVIEW (a hard word from `whard`, else an older one by `wturn`, plus one of the last lesson), NEW (explained, sent back `reps()` times), RECALL (by meaning, at the end, last first), RETRY (after three misses, at the end); `feedback()` names the letter, a missing ? or K, a missing word, his call; `?`/HLP, AGN/RPT, QRS (`asks()` lets a near miss of a one-word answer count as a try); silence: nudge, spelled, close. `Memory` saves `last|done|day|eff|hard|debrief|clean|wdone|whard|wturn|cursor|3` (2.25.0's `...|2` and 2.24.0's are read). The place: `cursor` (a step, or `WORDS` + a lesson), `nextItem()`, `order()`, `pending()`, `moved()` (on in order after the chosen place; lets go at the first thing not done), `next()`/`nextWords()` derived, `nextLine(m)` for the cards. `Partner.waitForCq()`/`waitingCq()`: no first over and no prompts until an over with CQ; `Pileup.start(-1)` waits for a CQ or QRZ; `liveJson` adds `cqWait` (and hides the call). `MainActivity`: `learn(p)`, `skedGo(item)`, `startWords()`, `callCq()` and `pileup()` key nothing. The page: Learn rows and cards in the Skeds sheet, `#cstepnext` (Continue from here) and `#cstepnow`, `stSec`/`stSpecial` from `bandPaint`, `#stset` (story, weather, news settings), `stationFirst()` orders Settings, `#s-elmer` (Meaning, slow corner), contact buttons by `cx` (w, cq, p). Tested: `tests/run.sh` (`practice()`, `place()`, `ownCq()`), `tests/ui.py`; not on a phone.

**Before that, 2.25.0:** The Elmer in short steps and a calmer page. `Elmer`: 18 steps in five units (`UNIT`, `UNIT_FROM`, `TITLE`, `ABOUT`, `TOPIC`); most take one or two overs, the last of a unit joins it (`elements(n)`). Start modes `CQ_ANSWER`, `SKED_CALL`, `DIRECT`, `YOU_CQ`. `rehearse(Profile, n, scene, rng, demo)` runs a step dry against a scripted learner: `lines(Profile, n)` is what the step card shows, and a demo is the same step with a visitor in the learner's place. `Memory` keeps stars (`clean`) and saves `last|done|day|eff|hard|debrief|clean|2`; a 2.24.0 save is mapped through `OLD`. `Sked.summary()` writes the result card; `gotCount()`/`allCount()` feed the dots. `Band.elmerDemo(n)` builds a CASUAL visitor at the learner's speed on `elmSt` (`demoStep`, `demoWith`, `elmerJson()`, quiet for 90 to 150 s after). `liveJson` adds `skedTitle`, `skedGot`, `skedAll`, and `meaning` for every contact. `MainActivity`: `skedList()`, `skedDemo(n)`, `skedAfter`/`skedNext`/`skedNextTitle` after a step, `sent` in `state()` (`CwService.sent`, `Morse.words`) for the read-along. The page: `#band.incontact`/`.compact` (the radio is a strip in a contact, Tune opens it), one gold primary (`#cans`, `#ccq`, `#cnext`), quiet chips, the Skeds sheet (`details.unit`, step card with Start and Hear it first), lifelines (`quick()` sends AGN?, QRS, ?), mode behind `#cmode`, End on a second tap, the result card above the primary, `HELP` behind a ? per tab, Listen with `#read` and the catalogue first.

**Before that, 2.24.0:** Skeds with an Elmer (`Elmer.java`, pure): one operator from pref `elmerSeed`, resident on 7028 (`Band.setElmer`, his own `Station elmSt` outside the slots, like `netSt`, with his own `Dsp.Rng`; CQ every 2 to 4 min when quiet, a visitor QSO 35 % of cycles, quiet 23:00 to 06:00 local; `elmerCalling`/`elmerStart`; kept out of `freeFrequency`, `homeFree`, `clearAt`). `Elmer.Sked implements Live`: 12 skeds, elements RST, NAME, QTH, ASK, RIG, ANT, WX, SURPRISE, STORY; models first, short question for a missing element, "SEND: model K" after `?`, three tries or a silence; three silences close kindly. `Elmer.Memory` (pref `elmerMem`: last, done bits, day, eff, hard elements, debrief) also sets his spacing: `effFor(userEff, charWpm)`. Sked 11 is `Lesson.RELAY` with the Elmer as teacher (`Lesson(.., Elmer)`), A/B at -/+0.25 kHz (`Band.RELAY_KHZ`); sked 12 a PATIENT CHATTY `Partner` on `Band.quietSpot`, debriefed by `Elmer.debrief`. Sked 10 adds three `qrmSt` stations that close in with `Sked.progress()`; their words go to `Sked.others` and "THAT WAS THE OTHER STN" answers a copy of them. `Band.setSlowCorner` (own rng; 7026 to 7031, 10 to 14 WPM spacing via `Station.fixedEff`, CQ FISTS / CQ QRS); pref `slowCorner` default 1. Binaural for listening: `Lightning.setBinaural` (direction per flash and crackle burst from its own rng; a distant front to one side, a storm nearby all round; the plain static's draws are kept), `Radar.setBinaural` (pan +0.3), `Ionosonde.setBinaural` (pan by pitch), diffuse echoes in `renderStation`; `Engine` passes `band.binaural()` to the storm. The page: Skeds list (12 plus 3 drills), sked header, hint and suggestion hidden, Meaning toggle (pref `meaning`), headphones line for skeds 10/11, Binaural button by Filter, Settings > Band slow corner, the band plan over the waterfall from `Band.planJson()` (`#plan`). Earlier: 2.23.0 fixed `Qso.Gen.spd`/`want` growth (the stop after ~15 min) and added `Lesson`, binaural by pitch and `Rx.VERY_WIDE`.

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
