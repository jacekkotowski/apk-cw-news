# CW News {{VERSION}}

An Android app that turns the news into Morse code, and a practice band where you can make Morse contacts with made-up stations, by typing, by tapping buttons, with paddles on the screen, or with your own key and buzzer.

## Install

1. Download **CWNews-{{VERSION}}.apk** below (use Chrome on the phone, or download on a computer and copy it over).
2. Open it and allow installs from that source when Android asks. Updates install over an older version and keep your feeds, settings and log.
3. Needs Android 8.0 or newer. No account, no ads, no tracking.

## First five minutes

**News as Morse**
1. Listen tab: under *Feeds*, *Choose from the catalogue*: open a group and tap *Add* on a feed or two.
2. Listen tab: tap the big Play button. Headlines are sent as Morse, and the words light up as they are sent. On the Band tab the news is the station at 7 020 kHz. Settings sets the speed and the tone.

**The practice band**
1. Settings > *Your station*: enter your callsign (a made-up one works), name and QTH. Settings > *Band*: choose your region.
2. Band tab: tap *Play*. Turn the knob, tap the waterfall, or use the *Signal* arrows beside the knob to find a station. Under the knob, the filter wheel slides from 200 Hz to 2.9 kHz (or tap it), and the target button is *Follow*. The receiver is always binaural, best with headphones. The text window under it shows what the station you are tuned to sends, to check what you copied by ear (Settings > Show their text turns it off).
3. When a station calls CQ, tap **Answer the CQ**. On a clear spot the same button says **Call CQ**.
4. Tap **Send this** to send the suggested text, or key it on the paddles (see below). **AGN?** and **QRS** are one tap. The last button of that row (*Buttons*) switches how you send, at any moment: *Buttons*, *Typing*, *Paddle* or *Key*. To build your own over with *Buttons*, use the coloured buttons: **Tell** (RST, Name, QTH, Weather and temperature, Rig, Ant), **Ask** (Name?, QTH?, Weather?, Rig?) and **Say** (Call, R, AGN?, QRS, 73), then **Send**. **Net** puts the dial on the other station. **End**, tapped twice, logs the contact in the Log tab.

The other station is patient. It asks again kindly, slows down when you ask, and never fails you. A contact needs only both callsigns and one report.

**Skeds with your Elmer**
1. Band tab: tap **Skeds**, or tune to 7028 kHz, where your Elmer lives.
2. Tap a step to see what you will send. **Hear it first** lets you listen to him working a visitor the same way; then tap **Your turn** (or **Start**).
3. During a step there are no hints on the screen: he helps in Morse. Stuck? Tap **? Help**. **Meaning** shows his last over in plain English.

**With the paddles on the screen**
1. Settings > *Your station* > *Send with* > **Paddle** (already chosen on a new install).
2. Answer a CQ. Two paddles appear: dits on the left, dahs on the right. Key the suggested text and end with K or KN.
3. Settings > *Paddle keyer*: Iambic B or A, dits on the left or right, vibration on or off. *Sending speed* sets the keyer's speed.

**With your own key and buzzer**
1. Settings > *Your station* > *Send with* > **My key (microphone)**. Allow the microphone when asked. The sound is analysed on the phone while the Band tab is on screen and is never stored or sent.
2. Band tab > **Set up my key**: it takes about eight seconds (hold the key, stay quiet, let the band play). Repeat it whenever the noise changes, for example when a generator starts.
3. Key the suggested text. The line *You sent* shows what the phone read; if it is wrong, type what you meant and tap *That's not what I sent*.

**The weather station**
1. Band tab: tune to 7017 kHz (the Signal buttons stop there). A bulletin, then a minute of quiet.
2. For real weather: Settings > *Weather station, 7017 kHz* > **Real**, type your town, tap **Find**.

**Stories**
1. Settings > *Story station, 7010 kHz*: choose one of the five nets, find a free book on **Project Gutenberg** or **Wolne Lektury** and tap **Get**, or **Add a file** (.txt or .epub) of your own.
2. Band tab: tune to 7010 kHz. The stations talk to each other, each at its own pitch. The story waits while you are tuned away and resumes where you stopped.
3. Tap the *Story:* line to pick an episode, move along the story, or hear the last over again. How the files work, and a prompt for making new nets: docs/STORIES.md.

## New in {{VERSION}}: free books, an emergency net exercise, a filter wheel

