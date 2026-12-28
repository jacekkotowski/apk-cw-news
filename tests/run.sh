#!/bin/bash
# Compiles the Android-free classes with the tests and runs them.
set -e
cd "$(dirname "$0")/.."
S=app/src/pl/cwnews; O=out_test; rm -rf $O; mkdir -p $O
javac -nowarn --release 11 -encoding UTF-8 -d $O $S/Morse.java $S/Timing.java $S/Keying.java $S/Dsp.java $S/Bed.java $S/Fist.java $S/Rx.java $S/Lightning.java $S/Sky.java $S/SpaceWx.java $S/Prop.java $S/Qso.java $S/Band.java $S/Engine.java $S/Abbrev.java $S/TextNorm.java $S/FeedParser.java $S/PlaybackQueue.java $S/Profile.java $S/Heard.java $S/Partner.java $S/KeyEar.java $S/KeyDecoder.java $S/Script.java $S/Paddle.java $S/WxStation.java $S/Regulars.java $S/Net.java $S/Live.java $S/Logbook.java $S/Crowd.java $S/Pileup.java $S/Dx.java $S/CopyCheck.java $S/Hand.java $S/Sounder.java $S/Radar.java $S/Ionosonde.java $S/Lesson.java $S/Elmer.java $S/Hf.java $S/Openings.java $S/Epub.java $S/Library.java $S/Emcomm.java tests/BuzzerSynth.java tests/T.java 2>&1 | grep -v "^Picked up" || true
java -cp $O pl.cwnews.T 2>&1 | grep -v "^Picked up"