**Books on the story station**
- **Find a free book.** Settings > *Story station*: search **Project Gutenberg** (mostly English) or **Wolne Lektury** (Polish) by title or author, tap **Get**, and it becomes the story on 7010 kHz. The Wolne Lektury catalogue (about 5 MB) is fetched once a month and searched on the phone.
- **Your own EPUB.** *Add a file* now takes .epub as well as .txt. Books with copy protection (DRM) cannot be read.
- **Only the story.** A book starts at its first chapter. Covers, title pages, tables of contents, prefaces, notes, licences, publishers' pages and fundraising appeals are left out, as are footnote numbers and page marks.
- **Chapters.** Chapters are found from the EPUB's table of contents, or from headings in many languages (CHAPTER, BOOK, ROZDZIAŁ, KSIĘGA, CZĘŚĆ, KAPITEL and others). Tap the Story line to pick one. Each book keeps its own place.
- **Easy on the ear.** Polish letters are sent without their marks (Ł as L). Only the full stop, the comma and the question mark are sent: ellipses and ! become one full stop; ; : and dashes become a comma; quotes and brackets go.

**Emergency net exercise**
- Band tab: tap **Emergency** under Call CQ and choose **Flood** (Central Europe), **Earthquake** (southern Turkey), **Hurricane** (Dominica) or **War relief** (the Polish side of the Ukrainian border). The receiver goes to 7033 kHz.
- Net control runs a directed net, as when phones and the internet are down. You hear check-ins with QTC, casualty and damage reports, and supply requests. Offers of boats, trucks, beds and generators are matched to the requests. An operator on a roof breaks in with EMERGENCY traffic and is later evacuated. Then come weather and position reports (coordinates and locator) and recovery reports. Every over is marked EXERCISE.
- Your part: check in from your assigned place; send your radiogram (number, precedence, check, place, time, date, address, text, signature); stand by during emergency traffic; and relay a message to a weak station that cannot hear net control. Net control counts your check and asks for the text again if it does not match.
- It takes about 45 minutes, and **End** leaves at any time. The net goes into the log as a contact with net control.

**The cockpit**
- **Filter wheel.** A ridged thumbwheel replaces the Filter button, in the same place. Slide it sideways from 200 Hz to 2.9 kHz; it clicks in the fingers as it turns. A tap steps through Narrow, Wide and Very wide. The passband on the waterfall follows it.
- **Follow** is a small target button next to it. Pressing Play on the Listen tab takes the receiver to the news and turns Follow off, so it stays on the bulletin. Tap the target to turn Follow back on, with the delay you chose in Settings.
- **Always binaural.** The binaural switch is gone: the receiver is always binaural.

## Earlier, in 2.30.0: binaural that sounds around you, not inside your head

With Binaural on (for headphones):
- **A small, quiet room.** The stations now sound in a room: a few faint reflections in the first 20 ms and a soft tail, different in each ear. The band moves out of your head and around you. It is kept well under the signals, about 15 dB, so the Morse stays crisp.
- **A real head instead of a balance knob.** A station's pitch puts it at an angle, up to 80° to the side, and the one you are tuned to is in front of you. The far ear hears it later, up to about 0.75 ms, as a head of normal size would. It is also duller, by a shadow that grows with the pitch: lower notes are placed mostly by the delay, higher ones by level too.
- **Near and far.** Strong stations sound close and dry. Weak, distant ones sound a little wider and have more of the room around them. Long-path echoes, the radar and the ionosondes are the most distant of all.
- With Binaural off, nothing changes.

## Earlier, in 2.29.0: a quieter background scale and a new cosmic background

- **Background level** (Settings > Sound) now goes from −54 to −26 dB. The old lowest setting, −40 dB, is now the middle and the default, so there is room to go quieter.
- **Cosmic, made again: space as a radio hears it.** It is calm and soft, and nearly all of it is in the range a phone speaker plays. The old version was mostly a low drone that a phone cannot reproduce.
  - The galaxy's hiss breathes slowly.
  - Jupiter's bursts come as soft swells, like surf on a far shore.
  - Whistlers, the sound of lightning half a world away, fall from high to low, often with a fainter echo from the other hemisphere.
  - Now and then there is a dawn chorus of rising chirps, and rarely a solar burst sweeps down.
  - For headphones, a low drone still lies underneath.
  - On a phone speaker it is as loud as the ionosphere background at the same setting.

## Earlier, in 2.28.0: seven bands, from 80 m to 2 m

- **Choose a band.** Tap the band chip at the top of the Band tab (it says *40 m*), or hold the knob still for a moment. Seven bands: 80, 40, 20, 15, 10, 6 and 2 m. Each band remembers where you were tuned on it. Under each band, a word says what it is doing now: *DX*, *open*, *local*, *closed*, or an opening: *Es*, *tropo*, *aurora*.
- **The real Region 1 plans** along the top of the waterfall: DX at the bottom, contests only on contest weekends, a ragchew stretch, QRS and FISTS for slow Morse, QRP, parks and summits, digital modes and beacons. On 6 and 2 m the plan shows the CW calling frequency, beacons, meteor scatter and EME.
- **Propagation by band, by hour and by season.** 80 m comes alive in the evening and at night and is short-range by day. 20, 15 and 10 m are open by day and close after dark, and short paths drop into the skip zone. 6 and 2 m reach only a few hundred km, unless something opens them.
- **Mild openings, worked out from the date:** sporadic E on 10 and 6 m (mostly May to August, now and then on 2 m in midsummer), tropo on 2 m on calm autumn days, and the aurora (Weather: *Aurora*), which makes 6 and 2 m signals from the north hoarse and hissing.
- **Meteor scatter on 2 m (144 100).** A station comes through only while a meteor trail reflects it, a word or two at a time. The transcript shows the gaps as "...". There are more pings at dawn, and many more during the big showers (Geminids, Perseids, Quadrantids).
- **Beacons.** The 18 NCDXF beacons take turns on 14 100, 21 150 and 28 200: each sends its call, then four dashes, each weaker. The weakest dash you can still hear tells you how open the path is. 10 and 6 m have their own beacons, which you hear only when the band is open towards them.
- **FT8** at 14 074, 21 074 and 28 074 is the soft warble beside the Morse.
- **Each band has its own noise.** There is more noise and static on 80 m and less going up; there are no thunderstorms on 2 m. A solar flare fades the low bands most.
- **40 m sounds exactly as before.** The news, the story, the weather station, the net, the Elmer and the regulars live on 40 m. Skeds take you there by themselves. The log records the band of each contact (ADIF BAND).

## Earlier, in 2.27.0: a steady radio in a contact, a readable partner, the band plan

- **In a contact the radio stays as it is.** The waterfall keeps its size, and Filter, Binaural and Play stay under it, so you can switch to Narrow for a weak station. Only the knob and the station line make way; the dial and the S-meter show in the corner of the waterfall, and a tap on the waterfall tunes. The Say row no longer repeats AGN? and QRS, which are in the row above and go at once.
- **The station that answers your CQ can be copied.** It used to get a random path, sometimes 30 dB down and fading. Now it comes in at S8 to S9 (a far one a little weaker) and fades only gently. The same goes for the patient partners of the lessons and the stranger at the end of the course. The hiss rising when you move from a strong station to an empty frequency is the receiver's AGC, as on a real rig; with a readable partner the AGC pulls it down again while the partner sends.
- **The woodpecker is quieter and comes less often.** About 5 dB quieter, never louder than 4 dB under a full-strength station. With Sometimes a session of a few minutes every hour and a half or so, with Often every 20 minutes.
- **The band plan, as on the real band in IARU Region 1.**
  - The plan itself (in force since October 2020) gives 7000 to 7040 kHz to CW and names one centre of activity: QRP at 7030.
  - The rest is custom, and the stations now follow it: long-distance and fast operators low in the band, contest stations below 7025 (Region 1 has had no contest segment since 2011; each contest sets its own), parks near 7024 (the WWFF frequency), summits around 7032 (SOTA in Europe), beginners high in the segment. FISTS and your Elmer stay on 7028.
  - A thin ribbon along the top of the waterfall shows it: DX, WWFF, the slow corner, QRP, SOTA. A name shows only where there is room; zoom in for the rest.
  - The weather station moved from 7000 kHz to 7017 kHz. Nobody keys on the band edge itself, and the bottom of the band is where the DX is. The news (7020) and the story (7010) stay; real 40 m has no CW news or weather stations in Region 1, so they sit where no real group gathers.
- Not tried on a phone yet. The screens were tested in a browser at phone size with the scripted page test; the band, the partner's level and the woodpecker were measured on a PC.

## Earlier, in 2.26.0: the Elmer teaches words, your place in the course, your own CQ

- **Lessons of words before the steps.** Before a step that brings new words, your Elmer teaches them in a short lesson (15 lessons, one to three words each): DE and K; UR, RST, 599; TNX, FER, QSO; 73 and SK; HR; QTH; HW?; RIG and ANT; WX and TEMP; QRP, QSL, DX; FB, HI, BTW; QRL? and CQ; QRM, QRS, PSE; QSP, AGN, WA; QRZ?, HPE, CUAGN. In the Skeds list each lesson sits above its step, with its words in plain English.
- **Like a real teacher, in Morse only.**
  - He explains one word at a time ("Q CODE QTH MEANS MY LOCATION"), and you send it back: a Q code or a prosign three times, the rest twice, with a short FB or GUD in between.
  - Then a phrase made of the words, with your own call, name or QTH in it ("QTH KRAKOW KRAKOW").
  - At the end he sends the meaning and you send the word, the last one first.
  - He starts with a word or two from last time, asked by its meaning, so they stay with you.
  - A letter wrong: he tells you which ("ALMOST <BT> T NOT R"), or that the ? or the K is missing. Wrong again: "NO PROB <BT> SLOWLY", letter by letter. A third time: "WE TRY IT LATER", and it comes back at the end of the lesson and first in the next one.
  - Send ? for help, AGN? to hear it again, QRS for slower. If you go quiet, he nudges you, then spells it, then says "WE CONTINUE NXT TIME". There is no fail.
- **Your place in the course.** Every step and lesson card has **Continue from here**. It makes that one your next, back or forward. From there he goes on in order, through what you have done too, until he reaches what is new. Ticks and stars stay. Answering his CQ, and the button at 7028, follow your place.
- **Call CQ: you send your own CQ.** Call CQ no longer keys a CQ for you. It opens the contact and waits: send your CQ with the paddle, the key or the keyboard (the CQ button fills it in), and a station answers after it. Pile-up works the same way: the callers come after your CQ POTA, CQ SOTA or CQ.
- **The screen follows the station you hear.**
  - At 7028 the Meaning line for your Elmer is always there.
  - At the story, weather and news stations a button leads to their settings (Choose a story, Weather: your place, What the news sends).
  - Opening Settings puts the section of the station you are tuned to first. A new section, *Your Elmer, 7028 kHz*, holds Meaning and the slow corner.
  - Pile-up is not offered on top of a special station or in the slow corner.
  - In a contact the buttons follow it: in a lesson only ?, AGN? and QRS; before your CQ only CQ; in a pile-up no Tell or Ask.
- Not tried on a phone yet. The screens were tested in a browser at phone size (360 points wide) with a scripted page test. The lessons and your own CQ were tested on a PC with scripted learners.

## Earlier, in 2.25.0: the Elmer in short steps, and a calmer screen

- **Skeds in short steps.** The twelve skeds are now 18 short steps in five units. Most steps add one thing and take one or two of your overs; the last step of a unit joins the unit into a whole QSO.
  1. **First QSO**: answer his CQ, a report, saying goodbye, your first QSO.
  2. **About you**: your name, your QTH, name and QTH.
  3. **Small talk**: ask him something, rig and antenna, weather, a longer QSO.
  4. **Your turn**: a surprise question, a story, call CQ, you lead.
  5. **On the band**: copy in a crowd, relay a message, a stranger.
- **See it before you do it.** Tap a step: it shows what you will send, made from your station settings. **Hear it first** has him work a visitor in exactly that way at 7028, at your speed, while you listen (Meaning shows each over in plain English). Then the main button says **Your turn**.
- **Stars and no fail.** A step done without any help gets a star, one done with help a tick. Afterwards a card says how it went, with **Again**; at 7028 the main button opens the next step. A step that ended early says so kindly, and nothing is lost. Skeds done in 2.24.0 count as done for the steps they covered.
- **Lifelines in every contact.** **AGN?** and **QRS** are one tap each, and in a step or a drill **? Help** sends ? to ask what to send. They send just that, and leave what you were typing alone. **Meaning** now works in any contact.
- **A calmer Band tab.**
  - In a contact the radio shrinks to a strip with the frequency, so the conversation has room; **Tune** opens it. The transcript reads as a conversation: their overs on the left under their call, yours on the right.
  - One main button at a time, in gold: Answer, Call CQ, or the next step at 7028. Skeds and Pile-up are quiet buttons under it.
  - The Signal arrows sit either side of the knob. **Filter** and **Binaural** have a light that shows when they are on, and Play is a round button. When the band is stopped, **Play the band** sits on the waterfall.
  - The waterfall is taller, and the line about the contest, the net or the DX sits above it.
  - How you send (Buttons, Typing, Paddle, Key) is behind the last button of the row under the transcript.
  - **End asks once more** ("Tap again"), so a slip of the finger does not end a contact.
- **Listen:** the words of a headline light up as they are sent, so you can read along. With no feeds the catalogue comes first, and adding a feed by its address is folded away.
- **Help behind a ? on each tab**, in place of How to use in Settings. Settings > Your station is a compact grid, and the tab bar has icons.
- Not tried on a phone yet. The screens were tested in a browser at phone size (360 and 320 points wide) with a scripted page test, and the steps on a PC with scripted learners.

## Earlier, in 2.24.0: skeds with your Elmer on 7028, a band plan on the waterfall, binaural for everything

- **Your Elmer on 7028 kHz.** An experienced operator now lives on 7028, the FISTS CW Club's meeting place on 40 m. He is the same operator every time, with his own call, name, QTH and stories. Every few minutes he calls CQ slowly when the frequency is quiet (not at night), and now and then he works another slow station: you can listen to how he does it.
- **Skeds: QSO lessons on the air, in Morse only.** Answer his CQ, or tap **Skeds with <his call>** on the Band tab, and he gives you the next sked. Each sked is a real QSO; the first is only reports, which you know, and each one keeps everything before and adds one thing:
  1. reports; 2. your name; 3. your QTH; 4. asking him back; 5. rig and antenna; 6. weather; 7. a surprise question (YES or NO is fine); 8. you lead: you call CQ, he answers; 9. a story; 10. copy him in a crowd; 11. relay a message; 12. a stranger, a patient station that is not him.
  
  He shows each new thing about himself first ("NAME HR IS ARI ARI <BT> UR NAME?"). If something is missing he asks just for that ("NAME?"). Send **?** and he tells you what to send ("SEND: NAME HR JACEK JACEK K"). If you say nothing for half a minute he helps too, and after three silences he closes kindly ("NO PROB <BT> CU TMW SAME QRG"). There is no fail.
  
  He remembers between skeds. What needed help is asked first next time, and after the stranger he tells you how it went. His spacing follows your own Farnsworth setting; when you need help he slows down, and when everything goes first time he speeds up a little.
  
  During a sked the screen shows no hints and no suggested text: help comes from him, in Morse. **Meaning** (off by default) shows his last over in plain English.
- **Copy in a crowd** (sked 10): two or three other stations call 150 to 400 Hz either side of him, coming closer and louder as the QSO goes on. If you send their words he says "THAT WAS THE OTHER STN". In the relay (sked 11) the two stations are 250 Hz below and above, so with binaural one is in each ear. For both, a line suggests headphones while binaural is off; the app never turns it on by itself.
- **The slow corner, 7026 to 7031 kHz** (Settings > Band, on by default): stations there send at 10 to 14 WPM with wide spacing, and sometimes call CQ FISTS or CQ QRS. As FISTS advises, open the filter (Very wide) to hear calls a little off the frequency.
- **A band plan on the waterfall**: the stations that keep to one frequency carry their call, read upwards, with a short tick at the top: the weather station, the story station, the news, the old-timer, your Elmer (in gold), the QRS net and the rare DX when it is on. The slow corner is a thin green bar.
- **Binaural for everything** (the new **Binaural** button next to Filter, or Settings > Sound). A distant storm crashes from its own side, a storm overhead from all round. The radar comes from a little to the right, a sweep travels from your left ear to your right as it climbs, and echoes sound a little wider than the station. Off, the sound is exactly as before.
- Drills: the old Words, Numbers and Expressions lessons are under the skeds. Their progress is kept.
- Not tried on a phone yet: everything above was tested on a PC (unit tests, a scripted page test, and recordings of a crowd sked and a minute at 7028).

## Earlier, in 2.23.0: it no longer stops after a quarter of an hour; lessons on the air; binaural

- **Fixed: playing stopped by itself after about 15 to 20 minutes.** The rare DX station (from 2.17.0) keeps adding new callers, and after the 32nd a fixed-size table overflowed. The error stopped the sound. The table now grows (a long pile-up had the same limit). Tested by running the band as the app sets it up for 48 simulated hours without an error; before the fix it stopped after 16 to 21 minutes every time. Should anything in the band fail again, the band now starts afresh and the sound goes on, and a note at the top says what happened.
- **Lessons on the air** (Band tab, on a clear spot: *Lessons*). Seven steps with a patient station, for anyone shy of a real contact:
  1. **Words**: it sends a word, you send it back.
  2. **Numbers and reports**: 579, PWR 5 W, TEMP -3 C, SKED 1800Z.
  3. **Expressions**: TNX FER CALL, HPE CUAGN, VY 73 and more.
  4. **About you**: it asks your name, QTH, report, rig, antenna, power and weather, and you answer (the suggestion is there if you want it). It answers like an operator: "R DIPOLE FB ANT".
  5. **A first contact** and 6. **A longer chat**: a patient station calls you.
  7. **Relay a message**: one station cannot hear the other; you take the message, call the far station, pass it on, and pass the answer back. If you leave a word out, the far station asks for it with WA or WB (the word after or before), as on the air.
  Mistakes cost nothing: a wrong answer gets the item again, AGN repeats it, QRS repeats it slower, and silence gets a gentle repeat. Finished lessons get a tick, and the next one is marked. Lessons do not go into the log.
- **Binaural** (Settings > Sound, for headphones): each station sits where its pitch puts it, lower notes to the left and higher to the right, the one you are tuned to in the middle, with the small time and loudness difference between the ears that a sound from one side has (up to 0.6 ms and 6 dB). This is what binaural receivers do; your ears can then pick one station out of several.
- **Filter: Very wide** (about 2.9 kHz): the filter button now goes Wide, Very wide, Narrow. You hear many stations at once, and more noise, as with a real wide filter. Best with binaural on.
- Not tried on a phone yet: the lessons, binaural and the very wide filter were tested on a PC.

## Earlier, in 2.22.0: zoom the waterfall, send-with tabs, and why it stopped

- **Pinch the waterfall** to zoom from the whole band down to 1 kHz. Zoomed in, drag it with one finger and the band moves under your finger (it tunes as you drag); a tap still tunes to the signal you tap. What was drawn before stretches with the zoom, so each station stays one line. Tapping the scale goes to the whole band and back to your last zoom.
- **Tabs in a contact: Buttons, Typing, Paddle, Key.** Switch how you send in the middle of a contact. *Buttons* has the suggestion and the Tell / Ask / Say pieces; *Typing* is only the text line and opens the keyboard; *Paddle* and *Key* are the same as Send with in Settings, which the tabs change too. (The *Build my own over* fold is gone.)
- **When it stops by itself, it says why.** The next time you open the app, a note at the top says when it stopped and why, as far as Android tells (Android 11 and newer give the reason: closed to free memory, closed by a battery saver, closed from recent apps, updated, crashed). Pauses are noted too: another app started playing sound, or the headphones were disconnected.
- **Background play** in Settings > Sound: *Allow* asks Android to leave the app running with the screen off. Some phones have their own battery saver as well; the ? there says where to switch it off.
- Not tried on a phone yet: the gestures were tested with simulated touches, and the stop note with made-up reasons.

## Earlier, in 2.21.0: woodpecker, sweeps, echoes and darker static

- **The woodpecker.** Now and then an over-the-horizon radar taps across a block of the band, 10 to 25 kHz wide, usually ten times a second, for a few minutes, sometimes hopping to another block. It shows on the waterfall as a wide stripe. The noise blanker takes most of it out, as the first blankers were made to.
- **Ionosphere sounders.** A transmitter sweeping up through the short-wave bands crosses this one in about half a second: in the receiver a quick zip, rising in CW and falling in CW-R. Most sweep at 100 kHz a second; some slower (a longer whoop) or faster.
- Both are in Settings > *Band*: **Radar and ionosphere sounders**: Off, **Sometimes** (the default: a radar every 40 minutes or so, a sweep every two or three) or Often.
- **Echoes on signals from far away.** A station more than 4000 km away arrives with a faint second ray 1 to 5 ms late, swaying slowly, so its note turns soft and watery. For a third of the stations more than 9000 km away, the signal that went round the world arrives 0.14 s later as a ghost of each element, 12 to 18 dB down.
- **Darker static.** Crackle and lightning are as loud as before at your pitch, but darker and rounder around it, the way brown noise is to white. It is clearest with the wide filter: the centre of the static's sound moved from about 1000 Hz to about 530 Hz.
- Not tried on a phone yet. All of it was measured on a PC.

## Earlier, in 2.20.3: it waits before going to the strongest signal

- Going to the strongest signal no longer jumps away in the pause between two overs. Before, it moved after 2.5 seconds without keying. Settings > *Contacts* > *When a contact ends, wait this long, then go to the strongest signal*: **Never** (the default), **10 s**, **30 s** or **1 min**. If you chose "Go to the strongest" before, it now waits 10 s.
- The wait starts again whenever someone keys on your frequency, and it never moves within that time of you turning the knob.
- Not tried on a phone yet. The wait was tested on a PC.

## Earlier, in 2.20.2: a bigger waterfall, a tidier contact

- The waterfall on the Band tab is taller (132 instead of 92 points), so signals are easier to see and tap.
- In a contact with the paddle or your own key, the card shows only what to key: **Send this**, **Edit** and **Build my own over** are for typing, and appear only when Send with is Typing.
- Also in this release, from 2.20.1: the paddle no longer adds elements, and a contact stays on its frequency (below).

## Earlier, in 2.20.1: the paddle reads right, and a contact stays on its frequency

- **The paddle no longer adds elements.** In Iambic B, a finger still on the last pad when the next element began counted as a squeeze and added one more element, so A came out as R (dit tapped, dah pressed, dit finger lifted a moment late). This happens all the time on glass. As in hardware keyers (the "switchpoint"), a pad held from before now counts only once one dot of the element has passed. A real squeeze, released later in the element, still adds the element, as Iambic B should.
- **What you key is read with the keyer's own dot**, so dots and dashes are certain and only your spacing between letters and words is read. It follows a change of speed.
- **A contact no longer follows your dial.** Before, with Patient or Normal manners, the partner heard you wherever you transmitted. Now it hears you within 500 Hz of its frequency (200 Hz with Realistic manners). Further away your over is not heard, the transcript says so, and **Net** puts the dial back on the station.
- Not tried on a phone yet: the paddle with these changes. The tapping was tested on a PC with simulated fingers lifted up to 100 ms late, at 15, 20 and 25 WPM.

## Earlier, in 2.20.0: relay clicks under the tone

- The sounder from 2.19.0 is now **Relay clicks**, one switch in Settings > *Sound*. The tone always plays, so you hear how long each dot and dash is; with the switch on, each key closing and opening also clicks, like a relay, quietly under the tone. It works for the news, the story station and your own sending (typed text and the paddle).
- The three Tone/Sounder choices from 2.19.0 are gone. If you had chosen Sounder anywhere, turn on Relay clicks once.
- Not tried on a phone yet: how the clicks sound through a phone speaker and headphones. Their level against the tone and their timing were tested on a PC.

## Earlier, in 2.18.0: copy practice and feedback on your sending

- **Copy practice.** Listen to a contact between two other stations to its end, and a **Copy check** appears on the Band tab. Write down each station's call, name, QTH and the report it gave, as far as you copied them, and tap **Check**. It is compared with what was sent while you were listening: only what you could have heard is asked, a call one letter off counts half, and 599 is the same as 5NN. You see what you wrote next to what was sent, your score, and the average of your last ten checks. It is never offered during a contact of your own, and **Not now** puts it away.
- **Your sending**, a new fold on the Log tab, shows the timing of your last keyed over and the average of your last ten: the dash, the gap inside a letter, between letters and between words, in dots, each as a bar against the book (3, 1, 3 and 7). Above it is one tip on what to work on first, such as "Your letters run together: 1.8 dots between them". It measures the paddle and your own key through the microphone; typed overs have no timing. With the paddle the keyer makes the dots and dashes, so only your spacing counts.
- Not tried on a phone yet: the copy check after a real contact on the band, and the timing of a real hand on the paddle and with a key through the microphone. Both were tested on a PC.

## Earlier, in 2.17.0: you are the DX

- **Your own pile-up.** On a clear spot tap **Pile-up** and choose **Park**, **Summit** or **Rare DX**. You call CQ POTA, CQ SOTA or plain CQ, and stations call you: several at once, some loud and some weak, some fast, a little off your frequency, more of them for a rare call. Pick one out with their call and a report (SP9ABC 5NN): they come back with theirs and TU. Then TU QRZ? and the next ones call. Heard only part of a call? Send it with a question mark, such as SP? or ?BC, and only those that match call again. Get a letter wrong and they send their call again. Some callers in a park pile-up are in a park themselves and send P2P with their park. Each contact goes into the log as you make it; **QRT** ends the pile-up.
- **A DX station that works split.** Now and then a rare station turns up low in the band. It sends on its own frequency and listens 1 to 2 kHz up, where its callers are. A tag on the waterfall shows it. Tune to it or to its callers and tap **Call the DX**. Calling on its own frequency only gets you "UP UP" from the others. Tune up, find the station it is working, tap **TX here** (you now transmit there), tap **To the DX** to listen to it again, and send your call after its TU. It moves a little after each contact. When it comes back with your call and a report, send TU 5NN. It goes off the air after a while with QRT.
- Your own signal on the waterfall shows where you transmit, also when that is not where you listen.
- Not tried on a phone yet: the pile-up and the split station in real use, the timing of overlapping callers in the sound, and the new buttons on a phone screen. The pile-up and the split station were tested on a PC.

## Earlier, in 2.16.0: a band that remembers you

- **Twenty regulars.** The band now has regulars, made once for your phone: each has a fixed call, name, town, rig, key and fist, and comes back on their own days and hours on their own frequency. After a finished contact they remember you: next time they greet you by name ("GM JACEK GUD TO CU AGN"), ask if you are still on the same rig, ask about the weather you had last time, and count your contacts ("THIS IS OUR QSO NR 3"). Sometimes a regular answers your CQ.
- **The old-timer on 7023 kHz**, most evenings, on a bug.
- **A weekly QRS net at 12 WPM**, Wednesdays at about 19:00 local time (sun time for your region) on 7036 kHz for about half an hour. The net control opens it, takes check-ins (QNI) and then calls each station for a few words. Tune there and tap **Check in to the net**, send DE and your call, and when the net control calls you with PSE GA, say hello. If you say nothing, the net goes on without you.
- **Straight key night**, the first Saturday of each month from about 18:00 local time: everyone on a straight key or a bug, calling CQ SKN. A tag on the waterfall shows it, and the QRS net while it runs.
- **QSL cards.** A finished contact may bring a QSL card, drawn in the Log tab: their call large, their town, the date and time in UTC, the report they gave you, in one of four designs. Some come direct within the hour, some via the bureau 2 to 9 days later, some never, as on the air. A badge on the Log tab counts new cards; tap a contact to see its card.
- **Awards** in the Log tab: countries, QRP contacts (5 W or less), SOTA summits, POTA parks, and worked all regulars, each with steps.
- **Export the log as ADIF** (the format logging programs read) through Android's share sheet. Every record says it is a simulated practice contact from CW News, not a real QSO.
- The Log tab also lists the regulars with where and when to find them, and the schedule.
- Not tried on a phone yet: the net and the regulars in real use, the QSL cards on a phone screen, and the share sheet with a real logging app. The contacts, the net, the log rules and the ADIF were tested on a PC.

## Earlier, in 2.15.0: four tabs and a tidy Settings

- **Four tabs: Listen, Band, Log, Settings.** Feeds moved into the Listen tab as a *Feeds* fold under the player, with your feeds, the add box and the catalogue. It opens by itself while you have no feeds. Its title line says how many feeds and stories you have, and whether one has a problem.
- **A ⋯ button beside the player** holds *Refresh now* and *Replay all cached*.
- **Settings folds up.** Only one section is open at a time, and each closed section says what is set inside it, for example *Morse · 20/12 WPM (Farnsworth)* or *Band · Europe · Summer static*, so you rarely need to open one. *Your station* stays open until you set your callsign.
- **Sections that fit together.** *Your station* is who you are and how you send (call, name, QTH, rig, antenna, power, sending speed, Send with, the paddle). The new *Contacts* section is how contacts behave (partners, show their text, hint, contact length, when a contact ends). *Sound* holds tone, volume, the calming background and sleep.
- **Help on request.** The grey help paragraphs are behind a small **?** after each section's title.
- Nothing was removed and no setting changed; only where things are. Not tried on a phone yet: whether the summaries are easy to read and whether the one-at-a-time folding gets in the way.

## Earlier, in 2.14.0: the weather station at 7000 kHz

- **An old-time weather broadcast.** Tune to 7000 kHz, the bottom of the band, and QWX sends a weather bulletin the way the old marine and aviation stations did: VVV, CQ, the place and time, BAR with its trend, WIND in Beaufort, VIS, SKY, the weather, TEMP, tomorrow's forecast and AR. A tape machine keys it at an exact 18 WPM with a faint hum on the note. After each bulletin it is quiet for a minute, then it starts again.
- **Made-up or real weather.** By default the weather is made up, new each hour, from the season, the time of day and where you are; a storm on the band is a thunderstorm in the bulletin. In Settings > *Weather station, 7000 kHz* choose **Real**, type a town and tap **Find** (or type a position such as 52.2, 21.0), and the bulletin carries today's real weather for that place.
- **What leaves the phone.** With real weather on, the app asks open-meteo.com for the weather once an hour and sends only the place, rounded to about 10 km. *Find* sends the town name once. Nothing else is sent, and nothing at all with real weather off (the default). Weather data by Open-Meteo.com, CC BY 4.0. QWX is a made-up call: no real station has a Q call.
- Not tried on a phone yet: the fetch from Open-Meteo, the town lookup, and how the station sounds. The bulletin text was tested on a PC with real Open-Meteo answers for Berlin and Krakow.

## Earlier, in 2.13.0: an iambic paddle on the screen

- **Key your contacts with two paddles on the screen.** Settings > *Your station* > *Send with* > **Paddle**. In a contact two large paddles appear on the Band tab: dits on the left, dahs on the right. Hold one for a row of dits or dahs, squeeze both to alternate.
- **Iambic B or A.** B (the default) adds one more element, the opposite of the last, when you let go of a squeeze; A does not. Both remember a tap of the other paddle during an element, so a dit tapped during a dah follows it. You can put the dits on the right, and switch off the short vibration on each element.
- **Exact timing.** The keyer runs inside the sound output, so every dit and dah is exactly as long as your speed says (Settings > *Sending speed*). The phone's touch and sound delay only shift the start. The paddle has its own small low-latency sound output for the sidetone, and the band is muted while you send.
- **The partner reads what you key.** The line *You sent* fills in as you key. End your over with K, KN, BK or SK and a short pause, as on the air.
- **Your signal on the waterfall.** While you send (paddle, typing or your own key), a green trace shows your signal at your frequency. The partner's trace appears beside it when it answers.
- **A tidier contact card.** The suggested text comes first, with *Send this*. The Tell / Ask / Say buttons and the typing line fold into *Build my own over*: open when you type, closed with the paddle, and it remembers how you leave it. *End* and *Net* sit next to the callsign. *Answer* and *Call CQ* are one button that says what you can do. A contest weekend is a small tag on the waterfall. *Learn my fist* and *Warm up* moved under *More*.
- **New installs send with the paddle.** If you update from an older version, your choice stays as it was (typing unless you changed it).
- Not tried on a phone yet: how the paddle feels, the delay from touch to sound, the vibration, and whether the pads are big enough. Please report how it goes.

## Good to know

- The band is made up: every station and contact is generated on the spot, and follows the time of day and your region.
- A very sloppy hand can be misread by the key reader; typing and the buttons always work.
- Tested on a PC and on one phone by its author. Please report problems at https://github.com/jacekkotowski/apk-cw-news/issues.
- Code and the plan: README.md and docs/PLAN.md in the repository.
